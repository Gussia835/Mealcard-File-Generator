package ru.mealcard.repository;

import ru.mealcard.Base;
import ru.mealcard.service.DatabaseManager;
import ru.mealcard.utils.enums.BatchStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class AccountRepository extends Base {

    private static final String INSERT_TEMP_SQL =
            "INSERT INTO temp_generate_account (account) VALUES (?)";

    private static final String TRUNCATE_TEMP_SQL =
            "TRUNCATE TABLE temp_generate_account";

    private static final String MERGE_SQL =
            """
            INSERT INTO generate_account (account, is_register_dispatcher, created_at, updated_at)
            SELECT DISTINCT account, false, NOW(), NOW()
            FROM temp_generate_account
            ON CONFLICT (account) DO NOTHING
            """;

    private static final String SELECT_UNREGISTERED_SQL =
            """
            SELECT account FROM generate_account
            WHERE is_register_dispatcher = false
            ORDER BY created_at
            LIMIT ?
            FOR UPDATE SKIP LOCKED
            """;

    private static final String UPDATE_STATUS_SQL =
            """
            UPDATE generate_account 
            SET is_register_dispatcher = ?, batch_uuid = ?, updated_at = NOW()
            WHERE account = ANY(?)
            """;

    private static final String INSERT_LOG_SQL =
            """
            INSERT INTO transaction_dispatcher 
            (batch_uuid, status, request_payload, response_payload, http_status, accounts_count, created_at, updated_at)
            VALUES (?, ?, ?, ?, ?, ?, NOW(), NOW())
            """;

    private static volatile AccountRepository instance;

    private AccountRepository() {}

    public static AccountRepository getInstance() {
        if (instance == null) {
            synchronized (AccountRepository.class) {
                if (instance == null) {
                    instance = new AccountRepository();
                }
            }
        }
        return instance;
    }

    /*
    Запись в temp
     */
    public void saveAccountsToTempBatch(List<String> accounts) {
        if (accounts == null || accounts.isEmpty()) return;

        try (Connection conn = DatabaseManager.getInstance().getConnection()) {
            conn.setAutoCommit(false);

            try (PreparedStatement ps = conn.prepareStatement(INSERT_TEMP_SQL)) {
                for (String account : accounts) {
                    ps.setString(1, account);
                    ps.addBatch();
                }
                ps.executeBatch();
            }

            conn.commit();
            info("Saved {} accounts to temp table", accounts.size());
        } catch (SQLException e) {
            error("Failed to save accounts to temp: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to save accounts to temp", e);
        }
    }

    /*
    Перелив в enerate из temp
     */
    public void mergeTempToGenerate() {
        try (Connection conn = DatabaseManager.getInstance().getConnection()) {
            conn.setAutoCommit(false);

            int merged;
            try (PreparedStatement ps = conn.prepareStatement(MERGE_SQL)) {
                merged = ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(TRUNCATE_TEMP_SQL)) {
                ps.executeUpdate();
            }

            conn.commit();
            info("Merged {} unique accounts from temp to generate_account", merged);
        } catch (SQLException e) {
            error("Failed to merge temp to generate_account: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to merge accounts", e);
        }
    }

    /*
      Захватывает пачку незарегистрированных счетов с блокировкой.
     */
    public List<String> fetchUnregisteredAccounts(Connection conn, int batchSize) throws SQLException {
        List<String> accounts = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(SELECT_UNREGISTERED_SQL)) {
            ps.setInt(1, batchSize);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    accounts.add(rs.getString("account"));
                }
            }
        }
        return accounts;
    }

    /*
     * Обновляет статусы счетов в рамках переданной транзакции.
     */
    public void updateAccountsStatus(Connection conn, List<String> accounts,
                                     UUID batchUuid, boolean success) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(UPDATE_STATUS_SQL)) {
            ps.setBoolean(1, success);
            ps.setObject(2, batchUuid);
            ps.setArray(3, conn.createArrayOf("VARCHAR", accounts.toArray()));
            ps.executeUpdate();
        }
    }

    /*
     * Записывает лог транзакции в рамках переданной транзакции.
     */
    public void insertTransactionLog(Connection conn, UUID batchUuid, BatchStatus status,
                                     int httpStatus, String requestPayload, String responsePayload,
                                     int accountsCount) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_LOG_SQL)) {
            ps.setObject(1, batchUuid);
            ps.setString(2, status.getValue());
            ps.setString(3, requestPayload);
            ps.setString(4, responsePayload);
            ps.setInt(5, httpStatus);
            ps.setInt(6, accountsCount);
            ps.executeUpdate();
        }
    }
}