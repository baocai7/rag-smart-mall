// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入IdWorker，生成持久化任务或审计主键。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入PublicProductSearchTelemetry，用于追加式脱敏搜索遥测，保留查询/品牌指纹、最多20条展示结果、模式、耗时与追踪信息。
import com.example.smartmall.search.domain.PublicProductSearchTelemetry;
// 引入PublicProductSearchTelemetryRepository，用于脱敏搜索遥测的追加存储端口。
import com.example.smartmall.search.domain.PublicProductSearchTelemetryRepository;
// 引入JsonProcessingException，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.core.JsonProcessingException;
// 引入ObjectMapper，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入保留插入顺序的映射，构建稳定JSON载荷。
import java.util.LinkedHashMap;
// 引入PreparedStatementSetter，通过参数化JDBC访问数据库。
import org.springframework.jdbc.core.PreparedStatementSetter;
// 引入JdbcTemplate，通过参数化JDBC访问数据库。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 将脱敏搜索条件和最多20条展示快照序列化为JSON写入搜索日志，明确这些数据并非完整重放记录。
public class JdbcPublicProductSearchTelemetryRepository implements PublicProductSearchTelemetryRepository {
    // 保存参数化SQL执行器，由当前对象后续步骤读取。
    private final JdbcTemplate jdbc;
    // 保存JSON序列化与树形比较工具，由当前对象后续步骤读取。
    private final ObjectMapper mapper;

