// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ElasticsearchClient，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入SortOrder，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.SortOrder;
// 引入Query，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
// 引入GuideCandidateCriteria，用于仅接受显式导购条件。
import com.example.smartmall.search.domain.GuideCandidateCriteria;
// 引入GuideVectorCandidateStore，用于导购向量候选读取端口。
import com.example.smartmall.search.domain.GuideVectorCandidateStore;
// 引入ProductSearchHit，用于商品索引命中投影。
import com.example.smartmall.search.domain.ProductSearchHit;
// 引入ProductSearchIndexContract，用于商品索引的命名、代际和向量维度契约。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入ProductSearchQuery，用于单路商品召回条件，校验金额、标识、分页窗口与向量合法性。
import com.example.smartmall.search.domain.ProductSearchQuery;
// 引入ProductSearchUnavailableException，用于商品搜索不可用的固定异常，公开接口据此返回503而非假装零结果。
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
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

// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 通过商品读别名执行导购kNN预过滤；预算与规格放入同一个nested SKU条件，避免不同SKU分别满足造成误召回。
public class ElasticsearchGuideVectorCandidateStore implements GuideVectorCandidateStore {
    // 保存Elasticsearch客户端，由当前对象后续步骤读取。
    private final ElasticsearchClient client;
    // 注入ElasticsearchGuideVectorCandidateStore所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ElasticsearchGuideVectorCandidateStore(ElasticsearchClient client) { this.client = client; }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 对导购条件做kNN预过滤，预算和规格使用同一nested SKU，截取最多100个候选。
    public List<ProductSearchHit> search(ProductSearchIndexContract contract, GuideCandidateCriteria criteria,
            // 声明或传递vector（查询或文档向量），保持调用参数与当前业务范围一致。
            List<Double> vector) {
        // 在创建或访问正式商品索引前要求向量维度已经锁定。
        contract.requireProvisionable();
        // Reuse finite/non-zero float32 validation, in addition to the locked dimension.
        // 将单路商品召回条件对象作为validated。
        var validated = new ProductSearchQuery("", null, null, null, null, false, 1, 100, vector);
        // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
        if (validated.embedding().size() != contract.embeddingDimensions()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Guide query dimension differs from the index contract.");
        }
        // 创建可追加的必须同时满足的过滤条件，按本步骤处理顺序收集数据。
        List<Query> filters = new ArrayList<>();
        // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
        filters.add(term("status", "ON_SALE"));
        // 已提供类目标识时才执行该可选分支，不把缺省值当作有效条件。
        if (criteria.categoryId() != null) filters.add(term("categoryId", criteria.categoryId()));
        // 核验应用层搜索条件、仅有库存条件之间的约束，条件不满足时按当前分支拒绝或处理。
        if (criteria.onlyInStock()) filters.add(Query.of(q -> q.term(t -> t.field("stockAvailable").value(true))));
        // 创建可追加的sku，按本步骤处理顺序收集数据。
        List<Query> sku = new ArrayList<>();
        // 核验应用层搜索条件、预算下界、预算上界之间的约束，条件不满足时按当前分支拒绝或处理。
        if (criteria.budgetMin() != null || criteria.budgetMax() != null) {
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            sku.add(Query.of(q -> q.range(r -> r.number(n -> n.field("skuSummaries.price")
                    // 仅在提供对应价格边界时加入闭区间金额限制。
                    .gte(criteria.budgetMin() == null ? null : criteria.budgetMin().doubleValue())
                    // 仅在提供对应价格边界时加入闭区间金额限制。
                    .lte(criteria.budgetMax() == null ? null : criteria.budgetMax().doubleValue())))));
        }
        // 传递SKU规格条件，用于当前结果组装或下一步核验。
        criteria.specs().forEach((key, value) -> sku.add(term("skuSummaries.specs." + key, value)));
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if (!sku.isEmpty()) filters.add(Query.of(q -> q.nested(n -> n.path("skuSummaries")
                // 将硬条件应用为过滤，避免不符合状态或业务范围的记录进入候选。
                .query(nq -> nq.bool(b -> b.filter(sku))))));
        // 把商品级上架/类目/库存过滤、同SKU预算规格条件及排除品牌统一作为kNN预过滤。
        Query prefilter = Query.of(q -> q.bool(b -> b.filter(filters)
                // 从当前候选提取排除品牌列表并转换为下一步需要的模型。
                .mustNot(criteria.excludeBrands().stream().map(brand -> term("brandName", brand)).toList())));
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 执行已绑定别名、过滤、超时与返回字段的ES查询，随后检查完整响应与投影。
            var response = client.search(r -> r.index(contract.readAlias()).size(100)
                    // 拒绝部分分片成功、索引缺失和不可用索引，保证返回页是完整成功的检索结果。
                    .allowPartialSearchResults(false).allowNoIndices(false).ignoreUnavailable(false)
                    // 设置ES侧查询超时并要求返回命中总数，应用层仍使用自己的总截止时间。
                    .timeout("3s").trackTotalHits(t -> t.enabled(true))
                    // 只读取当前用途所需字段，搜索响应不返回原始向量或无关内部内容。
                    .source(s -> s.filter(f -> f.includes("productId", "title", "brandName", "categoryId",
                            "priceMin", "priceMax", "stockAvailable", "status", "version")))
                    // 设置相关度或服务端指定排序，并以商品/分块标识固定同分顺序。
                    .sort(s -> s.score(v -> v.order(SortOrder.Desc)))
                    // 设置相关度或服务端指定排序，并以商品/分块标识固定同分顺序。
                    .sort(s -> s.field(v -> v.field("productId").order(SortOrder.Asc)))
                    // 将向量元素转为ES dense_vector使用的float32数值，保持读写比较精度一致。
                    .knn(k -> k.field("embedding").queryVector(vector.stream().map(Double::floatValue).toList())
                            // 配置向量近邻召回窗口与候选扫描量，并在召回前应用硬过滤。
                            .k(100).numCandidates(300).filter(prefilter)), JsonNode.class);
            // 租约失效、超过截止时间或线程中断时停止后续操作，防止过期worker继续提交。
            if (response.timedOut() || response.shards().failed().longValue() > 0 || response.hits().total() == null) {
                // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
                throw new ProductSearchUnavailableException();
            }
            // 创建可追加的检索命中列表，按本步骤处理顺序收集数据。
            List<ProductSearchHit> hits = new ArrayList<>();
            // 遍历当前召回命中，逐项处理并保持当前批次的业务约束。
            for (var hit : response.hits().hits()) {
                // 取得ES文档JSON：从任务来源代际及固定维度构造源索引契约。
                JsonNode s = hit.source();
                // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
                if (s == null || hit.id() == null || !hit.id().equals(s.path("productId").asText())
                        || !s.path("stockAvailable").isBoolean() || !s.path("version").isIntegralNumber()
                        || !s.path("version").canConvertToLong() || !s.path("priceMin").isNumber()
                        || !s.path("priceMax").isNumber()) throw new ProductSearchUnavailableException();
                // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
                hits.add(new ProductSearchHit(hit.id(), s.path("title").asText(), s.path("brandName").asText(),
                        s.path("categoryId").asText(), s.path("priceMin").decimalValue(), s.path("priceMax").decimalValue(),
                        s.path("stockAvailable").booleanValue(), s.path("status").asText(), s.path("version").longValue(),
                        // 传递相关性分数，用于当前结果组装或下一步核验。
                        hit.score() == null ? 0 : hit.score()));
            }
            // 返回检索命中列表的不可变副本，避免调用方修改内部结果。
            return List.copyOf(hits);
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        } catch (IOException | RuntimeException ex) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new ProductSearchUnavailableException();
        }
    }

    // 构造指定字段和值的精确匹配查询。
    private Query term(String field, String value) {
        // 返回本步骤结果：构造指定字段和值的精确匹配查询。
        return Query.of(q -> q.term(t -> t.field(field).value(value)));
    }
}
