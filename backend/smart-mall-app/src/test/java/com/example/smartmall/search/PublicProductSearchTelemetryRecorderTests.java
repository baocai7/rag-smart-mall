// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThat，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 的 assertThatCode，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatCode;
// 引入 Mockito 的 any，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 doThrow，用于模拟依赖或核对交互。
import static org.mockito.Mockito.doThrow;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 verify，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入查询文本不可逆指纹生成器。
import com.example.smartmall.auth.application.SearchQueryFingerprintService;
// 引入当前 MySQL 仍公开可见的商品卡片。
import com.example.smartmall.catalog.application.PublicProductCard;
// 引入公开商品卡片、总量精确性、降级与陈旧索引标记。
import com.example.smartmall.search.application.PublicProductSearchResult;
// 引入脱敏搜索遥测记录服务。
import com.example.smartmall.search.application.PublicProductSearchTelemetryRecorder;
// 引入单路搜索文本或向量、过滤、排序与分页条件。
import com.example.smartmall.search.domain.ProductSearchQuery;
// 引入 PublicProductSearchTelemetry，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.PublicProductSearchTelemetry;
// 引入 Outcome，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.PublicProductSearchTelemetry.Outcome;
// 引入 ScoreType，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.PublicProductSearchTelemetry.ScoreType;
// 引入 SnapshotItem，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.PublicProductSearchTelemetry.SnapshotItem;
// 引入脱敏搜索遥测追加仓储。
import com.example.smartmall.search.domain.PublicProductSearchTelemetryRepository;
// 引入审计或遥测的安全追踪 ID 生成器。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 BigDecimal，支持测试所需的标准库操作。
import java.math.BigDecimal;
// 引入可变候选集合，用于构造批量和输入防修改用例。
import java.util.ArrayList;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入 Mockito 的 ArgumentCaptor，用于模拟依赖或核对交互。
import org.mockito.ArgumentCaptor;

