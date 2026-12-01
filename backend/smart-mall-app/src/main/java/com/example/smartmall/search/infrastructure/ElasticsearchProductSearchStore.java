// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ElasticsearchClient，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入SortOrder，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.SortOrder;
// 引入TextQueryType，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.query_dsl.TextQueryType;
// 引入Query，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
// 引入ProductSearchHit，用于商品索引命中投影。
import com.example.smartmall.search.domain.ProductSearchHit;
// 引入ProductSearchIndexContract，用于商品索引的命名、代际和向量维度契约。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入ProductSearchPage，用于单路商品搜索分页，BM25总数精确，kNN总数只表示有界候选窗口。
import com.example.smartmall.search.domain.ProductSearchPage;
// 引入ProductSearchQuery，用于单路商品召回条件，校验金额、标识、分页窗口与向量合法性。
import com.example.smartmall.search.domain.ProductSearchQuery;
// 引入ProductSearchStore，用于商品搜索只读端口，由适配器查询已发布别名，不提供MySQL全表扫描回退。
import com.example.smartmall.search.domain.ProductSearchStore;
// 引入ProductSearchSort，用于服务端限定的商品排序策略，外部字符串不能直接成为ES字段名或表达式。
import com.example.smartmall.search.domain.ProductSearchSort;
// 引入ProductSearchUnavailableException，用于商品搜索不可用的固定异常，公开接口据此返回503而非假装零结果。
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
// 引入JsonNode，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入IOException，识别ES客户端传输失败。
import java.io.IOException;
// 引入BigDecimal，精确表示金额或检查无符号ID范围。
import java.math.BigDecimal;
// 引入可追加列表，逐项组装候选、批次或条件。
import java.util.ArrayList;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

/** Reads the published product alias; it never falls back to MySQL. */
// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 通过已发布商品读别名执行BM25或kNN，支持服务端限定过滤与排序，并校验命中投影合法性。
public class ElasticsearchProductSearchStore implements ProductSearchStore {
    // 保存Elasticsearch客户端，由当前对象后续步骤读取。
    private final ElasticsearchClient client;

