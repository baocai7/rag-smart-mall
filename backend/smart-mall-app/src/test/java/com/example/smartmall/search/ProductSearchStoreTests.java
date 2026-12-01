// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThatThrownBy，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 any，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 eq，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.eq;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 verifyNoInteractions，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入ES Java 客户端。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 ES 客户端的 SearchRequest，用于构造请求或实际响应。
import co.elastic.clients.elasticsearch.core.SearchRequest;
// 引入 ES 客户端的 SearchResponse，用于构造请求或实际响应。
import co.elastic.clients.elasticsearch.core.SearchResponse;
// 引入 ES 客户端的 TotalHitsRelation，用于构造请求或实际响应。
import co.elastic.clients.elasticsearch.core.search.TotalHitsRelation;
// 引入商品索引命名空间、物理代际和向量维度契约。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入单路搜索文本或向量、过滤、排序与分页条件。
import com.example.smartmall.search.domain.ProductSearchQuery;
// 引入 ProductSearchUnavailableException，模拟或核对失败分支的异常语义。
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
// 引入 ElasticsearchProductSearchStore，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.infrastructure.ElasticsearchProductSearchStore;
// 引入 Jackson 的 JsonNode，构造或读取测试 JSON 投影。
import com.fasterxml.jackson.databind.JsonNode;
// 引入测试 JSON 编解码器。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 IOException，模拟或核对失败分支的异常语义。
import java.io.IOException;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验底层商品搜索对传输、分片、超时和损坏投影的统一失败处理。
class ProductSearchStoreTests {
    // 把 client 设为 Mockito 替身，独立控制ES Java 客户端的返回、故障和调用次数。
    private final ElasticsearchClient client = mock(ElasticsearchClient.class);
    // 保存 store：ElasticsearchProductSearchStore，来自构造ElasticsearchProductSearchStore。
    private final ElasticsearchProductSearchStore store = new ElasticsearchProductSearchStore(client);
    // 构造 contract：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
    private final ProductSearchIndexContract contract = new ProductSearchIndexContract("product-search-test", 1, 2);
    // 构造 keywords：单路搜索文本或向量、过滤、排序与分页条件，数据由本用例固定。
    private final ProductSearchQuery keywords = new ProductSearchQuery("耳机", null, null, null, null,
            false, 1, 20, List.of());

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 输入向量维度不符时不接触 ES 客户端。
    void dimensionMismatchFailsBeforeContactingElasticsearch() {
        // 构造 query：单路搜索文本或向量、过滤、排序与分页条件，数据由本用例固定。
        var query = new ProductSearchQuery("", null, null, null, null, false, 1, 20, List.of(0.1));
        // 断言执行检索会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> store.search(contract, query)).isInstanceOf(IllegalArgumentException.class);
        // 确认 client 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(client);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 传输异常映射无私有 cause 的统一错误，不能返回成功空页。
    void transportFailureIsSanitizedAndNeverBecomesAnEmptySuccess() throws Exception {
        // 预设执行检索抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(client.search(any(SearchRequest.class), eq(JsonNode.class)))
                .thenThrow(new IOException("private upstream response"));
        // 执行统一断言搜索返回固定不可用异常，不带上游私有 cause并核对约定的安全异常。
        assertUnavailable();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // ES 超时或存在失败分片都不能当作完整成功页。
    void timedOutAndPartiallyFailedSearchesNeverBecomeSuccessfulPages() throws Exception {
        // 预设执行检索返回 response(true, 0)，使本例进入指定业务状态。
        when(client.search(any(SearchRequest.class), eq(JsonNode.class))).thenReturn(response(true, 0));
        // 执行统一断言搜索返回固定不可用异常，不带上游私有 cause并核对约定的安全异常。
        assertUnavailable();
        // 预设执行检索返回 response(false, 1)，使本例进入指定业务状态。
        when(client.search(any(SearchRequest.class), eq(JsonNode.class))).thenReturn(response(false, 1));
        // 执行统一断言搜索返回固定不可用异常，不带上游私有 cause并核对约定的安全异常。
        assertUnavailable();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 命中缺失 source 时整体失败，不能静默缩减结果。
    void missingHitSourceIsRejectedInsteadOfSilentlyShrinkingResults() throws Exception {
        // 保存 missingSource：写入测试篡改文档。
        var missingSource = SearchResponse.<JsonNode>of(response -> response.took(1).timedOut(false)
                .shards(shards -> shards.total(1).successful(1).failed(0))
                .hits(hits -> hits.total(total -> total.value(1).relation(TotalHitsRelation.Eq))
                        .hits(hit -> hit.index("test").id("1").score(1.0))));
        // 预设执行检索返回 missingSource，使本例进入指定业务状态。
        when(client.search(any(SearchRequest.class), eq(JsonNode.class))).thenReturn(missingSource);
        // 执行统一断言搜索返回固定不可用异常，不带上游私有 cause并核对约定的安全异常。
        assertUnavailable();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 已下架等损坏索引投影属于依赖错误，不能泄露为客户端参数校验失败。
    void malformedProjectionCannotLeakAsAClientValidationFailure() throws Exception {
        // 构造 invalidSource：测试 JSON 编解码器，数据由本用例固定。
        JsonNode invalidSource = new ObjectMapper().readTree("""
                {"productId":"1","title":"耳机","categoryId":"7","priceMin":99,"priceMax":99,
                 "stockAvailable":true,"status":"OFF_SALE","version":1}
                """);
        // 保存 corrupted：写入测试篡改文档。
        var corrupted = SearchResponse.<JsonNode>of(response -> response.took(1).timedOut(false)
                .shards(shards -> shards.total(1).successful(1).failed(0))
                .hits(hits -> hits.total(total -> total.value(1).relation(TotalHitsRelation.Eq))
                        .hits(hit -> hit.index("test").id("1").score(1.0).source(invalidSource))));
        // 预设执行检索返回 corrupted，使本例进入指定业务状态。
        when(client.search(any(SearchRequest.class), eq(JsonNode.class))).thenReturn(corrupted);
        // 执行统一断言搜索返回固定不可用异常，不带上游私有 cause并核对约定的安全异常。
        assertUnavailable();
    }

    // 组装可控的 ES 响应或预设 GET 返回，用于复现超时、版本或投影损坏。
    private SearchResponse<JsonNode> response(boolean timedOut, int failedShards) {
        // 返回组装指定命中、版本和分片状态的 ES 响应得到的测试数据或业务结果。
        return SearchResponse.of(response -> response.took(1).timedOut(timedOut)
                .shards(shards -> shards.total(1).successful(1 - failedShards).failed(failedShards))
                .hits(hits -> hits.total(total -> total.value(0).relation(TotalHitsRelation.Eq))
                        .hits(List.of())));
    }

    // 统一断言搜索返回固定不可用异常，不带上游私有 cause。
    private void assertUnavailable() {
        // 断言执行检索会抛出异常 ProductSearchUnavailableException，并保证上游异常 cause 不外泄。
        assertThatThrownBy(() -> store.search(contract, keywords))
                .isInstanceOf(ProductSearchUnavailableException.class)
                .hasMessage("Product search is temporarily unavailable.")
                .hasNoCause();
    }
}
