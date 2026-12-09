package ru.mealcard.service;

import com.zaxxer.hikari.HikariConfig;
import liquibase.Liquibase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import ru.mealcard.Base;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.SQLException;

public class DatabaseManager extends Base {

    private static DatabaseManager instance;
    private final HikariDataSource dataSource;

    private DatabaseManager() {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(getConfig().getDbUrl());
        config.setUsername(getConfig().getDbUsername());
        config.setPassword(getConfig().getDbPassword());
        config.setMaximumPoolSize(getConfig().getDbPoolSize());
        config.setConnectionTimeout(getConfig().getDbConnectionTimeout());
        config.setIdleTimeout(getConfig().getDbIdleTimeout());
        config.setMaxLifetime(getConfig().getDbMaxLifetime());
        config.setConnectionTestQuery(getConfig().getDbConnectionTestQuery());

        this.dataSource = new HikariDataSource(config);
        info("HikariCP pool initialized with {} connections", getConfig().getDbPoolSize());

        runLiquibase();
    }

    public static synchronized DatabaseManager getInstance() {
        if (instance == null) {
            instance = new DatabaseManager();
        }
        return instance;
    }

    private void runLiquibase() {
        try (Connection conn = dataSource.getConnection()) {
            Liquibase liquibase = new Liquibase(
                    getConfig().getLiquibaseChangelog(),
                    new ClassLoaderResourceAccessor(),
                    new JdbcConnection(conn)
            );
            liquibase.update("");
            info("Liquibase migrations applied successfully");
        } catch (Exception e) {
            error("Failed to apply Liquibase migrations. Application will not start.", e);
            throw new RuntimeException("Database initialization failed", e);
        }
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public void shutdown() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
            info("HikariCP pool shut down gracefully");
        }
    }
}
