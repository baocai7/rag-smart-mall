package com.example.smartmall.test;

import java.sql.SQLException;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Terminates only the calling transaction in a disposable *_it database, from a separate connection. */
public final class MySqlTransactionDisconnect {
    private MySqlTransactionDisconnect() { }

    public static void killCurrentTransaction(JdbcTemplate jdbc, DataSource dataSource) throws SQLException {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Fault injection requires an active test transaction");
        }
        String database = jdbc.queryForObject("SELECT DATABASE()", String.class);
        Long target = jdbc.queryForObject("SELECT CONNECTION_ID()", Long.class);
        if (database == null || !database.startsWith("smart_mall_") || !database.endsWith("_it") || target == null || target <= 0) {
            throw new IllegalStateException("Fault injection requires a disposable smart_mall_*_it database");
        }
        try (var control = dataSource.getConnection(); var statement = control.createStatement()) {
            if (!database.equals(control.getCatalog())) throw new IllegalStateException("Control database differs");
            try (var result = statement.executeQuery("SELECT CONNECTION_ID()")) {
                if (!result.next() || result.getLong(1) == target) throw new IllegalStateException("Control connection must be independent");
            }
            statement.execute("KILL CONNECTION " + target);
        }
    }
}
