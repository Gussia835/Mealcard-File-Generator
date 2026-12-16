package ru.mealcard.config;

import com.sun.net.httpserver.HttpServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.mealcard.Base;
import ru.mealcard.accountsDispatcher.SyncDispatcherService;
import ru.mealcard.accountsDispatcher.TempToGenMergeService;
import ru.mealcard.controller.ErrorHandler;
import ru.mealcard.controller.GenerateHandler;
import ru.mealcard.controller.MockHandler;
import ru.mealcard.controller.SendHandler;
import ru.mealcard.metrics.MetricsHttpServer;
import ru.mealcard.service.DatabaseManager;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class App {

    private static final Logger logger = LoggerFactory.getLogger(App.class);

    private static HttpServer server;
    private static ExecutorService executor;
    private static MetricsHttpServer metricsServer;

    public static void start() {
        Config config = Config.getInstance();

        DatabaseManager db = DatabaseManager.getInstance();
        logger.info("Database initialized, migrations applied");

        executor = Executors.newFixedThreadPool(config.getPoolSize());

        
        try {
            server = HttpServer.create(new InetSocketAddress(config.getPort()), 0);

            server.createContext("/generate", new GenerateHandler(executor));
            server.createContext("/mock", new MockHandler(executor));
            server.createContext("/send", new SendHandler(executor));
            server.createContext("/error", new ErrorHandler(executor));

            server.setExecutor(executor);
            server.start();

            metricsServer = startMetricsServer(config);

            TempToGenMergeService.getInstance();
            SyncDispatcherService.getInstance();
            logger.info("Background services started");

        } catch (IOException e) {
            logger.error("Failed to start server: {}", e.getMessage(), e);
            executor.shutdown();
            db.shutdown();
            throw new IllegalStateException("Server start failed", e);
        }

        Runtime.getRuntime().addShutdownHook(new Thread(App::stop));
        logger.info("Server started on port {}", config.getPort());
    }

    public static void stop() {

        logger.info("Shutting down...");

        try {
            if (SyncDispatcherService.getInstance() != null) {
                SyncDispatcherService.getInstance().shutdown();
            }
        } catch (Exception e) {
            logger.warn("Failed to shutdown SyncDispatcherService: {}", e.getMessage());
        }

        try {
            if (TempToGenMergeService.getInstance() != null) {
                TempToGenMergeService.getInstance().shutdown();
            }
        } catch (Exception e) {
            logger.warn("Failed to shutdown TempToGenMergeService: {}", e.getMessage());
        }

        if (metricsServer != null) {
            metricsServer.stop();
            metricsServer = null;
        }
        if (server != null) server.stop(0);
        if (executor != null) executor.shutdown();

        try {
            DatabaseManager.getInstance().shutdown();
        } catch (Exception e) {
            logger.warn("Failed to shutdown DatabaseManager: {}", e.getMessage());
        }

        logger.info("Server stopped");
    }

    private static MetricsHttpServer startMetricsServer(Config config) {
        int metricsPort = config.getMetricsPort();
        try {
            MetricsHttpServer server = new MetricsHttpServer(metricsPort);
            server.start();
            return server;
        } catch (IOException e) {
            logger.error("Failed to start metrics server on port {}: {}", metricsPort, e.getMessage());
            return null;
        }
    }
}