// 校验搜索遥测只记录查询指纹和有界展示快照，记录失败不影响搜索。
class PublicProductSearchTelemetryRecorderTests {
    // 把 repository 设为 Mockito 替身，独立控制脱敏搜索遥测追加仓储的返回、故障和调用次数。
    private final PublicProductSearchTelemetryRepository repository = mock(PublicProductSearchTelemetryRepository.class);
    // 把 fingerprints 设为 Mockito 替身，独立控制查询文本不可逆指纹生成器的返回、故障和调用次数。
    private final SearchQueryFingerprintService fingerprints = mock(SearchQueryFingerprintService.class);
    // 用本例的受控依赖组装 recorder，测试脱敏搜索遥测记录服务的实际实现。
    private final PublicProductSearchTelemetryRecorder recorder = new PublicProductSearchTelemetryRecorder(
            repository, fingerprints, new TraceIdGenerator());
    // 构造 query：单路搜索文本或向量、过滤、排序与分页条件，数据由本用例固定。
    private final ProductSearchQuery query = new ProductSearchQuery("邮箱 me@example.com 地址某小区",
            null, null, null, null, false, 2, 20, List.of());

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 遥测只存查询指纹和实际展示前二十项，保留全局名次并限制延迟整数上限。
    void storesOnlyFingerprintsAndTop20DisplayedHitsWithOriginalGlobalRanks() {
        // 预设执行 SQL 查询或生成查询指纹返回 "hmac:v1:" + "a".repeat(64)，使本例进入指定业务状态。
        when(fingerprints.query(query.text())).thenReturn("hmac:v1:" + "a".repeat(64));
        // 构造 items：可变候选集合，用于构造批量和输入防修改用例，数据由本用例固定。
        var items = new ArrayList<PublicProductSearchResult.Item>();
        // 构造 candidates：可变候选集合，用于构造批量和输入防修改用例，数据由本用例固定。
        var candidates = new ArrayList<SnapshotItem>();
        // 遍历 int i = 1; i <= 21; i++，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
        for (int i = 1; i <= 21; i++) {
            // 保存 id：对外标识，来自调用 Integer.toString(i)。
            String id = Integer.toString(i);
            // 修改测试状态 candidates.add(new SnapshotItem(id, 20 + i, 1, ScoreType.BM25, "BM25", 1));，准备下一条断言所需的投影或观测条件。
            candidates.add(new SnapshotItem(id, 20 + i, 1, ScoreType.BM25, "BM25", 1));
            // 修改测试状态 items.add(new PublicProductSearchResult.Item(new PublicProductCard(id, "标题", "", "", "7", "分类", "", null), BigDecimal.ONE, true));，准备下一条断言所需的投影或观测条件。
            items.add(new PublicProductSearchResult.Item(new PublicProductCard(id, "标题", "", "", "7", "分类", "", null),
                    BigDecimal.ONE, true));
        }
        // 修改测试状态 candidates.add(new SnapshotItem("999", 42, 1, ScoreType.BM25, "BM25", 1));，准备下一条断言所需的投影或观测条件。
        candidates.add(new SnapshotItem("999", 42, 1, ScoreType.BM25, "BM25", 1));
        // 构造 result：公开商品卡片、总量精确性、降级与陈旧索引标记，数据由本用例固定。
        var result = new PublicProductSearchResult(items, 100, false, 2, 20, true, "BM25", false, null, true);
        // 触发追加脱敏搜索遥测，随后用真实返回值或依赖交互核对本用例规则。
        recorder.record(query, false, "test_product_read", result, candidates, Long.MAX_VALUE);
        // 保存 record：捕获仓储实际追加的遥测记录，核对落库对象而非只检查中间变量。
        var record = captured();
        // 断言查询不可逆指纹（record.queryFingerprint()）：等于 "hmac:v1:" + "a".repeat(64)。
        assertThat(record.queryFingerprint()).isEqualTo("hmac:v1:" + "a".repeat(64));
        // 断言record.toString()：不包含 "me@example.com", "某小区"。
        assertThat(record.toString()).doesNotContain("me@example.com", "某小区");
        // 断言实际展示结果快照（record.snapshot()）：数量为 20。
        assertThat(record.snapshot()).hasSize(20);
        // 断言实际展示结果快照的原始全局名次（record.snapshot().getFirst().rank()）：等于 21。
        assertThat(record.snapshot().getFirst().rank()).isEqualTo(21);
        // 断言实际展示结果快照（record.snapshot()）：没有条目满足 item -> item.productId().equals("999")。
        assertThat(record.snapshot()).noneMatch(item -> item.productId().equals("999"));
        // 断言检索结果分类（record.outcome()）：等于 Outcome.INDEX_STALE。
        assertThat(record.outcome()).isEqualTo(Outcome.INDEX_STALE);
        // 断言记录延迟毫秒（record.latencyMs()）：等于 Integer.MAX_VALUE。
        assertThat(record.latencyMs()).isEqualTo(Integer.MAX_VALUE);
        // 断言安全追踪 ID（record.traceId()）：符合 "[0-9A-HJKMNP-TV-Z]{26}"。
        assertThat(record.traceId()).matches("[0-9A-HJKMNP-TV-Z]{26}");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 合法空结果记录 NO_RESULTS，依赖失败记录 SEARCH_UNAVAILABLE 且无精确总数或快照。
    void legalEmptyResultsAndDependencyFailureHaveDifferentOutcomes() {
        // 预设执行 SQL 查询或生成查询指纹返回 "hmac:v1:" + "a".repeat(64)，使本例进入指定业务状态。
        when(fingerprints.query(query.text())).thenReturn("hmac:v1:" + "a".repeat(64));
        // 构造 empty：公开商品卡片、总量精确性、降级与陈旧索引标记，数据由本用例固定。
        var empty = new PublicProductSearchResult(List.of(), 0, true, 2, 20, false, "BM25", false, null, false);
        // 触发追加脱敏搜索遥测，随后用真实返回值或依赖交互核对本用例规则。
        recorder.record(query, false, "test_product_read", empty, List.of(), 10);
        // 断言检索结果分类（captured().outcome()）：等于 Outcome.NO_RESULTS。
        assertThat(captured().outcome()).isEqualTo(Outcome.NO_RESULTS);
        // 只清空 Mockito 已记录交互，保留桩配置以分别核对下一次遥测。
        org.mockito.Mockito.clearInvocations(repository);
        // 触发追加脱敏搜索遥测，随后用真实返回值或依赖交互核对本用例规则。
        recorder.record(query, false, "test_product_read", null, List.of(), 10);
        // 保存 failed：捕获仓储实际追加的遥测记录，核对落库对象而非只检查中间变量。
        var failed = captured();
        // 断言检索结果分类（failed.outcome()）：等于 Outcome.SEARCH_UNAVAILABLE。
        assertThat(failed.outcome()).isEqualTo(Outcome.SEARCH_UNAVAILABLE);
        // 断言总数精确标记（failed.totalIsExact()）：为假。
        assertThat(failed.totalIsExact()).isFalse();
        // 断言实际展示结果快照（failed.snapshot()）：为空集合。
        assertThat(failed.snapshot()).isEmpty();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 遥测持久化失败被隔离，不能破坏搜索主流程。
    void persistenceFailureDoesNotEscapeTheSearchRecorder() {
        // 预设执行 SQL 查询或生成查询指纹返回 "hmac:v1:" + "a".repeat(64)，使本例进入指定业务状态。
        when(fingerprints.query(query.text())).thenReturn("hmac:v1:" + "a".repeat(64));
        // 使指定依赖调用抛出测试故障，核对异常不会被当成成功或泄露私有详情。
        doThrow(new IllegalStateException("database write failure")).when(repository).append(any());
        // 断言追加脱敏搜索遥测不向调用方抛出异常，继续核对旁路失败时的可用性。
        assertThatCode(() -> recorder.record(query, false, null, null, List.of(), 10)).doesNotThrowAnyException();
    }

    // 捕获仓储实际追加的遥测记录，核对落库对象而非只检查中间变量。
    private PublicProductSearchTelemetry captured() {
        // 创建参数捕获器 captor，稍后核对真正传给依赖的值，而非中间变量。
        var captor = ArgumentCaptor.forClass(PublicProductSearchTelemetry.class);
        // 确认发生持久化脱敏遥测。
        verify(repository).append(captor.capture());
        // 返回调用 captor.getValue()得到的测试数据或业务结果。
        return captor.getValue();
    }
}
