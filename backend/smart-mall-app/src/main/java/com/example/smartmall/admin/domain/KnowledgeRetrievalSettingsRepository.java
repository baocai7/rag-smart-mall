// 声明知识检索阈值与召回数量配置所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.domain;

// 引入 Instant：处理业务时间、时区及有效期。
import java.time.Instant;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;

// 定义知识检索阈值与召回数量配置端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface KnowledgeRetrievalSettingsRepository {
    // 按数据库中当前用户、角色及权限关系核实管理权限。
    boolean mayManage(long actorId);
    // 读取当前生效的配置版本。
    Optional<Version> active();
    // legacy。
    List<LegacyValue> legacy();
    // 读取按版本排列的配置历史。
    List<Version> history();
    // 按预期旧版本退役生效配置，用影响行数判定并发冲突。
    boolean retire(int expectedVersion);
    // 计算后续配置版本号。
    int nextVersion();
    // 持久化新的配置版本并返回记录。
    Version insert(int version, String valueJson, long actorId);
    // 持久化本次操作的审计信息。
    void audit(long actorId, String traceId, long targetId, String beforeJson, String afterJson);

    // 以不可变记录承载知识检索阈值与召回数量配置的 Version，供层间传递或形成快照。
    record Version(long id, int version, String valueJson, boolean sensitive, String status,
            // 接收配置生效时间，供本方法或记录组件使用。
            Instant effectiveAt) { }
    // 以不可变记录承载知识检索阈值与召回数量配置的 LegacyValue，供层间传递或形成快照。
    record LegacyValue(String key,int version,String valueJson,boolean sensitive,String status,Instant effectiveAt) { }
}
