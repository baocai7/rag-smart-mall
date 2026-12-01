// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThat，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 的 assertThatThrownBy，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 any，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 verify，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 verifyNoInteractions，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入当前 MySQL 仍公开可见的商品卡片。
import com.example.smartmall.catalog.application.PublicProductCard;
// 引入MySQL 公开卡片和硬约束复核服务。
import com.example.smartmall.catalog.application.PublicProductCardQueryService;
// 引入BM25 与 KNN 双路商品检索编排。
import com.example.smartmall.search.application.HybridProductSearchService;
// 引入公开入口的原始文字型过滤与分页参数。
import com.example.smartmall.search.application.PublicProductSearchCriteria;
// 引入 PublicProductSearchService，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.application.PublicProductSearchService;
// 引入融合商品、双路候选统计、降级及耗时。
import com.example.smartmall.search.domain.HybridProductSearchResult;
// 引入 Degradation，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.HybridProductSearchResult.Degradation;
// 引入ES 商品命中、价格、库存、状态、版本和分数。
import com.example.smartmall.search.domain.ProductSearchHit;
// 引入商品索引命名空间、物理代际和向量维度契约。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入候选命中页及总量精确性。
import com.example.smartmall.search.domain.ProductSearchPage;
// 引入单路搜索文本或向量、过滤、排序与分页条件。
import com.example.smartmall.search.domain.ProductSearchQuery;
// 引入 ProductSearchUnavailableException，模拟或核对失败分支的异常语义。
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
// 引入公开搜索限流入口。
import com.example.smartmall.search.domain.PublicSearchRateLimiter;
// 引入脱敏搜索遥测记录服务。
import com.example.smartmall.search.application.PublicProductSearchTelemetryRecorder;
// 引入商品物理索引准备和读别名管理。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入公开搜索混合开关与限流阈值/窗口。
import com.example.smartmall.search.infrastructure.PublicProductSearchProperties;
// 引入 ApiException，模拟或核对失败分支的异常语义。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 BigDecimal，支持测试所需的标准库操作。
import java.math.BigDecimal;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入 JUnit 的 ParameterizedTest，用于注册测试或表达预期结果。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 JUnit 的 CsvSource，用于注册测试或表达预期结果。
import org.junit.jupiter.params.provider.CsvSource;
// 引入 Mockito 的 ArgumentCaptor，用于模拟依赖或核对交互。
import org.mockito.ArgumentCaptor;

