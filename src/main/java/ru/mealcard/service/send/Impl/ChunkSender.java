package ru.mealcard.service.send.Impl;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Scope;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.InputStreamEntity;
import ru.mealcard.Base;
import ru.mealcard.exception.send.SendException;
import ru.mealcard.tracing.TracingRegistry;
import ru.mealcard.utils.send_models.Sender;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public class ChunkSender extends Base implements Sender {

    private final String sendTo;
    private final CloseableHttpClient client;

    public ChunkSender(String sendTo) {
        this.sendTo = sendTo;
        this.client = HttpClients.createDefault();
    }

    @Override
    public void send(Path filepath, Map<String, String> metadata) {
        TracingRegistry tracing = TracingRegistry.getInstance();
        Span span = tracing.tracer().spanBuilder("POST " + sendTo)
                .setSpanKind(SpanKind.CLIENT)
                .setAttribute("http.request.method", "POST")
                .setAttribute("url.full", sendTo)
                .startSpan();

        try (Scope ignored = span.makeCurrent()) {
            HttpPost post = createRequest(filepath, metadata);
            executeRequest(post, filepath);
        } catch (IOException | RuntimeException e) {
            span.recordException(e);
            span.setStatus(StatusCode.ERROR, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            if (e instanceof SendException sendException) {
                throw sendException;
            }
            error("chunked send failed: {}", e.getMessage(), e);
            throw new SendException("chunked send failed" + e.getMessage());
        } finally {
            span.end();
        }
    }

    private HttpPost createRequest(Path filepath, Map<String, String> metadata) throws IOException {

        HttpPost post = new HttpPost(sendTo);
        metadata.forEach((k, v) -> post.setHeader("X-Meta-" + k, v));
        post.setHeader("filename", filepath.getFileName().toString());
        TracingRegistry.getInstance().currentTraceHeaders().forEach(post::setHeader);


        InputStreamEntity entity = new InputStreamEntity(
                Files.newInputStream(filepath), -1, ContentType.APPLICATION_OCTET_STREAM);
        post.setEntity(entity);
        return post;
    }

    private void executeRequest(HttpPost post, Path filepath) throws IOException {
        try (CloseableHttpResponse response = client.execute(post)) {
            Span.current().setAttribute("http.response.status_code", response.getCode());
            int status = response.getCode() / 100;
            if (status != 2) {
                throw new SendException("chunked failed: HTTP " + response.getCode());
            }
            info("Chunked OK: {} ({} bytes)", filepath.getFileName(), Files.size(filepath));
        }
    }
}