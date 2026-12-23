package ru.mealcard.accountsDispatcher;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Scope;
import ru.mealcard.Base;
import ru.mealcard.accountsDispatcher.dto.RegisterAccountRequestDto;
import ru.mealcard.accountsDispatcher.dto.Target;
import ru.mealcard.config.Config;
import ru.mealcard.metrics.MetricsRegistry;
import ru.mealcard.repository.AccountRepository;
import ru.mealcard.service.DatabaseManager;
import ru.mealcard.tracing.TracingRegistry;
import ru.mealcard.utils.enums.BatchStatus;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class SyncDispatcherService extends Base {

    private final int batchSize;
    private final int requestTimeoutSeconds;

    private final ScheduledExecutorService scheduler;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AccountRepository accountRepository = AccountRepository.getInstance();
    private final String dispatcherUrl;
    private final String jdbcUrl;

    private static volatile SyncDispatcherService instance;

    private SyncDispatcherService(String dispatcherUrl,
                                  String jdbcUrl,
                                  int batchSize,
                                  int requestTimeoutSeconds,
                                  long intervalSeconds) {
        this.batchSize = batchSize;
        this.requestTimeoutSeconds = requestTimeoutSeconds;
        this.dispatcherUrl = dispatcherUrl;
        this.jdbcUrl = jdbcUrl;
        this.httpClient = HttpClient.newHttpClient();

        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "dispatcher-sync-service");
            t.setDaemon(true);
            return t;
        });

        scheduler.scheduleAtFixedRate(
                this::syncBatch,
                0,
                intervalSeconds,
                TimeUnit.SECONDS
        );

        info("SyncDispatcherService started, polling every {} seconds", intervalSeconds);
    }

    public static SyncDispatcherService getInstance() {
        if (instance == null) {
            synchronized (SyncDispatcherService.class) {
                if (instance == null) {
                    Config config = Config.getInstance();
                    instance = new SyncDispatcherService(
                            config.getDispatcherUrl(),
                            config.getDbUrl(),
                            config.getDispatcherBatchSize(),
                            config.getDispatcherRequestTimeoutSeconds(),
                            config.getDispatcherSyncIntervalSeconds()
                    );
                }
            }
        }
        return instance;
    }

    private void syncBatch() {
        String result = null;
        try (Connection conn = DatabaseManager.getInstance().getConnection()) {
            conn.setAutoCommit(false);

            // Захватываем пачку
            List<String> accounts = accountRepository.fetchUnregisteredAccounts(conn, batchSize);
            if (accounts.isEmpty()) {
                conn.commit();
                return;
            }

            // Формируем payload
            UUID batchUuid = UUID.randomUUID();
            String payload = buildPayload(batchUuid, accounts);

            // Отправляем HTTP (блокировка держится!)
            HttpResponse<String> response = sendRequest(payload);

            // Определяем статус по HTTP-коду
            BatchStatus status = BatchStatus.fromHttpStatus(response.statusCode());

            // Пишем лог
            accountRepository.insertTransactionLog(
                    conn, batchUuid, status, response.statusCode(),
                    payload, response.body(), accounts.size()
            );

            // Обновляем статусы
            boolean success = status != BatchStatus.ERROR;
            accountRepository.updateAccountsStatus(conn, accounts, batchUuid, success);

            conn.commit();
            result = success ? "success" : "error";
            MetricsRegistry.getInstance()
                    .counter("itone_generator_dispatcher_sync_total", "result", result)
                    .increment();
            info("Batch {} processed: {} accounts, HTTP {}, status={}",
                    batchUuid, accounts.size(), response.statusCode(), status.getValue());

        } catch (Exception e) {
            if (result == null) {
                MetricsRegistry.getInstance()
                        .counter("itone_generator_dispatcher_sync_total", "result", "error")
                        .increment();
            }
            error("Unexpected error in dispatcher sync: {}", e.getMessage(), e);
        }
    }

    private String buildPayload(UUID batchUuid, List<String> accounts) throws Exception {
        RegisterAccountRequestDto request = new RegisterAccountRequestDto(
                batchUuid.toString(),
                "generate_files",
                OffsetDateTime.now(ZoneOffset.UTC),
                List.of(new Target(jdbcUrl, "POSTGRESQL", accounts))
        );
        return objectMapper.writeValueAsString(request);
    }

    private HttpResponse<String> sendRequest(String payload) throws Exception {
        TracingRegistry tracing = TracingRegistry.getInstance();
        String url = dispatcherUrl + "/api/v1/accounts/register-account";
        Span span = tracing.tracer().spanBuilder("POST dispatcher register-account")
                .setSpanKind(SpanKind.CLIENT)
                .setAttribute("http.request.method", "POST")
                .setAttribute("url.full", url)
                .startSpan();

        try (Scope ignored = span.makeCurrent()) {
            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .timeout(java.time.Duration.ofSeconds(requestTimeoutSeconds));
            tracing.currentTraceHeaders().forEach(requestBuilder::header);
            HttpRequest request = requestBuilder.build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            span.setAttribute("http.response.status_code", response.statusCode());
            if (response.statusCode() >= 400) {
                span.setStatus(StatusCode.ERROR, "HTTP " + response.statusCode());
            }
            return response;
        } catch (Exception e) {
            span.recordException(e);
            span.setStatus(StatusCode.ERROR, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            throw e;
        } finally {
            span.end();
        }
    }

    public void shutdown() {
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(10, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
        info("SyncDispatcherService shut down");
    }
}