// 校验公开搜索的参数校验、限流、检索模式、卡片补全和陈旧索引标记。
class PublicProductSearchServiceTests {
    // 把 retrieval 设为 Mockito 替身，独立控制BM25 与 KNN 双路商品检索编排的返回、故障和调用次数。
    private final HybridProductSearchService retrieval = mock(HybridProductSearchService.class);
    // 把 contracts 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
    private final ProductSearchIndexProvisioner contracts = mock(ProductSearchIndexProvisioner.class);
    // 把 cards 设为 Mockito 替身，独立控制MySQL 公开卡片和硬约束复核服务的返回、故障和调用次数。
    private final PublicProductCardQueryService cards = mock(PublicProductCardQueryService.class);
    // 把 rateLimiter 设为 Mockito 替身，独立控制公开搜索限流入口的返回、故障和调用次数。
    private final PublicSearchRateLimiter rateLimiter = mock(PublicSearchRateLimiter.class);
    // 把 telemetry 设为 Mockito 替身，独立控制脱敏搜索遥测记录服务的返回、故障和调用次数。
    private final PublicProductSearchTelemetryRecorder telemetry = mock(PublicProductSearchTelemetryRecorder.class);
    // 用本例的受控依赖组装 service，测试PublicProductSearchService的实际实现。
    private final PublicProductSearchService service = new PublicProductSearchService(retrieval, contracts, cards,
            new PublicProductSearchProperties(false), rateLimiter, telemetry);
    // 构造 contract：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
    private final ProductSearchIndexContract contract = new ProductSearchIndexContract("test", 1, 2);

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 先校验请求，再把真实远程地址交给限流器。
    void validatesBeforeRateLimitAndPassesRemoteAddressToLimiter() {
        // 把 limiter 设为 Mockito 替身，独立控制公开搜索限流入口的返回、故障和调用次数。
        var limiter = mock(PublicSearchRateLimiter.class);
        // 用本例的受控依赖组装 guarded，测试PublicProductSearchService的实际实现。
        var guarded = new PublicProductSearchService(retrieval, contracts, cards,
                new PublicProductSearchProperties(false), limiter, telemetry);
        // 预设读取部署索引契约返回 contract，使本例进入指定业务状态。
        when(contracts.configuredContract()).thenReturn(contract);
        // 预设执行纯关键词检索返回 new ProductSearchPage( List.of(hit("1")), 1, true, 1, 20)，使本例进入指定业务状态。
        when(retrieval.searchKeywords(any(), any())).thenReturn(new ProductSearchPage(
                List.of(hit("1")), 1, true, 1, 20));
        // 预设按 ES 已选 ID 回查公开商品卡片返回 List.of(card("1"))，使本例进入指定业务状态。
        when(cards.findByIds(List.of(1L))).thenReturn(List.of(card("1")));
        // 触发执行检索，随后用真实返回值或依赖交互核对本用例规则。
        guarded.search(criteria("耳机", null, null, null, null), "203.0.113.4");
        // 确认发生以远程地址指纹执行 Redis 搜索限流。
        verify(limiter).checkAllowed("203.0.113.4");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 非法搜索输入不消耗限流窗口。
    void invalidRequestDoesNotConsumeSearchRateLimit() {
        // 把 limiter 设为 Mockito 替身，独立控制公开搜索限流入口的返回、故障和调用次数。
        var limiter = mock(PublicSearchRateLimiter.class);
        // 用本例的受控依赖组装 guarded，测试PublicProductSearchService的实际实现。
        var guarded = new PublicProductSearchService(retrieval, contracts, cards,
                new PublicProductSearchProperties(false), limiter, telemetry);
        // 断言执行检索会抛出异常 ApiException。
        assertThatThrownBy(() -> guarded.search(criteria(" ", null, null, null, null), "203.0.113.4"))
                .isInstanceOf(ApiException.class);
        // 确认 limiter 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(limiter);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 默认有限 BM25 搜索仅补全 ES 已选商品，恢复索引顺序且不触发索引准备或发布。
    void defaultUsesBoundedKeywordModeAndEnrichesOnlyEsSelectedIdsWithoutChangingOrder() {
        // 预设读取部署索引契约返回 contract，使本例进入指定业务状态。
        when(contracts.configuredContract()).thenReturn(contract);
        // 预设执行纯关键词检索返回 new ProductSearchPage( List.of(hit("2"), hit("1")), 2, true, 1, 20)，使本例进入指定业务状态。
        when(retrieval.searchKeywords(any(), any())).thenReturn(new ProductSearchPage(
                List.of(hit("2"), hit("1")), 2, true, 1, 20));
        // 预设按 ES 已选 ID 回查公开商品卡片返回 List.of(card("1"), card("2"))，使本例进入指定业务状态。
        when(cards.findByIds(List.of(2L, 1L))).thenReturn(List.of(card("1"), card("2")));
        // 执行执行检索并保存result，后续核对真实返回字段与当前场景预期。
        var result = service.search(criteria("耳机", "1", "20", "price_asc", null), "127.0.0.1");
        // 断言实际检索模式（result.mode()）：等于 "BM25"。
        assertThat(result.mode()).isEqualTo("BM25");
        // 断言降级标记（result.degraded()）：为假。
        assertThat(result.degraded()).isFalse();
        // 断言结果条目（result.items()）所提取的 item -> item.card().id()：按顺序恰好包含 "2", "1"。
        assertThat(result.items()).extracting(item -> item.card().id()).containsExactly("2", "1");
        // 断言结果条目的展示价格提示（result.items().getFirst().priceHint()）：数值等于 "99.00"。
        assertThat(result.items().getFirst().priceHint()).isEqualByComparingTo("99.00");
        // 创建参数捕获器 query，稍后核对真正传给依赖的值，而非中间变量。
        var query = ArgumentCaptor.forClass(ProductSearchQuery.class);
        // 确认发生执行纯关键词检索。
        verify(retrieval).searchKeywords(any(), query.capture());
        // 断言品牌名称（query.getValue().brandName()）：等于 "品牌"。
        assertThat(query.getValue().brandName()).isEqualTo("品牌");
        // 断言排序方式（query.getValue().sort().name()）：等于 "PRICE_ASC"。
        assertThat(query.getValue().sort().name()).isEqualTo("PRICE_ASC");
        // 确认没有发生准备并验证物理索引。
        verify(contracts, org.mockito.Mockito.never()).provision();
        // 确认没有发生切换已验证索引的读别名。
        verify(contracts, org.mockito.Mockito.never()).switchReadAlias(any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 混合功能关闭时显式 hybrid 请求仅走关键词回退并标记降级及非精确总量。
    void explicitHybridWhileDisabledCallsOnlyTheKeywordFallbackAndMarksItDegraded() {
        // 预设读取部署索引契约返回 contract，使本例进入指定业务状态。
        when(contracts.configuredContract()).thenReturn(contract);
        // 预设执行禁用混合后的关键词回退返回 new HybridProductSearchResult(List.of(), 0, 0, 1, 20, HybridProductSearchResult.Mode.BM25_FALLBACK, Degradation.EMBEDDING_UNAVAILABLE, 1, 0, 1)，使本例进入指定业务状态。
        when(retrieval.searchKeywordOnly(any(), any())).thenReturn(new HybridProductSearchResult(List.of(),
                0, 0, 1, 20, HybridProductSearchResult.Mode.BM25_FALLBACK,
                Degradation.EMBEDDING_UNAVAILABLE, 1, 0, 1));
        // 执行执行检索并保存result，后续核对真实返回字段与当前场景预期。
        var result = service.search(criteria("耳机", "1", "20", null, "hybrid"), "127.0.0.1");
        // 断言实际检索模式（result.mode()）：等于 "BM25_FALLBACK"。
        assertThat(result.mode()).isEqualTo("BM25_FALLBACK");
        // 断言降级标记（result.degraded()）：为真。
        assertThat(result.degraded()).isTrue();
        // 断言总数精确标记（result.totalIsExact()）：为假。
        assertThat(result.totalIsExact()).isFalse();
        // 确认没有发生执行检索。
        verify(retrieval, org.mockito.Mockito.never()).search(any(), any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 混合功能启用后使用双路编排，保留真实配额降级原因。
    void enabledHybridSelectsSemanticOrchestrationAndPreservesDegradationReason() {
        // 用本例的受控依赖组装 enabled，测试PublicProductSearchService的实际实现。
        var enabled = new PublicProductSearchService(retrieval, contracts, cards,
                new PublicProductSearchProperties(true), rateLimiter, telemetry);
        // 预设读取部署索引契约返回 contract，使本例进入指定业务状态。
        when(contracts.configuredContract()).thenReturn(contract);
        // 预设执行检索返回 new HybridProductSearchResult(List.of(), 0, 0, 1, 20, HybridProductSearchResult.Mode.BM25_FALLBACK, Degradation.EMBEDDING_QUOTA_EXHAUSTED, 1, 1, 2)，使本例进入指定业务状态。
        when(retrieval.search(any(), any())).thenReturn(new HybridProductSearchResult(List.of(),
                0, 0, 1, 20, HybridProductSearchResult.Mode.BM25_FALLBACK,
                Degradation.EMBEDDING_QUOTA_EXHAUSTED, 1, 1, 2));
        // 执行执行检索并保存result，后续核对真实返回字段与当前场景预期。
        var result = enabled.search(criteria("耳机", null, null, null, null), "127.0.0.1");
        // 断言对外降级原因（result.degradationReason()）：等于 "EMBEDDING_QUOTA_EXHAUSTED"。
        assertThat(result.degradationReason()).isEqualTo("EMBEDDING_QUOTA_EXHAUSTED");
        // 断言实际检索模式（result.mode()）：等于 "BM25_FALLBACK"。
        assertThat(result.mode()).isEqualTo("BM25_FALLBACK");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 目录已不可见的 ES ID 被删除，标记索引陈旧且不从全目录补齐结果或伪造精确总数。
    void staleEsIdsAreRemovedWithoutFabricatingAnExactTotalOrPaddingFromCatalog() {
        // 预设读取部署索引契约返回 contract，使本例进入指定业务状态。
        when(contracts.configuredContract()).thenReturn(contract);
        // 预设执行纯关键词检索返回 new ProductSearchPage( List.of(hit("2"), hit("1")), 2, true, 1, 20)，使本例进入指定业务状态。
        when(retrieval.searchKeywords(any(), any())).thenReturn(new ProductSearchPage(
                List.of(hit("2"), hit("1")), 2, true, 1, 20));
        // 预设按 ES 已选 ID 回查公开商品卡片返回 List.of(card("1"))，使本例进入指定业务状态。
        when(cards.findByIds(List.of(2L, 1L))).thenReturn(List.of(card("1")));
        // 执行执行检索并保存result，后续核对真实返回字段与当前场景预期。
        var result = service.search(criteria("耳机", null, null, null, null), "127.0.0.1");
        // 断言结果条目（result.items()）所提取的 item -> item.card().id()：按顺序恰好包含 "1"。
        assertThat(result.items()).extracting(item -> item.card().id()).containsExactly("1");
        // 断言总命中数（result.total()）：等于 2。
        assertThat(result.total()).isEqualTo(2);
        // 断言总数精确标记（result.totalIsExact()）：为假。
        assertThat(result.totalIsExact()).isFalse();
        // 断言索引陈旧标记（result.indexStale()）：为真。
        assertThat(result.indexStale()).isTrue();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 检索依赖失败后不补商品卡片，返回安全统一搜索异常。
    void dependencyFailureIsSanitizedAndNeverReachesCatalogEnrichment() {
        // 预设读取部署索引契约返回 contract，使本例进入指定业务状态。
        when(contracts.configuredContract()).thenReturn(contract);
        // 预设执行纯关键词检索抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(retrieval.searchKeywords(any(), any())).thenThrow(new IllegalStateException("SECRET upstream"));
        // 断言执行检索会抛出异常 ProductSearchUnavailableException，并保证上游异常 cause 不外泄。
        assertThatThrownBy(() -> service.search(criteria("耳机", null, null, null, null), "127.0.0.1"))
                .isInstanceOf(ProductSearchUnavailableException.class).hasNoCause()
                .hasMessage("Product search is temporarily unavailable.");
        // 确认 cards 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(cards);
    }

    // 对多组边界输入重复验证同一业务约束。
    @ParameterizedTest
    // 列出分页、排序和检索模式的组合边界。
    @CsvSource({"0,20,relevance,bm25", "1,101,relevance,bm25", "101,100,relevance,bm25",
            "6,20,relevance,hybrid", "1,20,_script,bm25", "1,20,relevance,unknown"})
    // 非法分页、排序和模式在依赖调用前校验失败。
    void invalidFiltersAreRejectedBeforeDependencies(String page, String size, String sort, String mode) {
        // 断言执行检索会抛出业务错误 输入校验失败（ErrorCode.VALIDATION_FAILED）。
        assertThatThrownBy(() -> service.search(criteria("耳机", page, size, sort, mode), "127.0.0.1"))
                .isInstanceOf(ApiException.class).satisfies(exception ->
                        assertThat(((ApiException) exception).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 确认 retrieval, contracts, cards 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(retrieval, contracts, cards);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 空查询、非规范金额和公开入口请求下架商品均按校验错误拒绝。
    void emptyQueryInvalidAmountsAndOffSaleAccessAreValidationErrors() {
        // 断言执行检索会抛出异常 ApiException。
        assertThatThrownBy(() -> service.search(criteria(" ", null, null, null, null), "127.0.0.1")).isInstanceOf(ApiException.class);
        // 断言执行检索会抛出异常 ApiException。
        assertThatThrownBy(() -> service.search(new PublicProductSearchCriteria("耳机", null, null,
                "1e3", null, null, null, null, null, null, null), "127.0.0.1")).isInstanceOf(ApiException.class);
        // 断言执行检索会抛出异常 ApiException。
        assertThatThrownBy(() -> service.search(new PublicProductSearchCriteria("耳机", null, null,
                null, null, "false", null, null, null, null, null), "127.0.0.1")).isInstanceOf(ApiException.class);
        // 确认 retrieval, contracts, cards 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(retrieval, contracts, cards);
    }

    // 生成包含文字、过滤和分页的合法查询条件，供用例修改其中一个边界。
    private static PublicProductSearchCriteria criteria(String q, String page, String size, String sort, String mode) {
        // 返回构造公开入口的原始文字型过滤与分页参数得到的测试数据或业务结果。
        return new PublicProductSearchCriteria(q, null, "品牌", null, null, "true", "false", sort, page, size, mode);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 限流超额或 Redis 失败后不访问 ES、索引契约或商品目录。
    void rateRejectionAndRedisFailureNeverReachEsOrCatalog() {
        // 使指定依赖调用抛出测试故障，核对异常不会被当成成功或泄露私有详情。
        org.mockito.Mockito.doThrow(new com.example.smartmall.shared.error.RateLimitException(3))
                .when(rateLimiter).checkAllowed("203.0.113.4");
        // 断言执行检索会抛出异常 RateLimitException。
        assertThatThrownBy(() -> service.search(criteria("耳机", null, null, null, null), "203.0.113.4"))
                .isInstanceOf(com.example.smartmall.shared.error.RateLimitException.class);
        // 使指定依赖调用抛出测试故障，核对异常不会被当成成功或泄露私有详情。
        org.mockito.Mockito.doThrow(new ProductSearchUnavailableException())
                .when(rateLimiter).checkAllowed("203.0.113.5");
        // 断言执行检索会抛出异常 ProductSearchUnavailableException，并保证上游异常 cause 不外泄。
        assertThatThrownBy(() -> service.search(criteria("耳机", null, null, null, null), "203.0.113.5"))
                .isInstanceOf(ProductSearchUnavailableException.class).hasNoCause();
        // 确认 retrieval, contracts, cards 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(retrieval, contracts, cards);
    }

    // 构造带可控标识、分数或检索路的合法命中投影，供排序和一致性校验。
    private static ProductSearchHit hit(String id) {
        // 返回构造ES 商品命中、价格、库存、状态、版本和分数得到的测试数据或业务结果。
        return new ProductSearchHit(id, "耳机", "品牌", "7", new BigDecimal("99"), new BigDecimal("99"),
                true, "ON_SALE", 1, 1);
    }

    // 生成公开商品卡片，模拟 MySQL 复核后仍可展示的商品。
    private static PublicProductCard card(String id) {
        // 返回构造当前 MySQL 仍公开可见的商品卡片得到的测试数据或业务结果。
        return new PublicProductCard(id, "耳机", "品牌", "", "7", "音频", "副标题", null);
    }
}
