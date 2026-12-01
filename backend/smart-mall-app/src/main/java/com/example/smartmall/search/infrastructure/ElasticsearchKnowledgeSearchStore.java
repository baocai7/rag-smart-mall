// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ElasticsearchClient，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入FieldValue，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.FieldValue;
// 引入SortOrder，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.SortOrder;
// 引入Query，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
// 引入TextQueryType，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.query_dsl.TextQueryType;
// 引入KnowledgeSearchHit，用于知识检索返回的安全证据投影，校验正文哈希与来源、版本、页码、分数，供后续引用核验。
import com.example.smartmall.search.domain.KnowledgeSearchHit;
// 引入KnowledgeSearchIndexContract，用于约束知识索引命名空间、版本、向量维度与分词器，派生物理索引名和统一读别名。
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
// 引入KnowledgeSearchPage，用于单路知识召回结果，最多10条且分块ID唯一，每条命中必须来自声明的召回渠道。
import com.example.smartmall.search.domain.KnowledgeSearchPage;
// 引入KnowledgeSearchQuery，用于对已发布知识别名的一次有界召回，必须携带已验证活跃版本白名单，并在文本和向量中选择一种。
import com.example.smartmall.search.domain.KnowledgeSearchQuery;
// 引入KnowledgeSearchRetriever，用于知识检索渠道：BM25表示词项相关度召回，KNN表示向量近邻召回。
import com.example.smartmall.search.domain.KnowledgeSearchRetriever;
// 引入KnowledgeSearchStore，用于知识检索读取端口，由ES适配器返回单路候选及命中数量。
import com.example.smartmall.search.domain.KnowledgeSearchStore;
// 引入KnowledgeSearchUnavailableException，用于知识搜索依赖不可用的固定异常，避免向上层透传底层请求内容和异常详情。
import com.example.smartmall.search.domain.KnowledgeSearchUnavailableException;
// 引入JsonNode，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入IOException，识别ES客户端传输失败。
import java.io.IOException;
// 引入可追加列表，逐项组装候选、批次或条件。
import java.util.ArrayList;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

/** Reads only the published knowledge alias; no physical-index or MySQL fallback is allowed. */
// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 只从已发布知识别名读取BM25或kNN候选，并以活跃版本白名单限制结果；部分分片失败或非法投影均视为不可用。
public class ElasticsearchKnowledgeSearchStore implements KnowledgeSearchStore {

    // 保存Elasticsearch客户端，由当前对象后续步骤读取。
    private final ElasticsearchClient client;

