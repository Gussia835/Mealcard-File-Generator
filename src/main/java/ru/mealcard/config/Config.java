package ru.mealcard.config;

import ru.mealcard.Base;
import ru.mealcard.utils.config.PropertyKeys;
import java.nio.file.Path;
import java.util.Properties;

import static java.lang.System.getProperty;

public class Config extends Base {
    private static final Properties PROPERTIES = new Properties();
    private static final PropertyLoader PROPERTY_LOADER = PropertyLoader.getInstance();
    private static final Config INSTANCE = new Config();

    private Config() {
        PROPERTY_LOADER.load(PROPERTIES);
    }

    public static Config getInstance() {
        return INSTANCE;
    }

    private String get(String key, String def) {
        return PROPERTIES.getProperty(key, def);
    }

    public int getPort() {
        return Integer.parseInt(get(PropertyKeys.PORT_KEY, "90"));
    }

    public int getPoolSize() {
        return Integer.parseInt(get(PropertyKeys.POOL_SIZE_KEY, "2"));
    }

    public int getMetricsPort() {
        String envPort = System.getenv("METRICS_PORT");
        if (envPort != null && !envPort.trim().isEmpty()) {
            return Integer.parseInt(envPort.trim());
        }
        return Integer.parseInt(get(PropertyKeys.METRICS_PORT_KEY, "8090"));
    }

    public String getZone() {
        return get(PropertyKeys.ZONE_KEY, "Europe/Moscow");
    }

    public Path getOutputDir() {
        return Path.of(get(PropertyKeys.OUTPUT_DIR_KEY, "out/cards"));
    }

    public String getSendUrl() {
        String envUrl = System.getenv("SEND_URL");
        if (envUrl != null && !envUrl.trim().isEmpty()) {
            return envUrl.trim();
        }
        return get(PropertyKeys.SEND_URL_KEY, "http://localhost:666/files");
    }

    public String getDbUrl() {
        String url = get(PropertyKeys.DB_URL_KEY, null);
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("Required property 'db.url' is missing in app.properties");
        }
        return url;
    }

    public String getDbUsername() {
        String user = get(PropertyKeys.DB_USERNAME_KEY, null);
        if (user == null || user.isBlank()) {
            throw new IllegalStateException("Required property 'db.username' is missing in app.properties");
        }
        return user;
    }

    public String getDbPassword() {

        return get(PropertyKeys.DB_PASSWORD_KEY, "");
    }

    public int getDbPoolSize() {
        try {
            return Integer.parseInt(get(PropertyKeys.DB_POOL_SIZE_KEY, "10"));
        } catch (NumberFormatException e) {
            warn("Invalid db.pool.size, using default 10");
            return 10;
        }
    }

    public long getTempMergeIntervalSeconds() {
        try {
            return Long.parseLong(get(PropertyKeys.TEMP_MERGE_INTERVAL_KEY, "5"));
        } catch (NumberFormatException e) {
            warn("Invalid temp.merge.interval.seconds, using default 5");
            return 5;
        }
    }

    public int getDbConnectionTimeout() {
        return Integer.parseInt(get(PropertyKeys.DB_CONNECTION_TIMEOUT_KEY, "30000"));
    }

    public int getDbIdleTimeout() {
        return Integer.parseInt(get(PropertyKeys.DB_IDLE_TIMEOUT_KEY, "600000"));
    }

    public int getDbMaxLifetime() {
        return Integer.parseInt(get(PropertyKeys.DB_MAX_LIFETIME_KEY, "1800000"));
    }

    public String getDbConnectionTestQuery() {
        return get(PropertyKeys.DB_CONNECTION_TEST_QUERY_KEY, "SELECT 1");
    }

    public String getLiquibaseChangelog() {
        String path = get(PropertyKeys.LIQUIBASE_CHANGELOG_KEY, null);
        if (path == null || path.isBlank()) {
            throw new IllegalStateException("Required property 'liquibase.changelog' is missing in app.properties");
        }
        return path;
    }

    public int getChunkSize() {
        return Integer.parseInt(get(PropertyKeys.SEND_CHUNK_SIZE_KEY, "1048576"));
    }

    public String getGrpcHost() {
        String envHost = System.getenv("GRPC_HOST");
        if (envHost != null && !envHost.trim().isEmpty()) {
            return envHost.trim();
        }
        return get(PropertyKeys.GRPC_HOST_KEY, "localhost");
    }

    public int getGrpcPort() {
        String envPort = System.getenv("GRPC_PORT");
        if (envPort != null && !envPort.trim().isEmpty()) {
            return Integer.parseInt(envPort.trim());
        }
        return Integer.parseInt(get(PropertyKeys.GRPC_PORT_KEY, "6666"));
    }

    public String getDispatcherUrl() {
        return get(PropertyKeys.DISPATCHER_URL_KEY, "http://localhost:8080");
    }

    public int getDispatcherBatchSize() {
        try {
            return Integer.parseInt(get(PropertyKeys.DISPATCHER_BATCH_SIZE_KEY, "100"));
        } catch (NumberFormatException e) {
            warn("Invalid dispatcher.batch.size, using default 100");
            return 100;
        }
    }

    public long getDispatcherSyncIntervalSeconds() {
        try {
            return Long.parseLong(get(PropertyKeys.DISPATCHER_SYNC_INTERVAL_KEY, "10"));
        } catch (NumberFormatException e) {
            warn("Invalid dispatcher.sync.interval.seconds, using default 10");
            return 10;
        }
    }

    public int getDispatcherRequestTimeoutSeconds() {
        try {
            return Integer.parseInt(get(PropertyKeys.DISPATCHER_REQUEST_TIMEOUT_KEY, "30"));
        } catch (NumberFormatException e) {
            warn("Invalid dispatcher.request.timeout.seconds, using default 30");
            return 30;
        }
    }
}