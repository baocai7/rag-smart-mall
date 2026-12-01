// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入BigDecimal，精确表示金额或检查无符号ID范围。
import java.math.BigDecimal;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

/** Redacted, append-only public search telemetry; never contains vectors or provider payloads. */
// 追加式脱敏搜索遥测，保留查询/品牌指纹、最多20条展示结果、模式、耗时与追踪信息。
public record PublicProductSearchTelemetry(
        // 声明或传递queryFingerprint（脱敏查询指纹），保持调用参数与当前业务范围一致。
        String queryFingerprint,
        // 声明或传递filters（必须同时满足的过滤条件），保持调用参数与当前业务范围一致。
        Filters filters,
        // 声明或传递snapshot（已验证目录或知识快照），保持调用参数与当前业务范围一致。
        List<SnapshotItem> snapshot,
        // 声明或传递outcome（本次操作结果），保持调用参数与当前业务范围一致。
        Outcome outcome,
        // 声明或传递total（检索总数），保持调用参数与当前业务范围一致。
        long total,
        // 声明或传递returnedCount（实际展示条数），保持调用参数与当前业务范围一致。
        int returnedCount,
        // 声明或传递totalIsExact（总数是否精确），保持调用参数与当前业务范围一致。
        boolean totalIsExact,
        // 声明或传递indexStale（索引结果是否被目录事实剔除），保持调用参数与当前业务范围一致。
        boolean indexStale,
        // 声明或传递actualMode（实际检索模式），保持调用参数与当前业务范围一致。
        String actualMode,
        // 声明或传递degradationReason（降级原因），保持调用参数与当前业务范围一致。
        String degradationReason,
        // 声明或传递readAlias（已发布读别名），保持调用参数与当前业务范围一致。
        String readAlias,
        // 声明或传递latencyMs（响应耗时毫秒数），保持调用参数与当前业务范围一致。
        int latencyMs,
        // 声明或传递traceId（日志追踪标识），保持调用参数与当前业务范围一致。
        String traceId) {
    // 校验脱敏指纹、结果计数、耗时和追踪ID，复制展示页快照后限制其最大条数。
    public PublicProductSearchTelemetry {
        // 遥测必须使用版本化HMAC指纹、有效条件与结果类型，计数和耗时应处于合理范围。
        if (!validFingerprint(queryFingerprint) || filters == null || outcome == null
                // 总数非负，实际返回数限定0到100，耗时不能为负。
                || total < 0 || returnedCount < 0 || returnedCount > 100 || latencyMs < 0
                // 追踪ID必须是26位规范ULID字符，避免任意值进入日志关联字段。
                || traceId == null || !traceId.matches("[0-9A-HJKMNP-TV-Z]{26}")) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalArgumentException("Search telemetry is invalid.");
        }
        // 将已验证目录或知识快照保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        snapshot = snapshot == null ? List.of() : List.copyOf(snapshot);
        // 最多保存20条展示结果；搜索不可用时不能夹带看似成功的结果快照。
        if (snapshot.size() > 20 || (outcome == Outcome.SEARCH_UNAVAILABLE && !snapshot.isEmpty())) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Search telemetry snapshot exceeds its bounds.");
        }
    }

    // 固定枚举含义：SUCCESS：正常展示结果；NO_RESULTS：合法检索但无结果；DEGRADED：模型降级；INDEX_STALE：被当前目录核验剔除了索引命中；SEARCH_UNAVAILABLE：搜索依赖不可用。
    public enum Outcome { SUCCESS, NO_RESULTS, DEGRADED, INDEX_STALE, SEARCH_UNAVAILABLE }
    // 固定枚举含义：BM25：倒排词项相关度召回；RRF：倒数排名融合分数。
    public enum ScoreType { BM25, RRF }

    // 脱敏搜索过滤条件，只记录品牌指纹而不是原始品牌文本。
    public record Filters(String categoryId, String brandFingerprint, BigDecimal minPrice,
            // 声明或传递maxPrice（价格上界）、onlyInStock（仅有库存条件）、sort（服务端排序策略）、page（页码或单路结果页）、size（每页条数），保持调用参数与当前业务范围一致。
            BigDecimal maxPrice, boolean onlyInStock, ProductSearchSort sort, int page, int size,
            // 声明或传递requestedHybrid（用户是否请求混合检索），保持调用参数与当前业务范围一致。
            boolean requestedHybrid) {
        // 品牌条件可以不填，提供时必须已转成版本化HMAC指纹。
        public Filters {
            // 拒绝原始品牌值冒充脱敏指纹写入遥测。
            if (brandFingerprint != null && !validFingerprint(brandFingerprint)) {
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalArgumentException("Brand telemetry requires a fingerprint.");
            }
        }
    }

    // 展示页中的单个搜索结果快照，保留商品、排名、分数类型及版本。
    public record SnapshotItem(String productId, int rank, double score, ScoreType scoreType,
            // 声明或传递channel（实际召回渠道）、productVersion（商品业务版本），保持调用参数与当前业务范围一致。
            String channel, long productVersion) {
        // 每条快照必须有合法商品ID、正排名、有限分数、分数类型和允许的检索渠道。
        public SnapshotItem {
            // 快照商品ID必须是规范正十进制，排名从1开始。
            if (productId == null || !productId.matches("[1-9][0-9]{0,18}") || rank < 1
                    // 分数必须有限、分数类型必须明确、商品版本必须非负。
                    || !Double.isFinite(score) || scoreType == null || productVersion < 0
                    // 只允许BM25、HYBRID和BM25_FALLBACK这三种实际渠道。
                    || !List.of("BM25", "HYBRID", "BM25_FALLBACK").contains(channel)) {
                // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
                throw new IllegalArgumentException("Search telemetry snapshot is invalid.");
            }
        }
    }

    // 校验指纹是否使用hmac:v1前缀和64位小写十六进制摘要。
    private static boolean validFingerprint(String value) {
        // 脱敏指纹要求hmac:v1前缀和64位小写十六进制摘要。
        return value != null && value.matches("hmac:v1:[0-9a-f]{64}");
    }
}