    // 注入ElasticsearchKnowledgeSearchStore所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ElasticsearchKnowledgeSearchStore(ElasticsearchClient client) {
        // 保存Elasticsearch客户端，供该对象后续业务步骤使用。
        this.client = client;
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 只查询已发布知识别名并限定活跃版本白名单，校验每条证据投影与召回渠道。
    public KnowledgeSearchPage search(KnowledgeSearchIndexContract contract,
            // 声明或传递query（单路搜索或管理端筛选条件），保持调用参数与当前业务范围一致。
            KnowledgeSearchQuery query) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (contract == null || query == null) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge search contract and query are required.");
        }
        // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
        if (query.vectorQuery() && query.embedding().size() != contract.embeddingDimensions()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge query vector dimension differs from the index contract.");
        }
        // 取得必须同时满足的过滤条件：构造搜索硬过滤条件，使索引状态、类目、品牌、金额或知识活跃版本约束在召回前生效。
        Query filters = filters(query);
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 将Builder对象作为request。
            var request = new co.elastic.clients.elasticsearch.core.SearchRequest.Builder()
                    // 明确此次ES请求的物理索引或已发布读别名，避免通配符扩大访问范围。
                    .index(contract.readAlias()).size(query.limit())
                    // 拒绝部分分片成功、索引缺失和不可用索引，保证返回页是完整成功的检索结果。
                    .allowPartialSearchResults(false).allowNoIndices(false).ignoreUnavailable(false)
                    // 设置ES侧查询超时并要求返回命中总数，应用层仍使用自己的总截止时间。
                    .timeout("3s").trackTotalHits(total -> total.enabled(true))
                    // 只读取当前用途所需字段，搜索响应不返回原始向量或无关内部内容。
                    .source(source -> source.filter(filter -> filter.includes("chunkId", "sourceId",
                            "versionId", "productId", "pageFrom", "pageTo", "contentHash", "content")));
            // 检查向量元素有限、可表示为float32且不全为零，保证余弦检索输入有效。
            if (query.vectorQuery()) {
                // 使用已校验查询向量配置有界kNN，硬条件在候选截取前生效。
                request.knn(knn -> knn.field("embedding")
                        // 将向量元素转为ES dense_vector使用的float32数值，保持读写比较精度一致。
                        .queryVector(query.embedding().stream().map(Double::floatValue).toList())
                        // 配置向量近邻召回窗口与候选扫描量，并在召回前应用硬过滤。
                        .k(query.limit()).numCandidates(Math.max(100, query.limit() * 10)).filter(filters));
            // 当前条件未命中时转入另一条明确业务路径，沿用相同范围与结果校验。
            } else {
                // 使用服务端构造的条件片段和绑定参数读取清理任务。
                request.query(Query.of(builder -> builder.bool(bool -> bool
                        // BM25必须匹配配置的全文字段，不能仅靠硬过滤让不相关文档进入候选。
                        .must(must -> must.multiMatch(match -> match.query(query.text())
                                // 指定BM25查询字段及固定权重，使标题等主要字段贡献更高。
                                .type(TextQueryType.BestFields).fields("content")))
                        // 过滤缺失或不符合当前条件的数据，避免非法投影进入最终结果。
                        .filter(filters))));
            }
            // 使用服务端固定价格或相关度排序，并以业务ID稳定同分顺序。
            request.sort(sort -> sort.score(score -> score.order(SortOrder.Desc)))
                    // 设置相关度或服务端指定排序，并以商品/分块标识固定同分顺序。
                    .sort(sort -> sort.field(field -> field.field("chunkId").order(SortOrder.Asc)));
            // 执行已绑定别名、过滤、超时与返回字段的ES查询，随后检查完整响应与投影。
            var response = client.search(request.build(), JsonNode.class);
            // 租约失效、超过截止时间或线程中断时停止后续操作，防止过期worker继续提交。
            if (response.timedOut() || response.shards().failed().longValue() > 0
                    || response.hits().total() == null) {
                // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
                throw new KnowledgeSearchUnavailableException();
            }
            // 创建可追加的检索命中列表，按本步骤处理顺序收集数据。
            List<KnowledgeSearchHit> hits = new ArrayList<>();
            // 遍历当前召回命中，逐项处理并保持当前批次的业务约束。
            for (var hit : response.hits().hits()) {
                // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
                if (hit.id() == null || hit.source() == null) {
                    // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
                    throw new KnowledgeSearchUnavailableException();
                }
                // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
                hits.add(toHit(hit.id(), hit.score(), hit.source(), query.retriever()));
            }
            // 返回单路知识召回结果对象。
            return new KnowledgeSearchPage(hits, response.hits().total().value(), !query.vectorQuery(),
                    // 将查询形态映射为BM25或KNN渠道。
                    query.retriever());
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        } catch (IOException | RuntimeException exception) {
            // 核验当日不可用次数之间的约束，条件不满足时按当前分支拒绝或处理。
            if (exception instanceof KnowledgeSearchUnavailableException unavailable) {
                // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
                throw unavailable;
            }
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new KnowledgeSearchUnavailableException();
        }
    }

    // 构造搜索硬过滤条件，使索引状态、类目、品牌、金额或知识活跃版本约束在召回前生效。
    private Query filters(KnowledgeSearchQuery query) {
        // 创建可追加的必须同时满足的过滤条件，按本步骤处理顺序收集数据。
        List<Query> filters = new ArrayList<>();
        // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
        filters.add(Query.of(builder -> builder.terms(terms -> terms.field("versionId")
                // 按当前业务规则转换并收集候选，保持排名和窗口边界。
                .terms(values -> values.value(query.activeVersionIds().stream()
                        // 把当前集合逐项转换为当前步骤所需的结果投影，保持输入顺序。
                        .map(FieldValue::of).toList())))));
        // 已提供知识来源标识时才执行该可选分支，不把缺省值当作有效条件。
        if (query.sourceId() != null) {
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(Query.of(builder -> builder.term(term -> term.field("sourceId")
                    .value(query.sourceId()))));
        }
        // 已提供商品标识时才执行该可选分支，不把缺省值当作有效条件。
        if (query.productId() != null) {
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(Query.of(builder -> builder.bool(bool -> bool
                    // 商品知识检索允许绑定当前商品的片段或没有商品绑定的通用片段，至少满足其中一种。
                    .should(should -> should.term(term -> term.field("productId").value(query.productId())))
                    // 商品知识检索允许绑定当前商品的片段或没有商品绑定的通用片段，至少满足其中一种。
                    .should(should -> should.bool(none -> none.mustNot(mustNot -> mustNot
                            // 商品知识检索允许绑定当前商品的片段或没有商品绑定的通用片段，至少满足其中一种。
                            .exists(exists -> exists.field("productId")))))
                    // 商品知识检索允许绑定当前商品的片段或没有商品绑定的通用片段，至少满足其中一种。
                    .minimumShouldMatch("1"))));
        }
        // 返回本步骤结果：构造搜索硬过滤条件，使索引状态、类目、品牌、金额或知识活跃版本约束在召回前生效。
        return Query.of(builder -> builder.bool(bool -> bool.filter(filters)));
    }

    // 将当前候选或ES投影转换为上层使用的命中模型。
    private KnowledgeSearchHit toHit(String id, Double score, JsonNode source,
            // 声明或传递retriever（召回渠道），保持调用参数与当前业务范围一致。
            KnowledgeSearchRetriever retriever) {
        // 核验业务标识、来源文档或索引、知识分块文档标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!id.equals(requiredText(source, "chunkId"))) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalStateException("Knowledge search document identity is invalid.");
        }
        // 返回知识检索返回的安全证据投影对象。
        return new KnowledgeSearchHit(requiredText(source, "sourceId"), requiredText(source, "versionId"),
                // 按可选文本规则处理JSON缺失值和空值。
                id, optionalText(source, "productId"), optionalInteger(source, "pageFrom"),
                // 读取或比较可空页码，严格区分缺失值和整数值。
                optionalInteger(source, "pageTo"), requiredText(source, "contentHash"),
                // 从JSON投影读取必填非空文本，缺失或类型错误时拒绝该文档。
                requiredText(source, "content"), score == null ? 0 : score, retriever);
    }

    // 从JSON投影读取必填非空文本，缺失或类型错误时拒绝该文档。
    private String requiredText(JsonNode source, String field) {
        // 计算并保存待校验值，供当前步骤的后续校验或结果组装使用。
        JsonNode value = source.path(field);
        // 核验待校验值之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!value.isTextual() || value.textValue().isBlank()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Knowledge search document is missing " + field + ".");
        }
        // 返回本步骤结果：从JSON投影读取必填非空文本，缺失或类型错误时拒绝该文档。
        return value.textValue();
    }

    // 按可选文本规则处理JSON缺失值和空值。
    private String optionalText(JsonNode source, String field) {
        // 计算并保存待校验值，供当前步骤的后续校验或结果组装使用。
        JsonNode value = source.get(field);
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (value == null || value.isNull()) {
            // 返回未设置值。
            return null;
        }
        // 核验待校验值之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!value.isTextual()) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalStateException("Knowledge search document has an invalid " + field + ".");
        }
        // 返回本步骤结果：按可选文本规则处理JSON缺失值和空值。
        return value.textValue();
    }

    // 读取或比较可空页码，严格区分缺失值和整数值。
    private Integer optionalInteger(JsonNode source, String field) {
        // 计算并保存待校验值，供当前步骤的后续校验或结果组装使用。
        JsonNode value = source.get(field);
        // 返回本步骤结果：读取或比较可空页码，严格区分缺失值和整数值。
        return value == null || value.isNull() ? null
                : value.isIntegralNumber() && value.canConvertToInt() ? value.intValue() : invalidInteger(field);
    }

    // 拒绝ES投影中不符合页码类型的字段。
    private Integer invalidInteger(String field) {
        // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
        throw new IllegalStateException("Knowledge search document has an invalid " + field + ".");
    }
}