    // 注入ElasticsearchProductSearchStore所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ElasticsearchProductSearchStore(ElasticsearchClient client) {
        // 保存Elasticsearch客户端，供该对象后续业务步骤使用。
        this.client = client;
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 构造商品读别名上的BM25或kNN查询，应用硬过滤和固定排序，并严格校验完整响应。
    public ProductSearchPage search(ProductSearchIndexContract contract, ProductSearchQuery query) {
        // 在创建或访问正式商品索引前要求向量维度已经锁定。
        contract.requireProvisionable();
        // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
        if (!query.embedding().isEmpty() && query.embedding().size() != contract.embeddingDimensions()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Query vector dimension differs from the product index contract.");
        }
        // 取得必须同时满足的过滤条件：构造搜索硬过滤条件，使索引状态、类目、品牌、金额或知识活跃版本约束在召回前生效。
        Query filters = filters(query);
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 将Builder对象作为request。
            var request = new co.elastic.clients.elasticsearch.core.SearchRequest.Builder()
                    // 明确此次ES请求的物理索引或已发布读别名，避免通配符扩大访问范围。
                    .index(contract.readAlias()).from(query.offset()).size(query.pageSize())
                    // 拒绝部分分片成功、索引缺失和不可用索引，保证返回页是完整成功的检索结果。
                    .allowPartialSearchResults(false).allowNoIndices(false).ignoreUnavailable(false)
                    // 设置ES侧查询超时并要求返回命中总数，应用层仍使用自己的总截止时间。
                    .timeout("3s").trackTotalHits(total -> total.enabled(true))
                    // 只读取当前用途所需字段，搜索响应不返回原始向量或无关内部内容。
                    .source(source -> source.filter(filter -> filter.includes("productId", "title", "brandName",
                            "categoryId", "priceMin", "priceMax", "stockAvailable", "status", "version")));
            // 核验单路搜索或管理端筛选条件、服务端排序策略之间的约束，条件不满足时按当前分支拒绝或处理。
            if (query.sort() != ProductSearchSort.RELEVANCE) {
                // 使用服务端固定价格或相关度排序，并以业务ID稳定同分顺序。
                request.sort(sort -> sort.field(field -> field.field("priceMin").order(
                        // 传递服务端排序策略，用于当前结果组装或下一步核验。
                        query.sort() == ProductSearchSort.PRICE_ASC ? SortOrder.Asc : SortOrder.Desc)));
            }
            // 使用服务端固定价格或相关度排序，并以业务ID稳定同分顺序。
            request.sort(sort -> sort.score(score -> score.order(SortOrder.Desc)))
                    // 设置相关度或服务端指定排序，并以商品/分块标识固定同分顺序。
                    .sort(sort -> sort.field(field -> field.field("productId").order(SortOrder.Asc)));
            // 根据是否携带向量选择关键词或kNN分路，并维持每次只使用一种召回方式的约束。
            if (!query.embedding().isEmpty()) {
                // 使用已校验查询向量配置有界kNN，硬条件在候选截取前生效。
                request.knn(knn -> knn.field("embedding").queryVector(query.embedding().stream()
                        // 将向量元素转为ES dense_vector使用的float32数值，保持读写比较精度一致。
                        .map(Double::floatValue).toList()).k(ProductSearchQuery.VECTOR_CANDIDATE_WINDOW)
                        // 将硬条件应用为过滤，避免不符合状态或业务范围的记录进入候选。
                        .numCandidates(300).filter(filters));
            // 当前条件未命中时转入另一条明确业务路径，沿用相同范围与结果校验。
            } else {
                // 使用服务端构造的条件片段和绑定参数读取清理任务。
                request.query(textQuery(query, filters));
            }
            // 执行已绑定别名、过滤、超时与返回字段的ES查询，随后检查完整响应与投影。
            var response = client.search(request.build(), JsonNode.class);
            // 租约失效、超过截止时间或线程中断时停止后续操作，防止过期worker继续提交。
            if (response.timedOut() || response.shards().failed().longValue() > 0
                    || response.hits().total() == null) {
                // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
                throw new ProductSearchUnavailableException();
            }
            // 计算并保存检索总数，供当前步骤的后续校验或结果组装使用。
            long total = response.hits().total().value();
            // 创建可追加的检索命中列表，按本步骤处理顺序收集数据。
            List<ProductSearchHit> hits = new ArrayList<>();
            // 遍历当前召回命中，逐项处理并保持当前批次的业务约束。
            for (var hit : response.hits().hits()) {
                // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
                if (hit.id() == null || hit.source() == null) {
                    // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
                    throw new ProductSearchUnavailableException();
                }
                // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
                hits.add(toHit(hit.id(), hit.score(), hit.source()));
            }
            // 返回单路商品搜索分页对象。
            return new ProductSearchPage(hits, total, query.embedding().isEmpty(), query.page(), query.pageSize());
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        } catch (IOException | RuntimeException exception) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new ProductSearchUnavailableException();
        }
    }

    // 构造BM25多字段查询，商品标题权重高于副标题、卖点和描述，并叠加硬过滤。
    private Query textQuery(ProductSearchQuery query, Query filters) {
        // 核验单路搜索或管理端筛选条件、查询文本之间的约束，条件不满足时按当前分支拒绝或处理。
        if (query.text().isBlank()) {
            // 返回必须同时满足的过滤条件。
            return filters;
        }
        // 返回本步骤结果：构造BM25多字段查询，商品标题权重高于副标题、卖点和描述，并叠加硬过滤。
        return Query.of(builder -> builder.bool(bool -> bool.must(must -> must.multiMatch(match -> match
                // 使用best_fields模式计算商品文本相关度，字段权重由服务端固定。
                .query(query.text()).type(TextQueryType.BestFields)
                // 指定BM25查询字段及固定权重，使标题等主要字段贡献更高。
                .fields("title^4", "subtitle^2", "sellingPoints^2", "description")))
                // 过滤缺失或不符合当前条件的数据，避免非法投影进入最终结果。
                .filter(filters)));
    }

    // 构造搜索硬过滤条件，使索引状态、类目、品牌、金额或知识活跃版本约束在召回前生效。
    private Query filters(ProductSearchQuery query) {
        // 创建可追加的必须同时满足的过滤条件，按本步骤处理顺序收集数据。
        List<Query> filters = new ArrayList<>();
        // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
        filters.add(Query.of(builder -> builder.term(term -> term.field("status").value("ON_SALE"))));
        // 已提供类目标识时才执行该可选分支，不把缺省值当作有效条件。
        if (query.categoryId() != null) {
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(Query.of(builder -> builder.term(term -> term.field("categoryPath")
                    .value(query.categoryId()))));
        }
        // 已提供品牌标识时才执行该可选分支，不把缺省值当作有效条件。
        if (query.brandId() != null) {
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(Query.of(builder -> builder.term(term -> term.field("brandId")
                    .value(query.brandId()))));
        }
        // 已提供品牌名称时才执行该可选分支，不把缺省值当作有效条件。
        if (query.brandName() != null) {
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(Query.of(builder -> builder.term(term -> term.field("brandName")
                    .value(query.brandName()))));
        }
        // 核验单路搜索或管理端筛选条件、仅有库存条件之间的约束，条件不满足时按当前分支拒绝或处理。
        if (query.onlyInStock()) {
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(Query.of(builder -> builder.term(term -> term.field("stockAvailable").value(true))));
        }
        // 核验单路搜索或管理端筛选条件、价格下界、价格上界之间的约束，条件不满足时按当前分支拒绝或处理。
        if (query.minPrice() != null || query.maxPrice() != null) {
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            filters.add(Query.of(builder -> builder.range(range -> range.number(number -> number.field("priceMin")
                    // 仅在提供对应价格边界时加入闭区间金额限制。
                    .gte(query.minPrice() == null ? null : query.minPrice().doubleValue())
                    // 仅在提供对应价格边界时加入闭区间金额限制。
                    .lte(query.maxPrice() == null ? null : query.maxPrice().doubleValue())))));
        }
        // 返回本步骤结果：构造搜索硬过滤条件，使索引状态、类目、品牌、金额或知识活跃版本约束在召回前生效。
        return Query.of(builder -> builder.bool(bool -> bool.filter(filters)));
    }

    // 将当前候选或ES投影转换为上层使用的命中模型。
    private ProductSearchHit toHit(String id, Double score, JsonNode source) {
        // 核验业务标识、来源文档或索引、商品标识、索引库存提示之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!id.equals(requiredText(source, "productId")) || !source.path("stockAvailable").isBoolean()
                || !source.path("version").isIntegralNumber() || !source.path("version").canConvertToLong()) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalStateException("Search document has an invalid projection identity.");
        }
        // 返回商品索引命中投影对象。
        return new ProductSearchHit(id, requiredText(source, "title"), optionalText(source, "brandName"),
                // 按可选文本规则处理JSON缺失值和空值。
                optionalText(source, "categoryId"), decimal(source, "priceMin"), decimal(source, "priceMax"),
                source.path("stockAvailable").asBoolean(false), requiredText(source, "status"),
                source.path("version").longValue(), score == null ? 0 : score);
    }

    // 从JSON投影读取必填非空文本，缺失或类型错误时拒绝该文档。
    private String requiredText(JsonNode source, String field) {
        // 计算并保存待校验值，供当前步骤的后续校验或结果组装使用。
        JsonNode value = source.path(field);
        // 核验待校验值之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!value.isTextual() || value.textValue().isBlank()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Search document is missing " + field + ".");
        }
        // 返回本步骤结果：从JSON投影读取必填非空文本，缺失或类型错误时拒绝该文档。
        return value.textValue();
    }

    // 按可选文本规则处理JSON缺失值和空值。
    private String optionalText(JsonNode source, String field) {
        // 计算并保存待校验值，供当前步骤的后续校验或结果组装使用。
        JsonNode value = source.get(field);
        // 返回本步骤结果：按可选文本规则处理JSON缺失值和空值。
        return value == null || value.isNull() ? null : value.asText();
    }

    // 从JSON数值读取精确金额，禁止把缺失或非数值字段当作零。
    private BigDecimal decimal(JsonNode source, String field) {
        // 计算并保存待校验值，供当前步骤的后续校验或结果组装使用。
        JsonNode value = source.get(field);
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (value == null || !value.isNumber()) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalStateException("Search document has an invalid " + field + ".");
        }
        // 返回本步骤结果：从JSON数值读取精确金额，禁止把缺失或非数值字段当作零。
        return value.decimalValue();
    }
}
