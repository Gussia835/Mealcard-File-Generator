package ru.mealcard.accountsDispatcher;

import ru.mealcard.Base;
import ru.mealcard.config.Config;
import ru.mealcard.repository.AccountRepository;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class TempToGenMergeService extends Base {
    private final ScheduledExecutorService scheduler;
    private final AccountRepository accountRepository = AccountRepository.getInstance();

    private static volatile TempToGenMergeService instance;

    private TempToGenMergeService(long intervalSeconds) {
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "temp-merge-service");
            t.setDaemon(true);
            return t;
        });

        scheduler.scheduleAtFixedRate(
                this::mergeTempAccounts,
                0,
                intervalSeconds,
                TimeUnit.SECONDS
        );

        info("TempMergeService started, will merge every {} seconds", intervalSeconds);
    }

    public static TempToGenMergeService getInstance() {
        if (instance == null) {
            synchronized (TempToGenMergeService.class) {
                if (instance == null) {
                    long interval = Config.getInstance().getTempMergeIntervalSeconds();
                    instance = new TempToGenMergeService(interval);
                }
            }
        }
        return instance;
    }

    private void mergeTempAccounts() {
        try {
            accountRepository.mergeTempToGenerate();
        } catch (Exception e) {
            error("Failed to merge temp accounts: {}", e.getMessage(), e);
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
        info("TempMergeService shut down");
    }
}
