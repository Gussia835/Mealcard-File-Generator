package ru.mealcard.utils.config;

public final class PropertyKeys {
    private PropertyKeys() {}

    public static final String FILE_PROPERTY = "/app.properties";

    public static final String PORT_KEY = "server.port";
    public static final String POOL_SIZE_KEY = "server.pool-size";
    public static final String METRICS_PORT_KEY = "metrics.port";

    public static final String ZONE_KEY = "timezone.zone";

    public static final String OUTPUT_DIR_KEY = "GeneratorFile.output-dir";

    public static final String SEND_URL_KEY = "send.url";
    public static final String SEND_CHUNK_SIZE_KEY = "send.chunkSize";

    public static final String GRPC_HOST_KEY = "grpc.host";
    public static final String GRPC_PORT_KEY = "grpc.port";

    public static final String DB_URL_KEY = "db.url";
    public static final String DB_USERNAME_KEY = "db.username";
    public static final String DB_PASSWORD_KEY = "db.password";
    public static final String DB_POOL_SIZE_KEY = "db.pool.size";
    public static final String LIQUIBASE_CHANGELOG_KEY = "liquibase.changelog";

    public static final String DB_CONNECTION_TIMEOUT_KEY = "db.connection-timeout";
    public static final String DB_IDLE_TIMEOUT_KEY = "db.idle-timeout";
    public static final String DB_MAX_LIFETIME_KEY = "db.max-lifetime";
    public static final String DB_CONNECTION_TEST_QUERY_KEY = "db.connection-test-query";

    public static final String TEMP_MERGE_INTERVAL_KEY = "temp.merge.interval.seconds";

    public static final String DISPATCHER_URL_KEY = "dispatcher.url";
    public static final String DISPATCHER_BATCH_SIZE_KEY = "dispatcher.batch.size";
    public static final String DISPATCHER_SYNC_INTERVAL_KEY = "dispatcher.sync.interval.seconds";
    public static final String DISPATCHER_REQUEST_TIMEOUT_KEY = "dispatcher.request.timeout.seconds";
}