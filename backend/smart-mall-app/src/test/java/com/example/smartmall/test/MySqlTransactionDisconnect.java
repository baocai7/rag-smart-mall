// 声明 com.example.smartmall.test 包，归属测试辅助对象。
package com.example.smartmall.test;

// 引入 SQLException，用于JDBC 数据库接口。
import java.sql.SQLException;
// 引入 DataSource，用于当前实现所需的第三方类型。
import javax.sql.DataSource;
// 引入 JdbcTemplate，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 TransactionSynchronizationManager，用于Spring 框架组件与集成接口。
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Terminates only the calling transaction in a disposable *_it database, from a separate connection. */
// 测试辅助工具：主动断开当前事务的 MySQL 连接，模拟提交或回滚阶段的连接故障。
public final class MySqlTransactionDisconnect {
    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private MySqlTransactionDisconnect() { }

    // 定位当前事务使用的 MySQL 连接并从另一个连接终止它，用于故障注入测试。
    public static void killCurrentTransaction(JdbcTemplate jdbc, DataSource dataSource) throws SQLException {
        // 检查 `!TransactionSynchronizationManager.isActualTransactionActive()`；条件满足时拒绝当前输入或状态。
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalStateException("Fault injection requires an active test transaction");
        }
        // 执行数据库单值查询，把结果保存到database。
        String database = jdbc.queryForObject("SELECT DATABASE()", String.class);
        // 执行数据库单值查询，把结果保存到目标对象。
        Long target = jdbc.queryForObject("SELECT CONNECTION_ID()", Long.class);
        // 检查 `database == null || !database.startsWith("smart_mall_") || !database.endsWith("_it") || target == null || tar…`；条件满足时拒绝当前输入或状态。
        if (database == null || !database.startsWith("smart_mall_") || !database.endsWith("_it") || target == null || target <= 0) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalStateException("Fault injection requires a disposable smart_mall_*_it database");
        }
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try (var control = dataSource.getConnection(); var statement = control.createStatement()) {
            // 检查 `!database.equals(control.getCatalog())`；条件满足时拒绝当前输入或状态。
            if (!database.equals(control.getCatalog())) throw new IllegalStateException("Control database differs");
            // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
            try (var result = statement.executeQuery("SELECT CONNECTION_ID()")) {
                // 检查 `!result.next() || result.getLong(1) == target`；条件满足时拒绝当前输入或状态。
                if (!result.next() || result.getLong(1) == target) throw new IllegalStateException("Control connection must be independent");
            }
            // 通过 `statement.execute("KILL CONNECTION " + target)` 完成当前依赖调用或数据转换。
            statement.execute("KILL CONNECTION " + target);
        }
    }
}