    // 注入JdbcPublicProductSearchTelemetryRepository所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public JdbcPublicProductSearchTelemetryRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
        // 保存参数化SQL执行器，供该对象后续业务步骤使用。
        this.jdbc = jdbc;
        // 保存JSON序列化与树形比较工具，供该对象后续业务步骤使用。
        this.mapper = mapper;
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 追加脱敏搜索日志，保留实际模式、结果与最多20条展示快照。
    public void append(PublicProductSearchTelemetry telemetry) {
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 建立脱敏搜索条件元数据，按业务标识或字段名归并后续数据。
            var metadata = new LinkedHashMap<String, Object>();
            // 将遥测JSON结构版本写入脱敏搜索条件元数据的schemaVersion字段，保持输出结构与既定契约一致。
            metadata.put("schemaVersion", 1);
            // 将本次操作结果写入脱敏搜索条件元数据的outcome字段，保持输出结构与既定契约一致。
            metadata.put("outcome", telemetry.outcome().name());
            // 将必须同时满足的过滤条件写入脱敏搜索条件元数据的filters字段，保持输出结构与既定契约一致。
            metadata.put("filters", telemetry.filters());
            // 将检索总数写入脱敏搜索条件元数据的total字段，保持输出结构与既定契约一致。
            metadata.put("total", telemetry.total());
            // 将实际展示条数写入脱敏搜索条件元数据的returnedCount字段，保持输出结构与既定契约一致。
            metadata.put("returnedCount", telemetry.returnedCount());
            // 将总数是否精确写入脱敏搜索条件元数据的totalIsExact字段，保持输出结构与既定契约一致。
            metadata.put("totalIsExact", telemetry.totalIsExact());
            // 将索引结果是否被目录事实剔除写入脱敏搜索条件元数据的indexStale字段，保持输出结构与既定契约一致。
            metadata.put("indexStale", telemetry.indexStale());
            // 将实际检索模式写入脱敏搜索条件元数据的mode字段，保持输出结构与既定契约一致。
            metadata.put("mode", telemetry.actualMode());
            // 将降级原因写入脱敏搜索条件元数据的degradationReason字段，保持输出结构与既定契约一致。
            metadata.put("degradationReason", telemetry.degradationReason());
            // 将已发布读别名写入脱敏搜索条件元数据的readAlias字段，保持输出结构与既定契约一致。
            metadata.put("readAlias", telemetry.readAlias());
            // 计算并保存必须同时满足的过滤条件，供当前步骤的后续校验或结果组装使用。
            String filters = mapper.writeValueAsString(metadata);
            // 建立已验证目录或知识快照，按业务标识或字段名归并后续数据。
            var snapshot = new LinkedHashMap<String, Object>();
            // 将遥测JSON结构版本写入已验证目录或知识快照的schemaVersion字段，保持输出结构与既定契约一致。
            snapshot.put("schemaVersion", 1);
            // 将快照或确认作用范围写入已验证目录或知识快照的scope字段，保持输出结构与既定契约一致。
            snapshot.put("scope", "DISPLAYED_PAGE_TOP20");
            // 将是否可据此完整重放写入已验证目录或知识快照的completeReplay字段，保持输出结构与既定契约一致。
            snapshot.put("completeReplay", false);
            // 将结果列表写入已验证目录或知识快照的items字段，保持输出结构与既定契约一致。
            snapshot.put("items", telemetry.snapshot().stream().map(item -> {
                // 建立当前SQL记录，按业务标识或字段名归并后续数据。
                var row = new LinkedHashMap<String, Object>();
                // 将商品标识写入当前SQL记录的productId字段，保持输出结构与既定契约一致。
                row.put("productId", item.productId());
                // 将候选排名写入当前SQL记录的rank字段，保持输出结构与既定契约一致。
                row.put("rank", item.rank());
                // 将相关性分数写入当前SQL记录的score字段，保持输出结构与既定契约一致。
                row.put("score", item.score());
                // 将scoreType写入当前SQL记录的scoreType字段，保持输出结构与既定契约一致。
                row.put("scoreType", item.scoreType());
                // 将实际召回渠道写入当前SQL记录的channel字段，保持输出结构与既定契约一致。
                row.put("channel", item.channel());
                // 将商品业务版本写入当前SQL记录的productVersion字段，保持输出结构与既定契约一致。
                row.put("productVersion", item.productVersion());
                // 返回当前SQL记录。
                return row;
            }).toList());
            // 将限定为展示页前20条的结果快照序列化为JSON，供搜索日志追加。
            String snapshotJson = mapper.writeValueAsString(snapshot);
            // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
            jdbc.update("""
                    INSERT INTO mall_search_log
                      (id, user_id, session_hash, query_text, normalized_query, filters_json,
                       result_snapshot_json, hit_count, latency_ms, trace_id)
                    VALUES (?, NULL, NULL, ?, ?, CAST(? AS JSON), CAST(? AS JSON), ?, ?, ?)
                    """, (PreparedStatementSetter) statement -> {
                        // 把当前已验证业务值绑定到预编译SQL的对应占位符，不通过拼接写入外部值。
                        statement.setQueryTimeout(1);
                        // 生成任务或审计记录主键；标识分配不依赖外部请求传入的任意ID。
                        statement.setLong(1, IdWorker.getId());
                        // 把脱敏查询指纹绑定到预编译SQL的对应占位符，不通过拼接写入外部值。
                        statement.setString(2, telemetry.queryFingerprint());
                        // 把脱敏查询指纹绑定到预编译SQL的对应占位符，不通过拼接写入外部值。
                        statement.setString(3, telemetry.queryFingerprint());
                        // 把必须同时满足的过滤条件绑定到预编译SQL的对应占位符，不通过拼接写入外部值。
                        statement.setString(4, filters);
                        // 把snapshotJson绑定到预编译SQL的对应占位符，不通过拼接写入外部值。
                        statement.setString(5, snapshotJson);
                        // 把实际展示条数绑定到预编译SQL的对应占位符，不通过拼接写入外部值。
                        statement.setInt(6, telemetry.returnedCount());
                        // 把响应耗时毫秒数绑定到预编译SQL的对应占位符，不通过拼接写入外部值。
                        statement.setInt(7, telemetry.latencyMs());
                        // 把日志追踪标识绑定到预编译SQL的对应占位符，不通过拼接写入外部值。
                        statement.setString(8, telemetry.traceId());
                    });
        // JSON序列化失败时拒绝写入不完整记录。
        } catch (JsonProcessingException exception) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Search telemetry JSON could not be serialized.", exception);
        }
    }
}
