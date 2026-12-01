// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入统一业务异常与错误码。
import com.example.smartmall.shared.error.*;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入集合或可选值工具 Stream，组织候选、查询条件和测试数据。
import java.util.stream.Stream;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;
// 引入 JUnit 的 ParameterizedTest，用于注册测试或表达预期结果。
import org.junit.jupiter.params.ParameterizedTest;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.params.provider.*;

// 校验数据库与 Elasticsearch 实际文档、版本、墓碑和索引 UUID 的诊断比较。
class ProductIndexDiagnosticServiceTests {
    // 把 snapshots 设为 Mockito 替身，独立控制ProductIndexDiagnosticSnapshotService的返回、故障和调用次数。
    final ProductIndexDiagnosticSnapshotService snapshots=mock(ProductIndexDiagnosticSnapshotService.class);
    // 把 inventory 设为 Mockito 替身，独立控制ES 索引 UUID、别名与存在性观测端口的返回、故障和调用次数。
    final ProductIndexInventory inventory=mock(ProductIndexInventory.class);
    // 把 documents 设为 Mockito 替身，独立控制ES 实时商品版本元数据读取端口的返回、故障和调用次数。
    final ProductIndexMetadataReader documents=mock(ProductIndexMetadataReader.class);
    // 保存 now：Instant，来自调用 Instant.parse("2026-10-28T05:00:00Z")。
    final Instant now=Instant.parse("2026-10-28T05:00:00Z");
    // 用本例的受控依赖组装 service，测试数据库与 ES 文档一致性诊断服务的实际实现。
    final ProductIndexDiagnosticService service=new ProductIndexDiagnosticService(snapshots,inventory,documents,Clock.fixed(now,ZoneOffset.UTC));
    // 构造 configured：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
    final ProductSearchIndexContract configured=new ProductSearchIndexContract("diagnostic-tests",1,2);
    // 构造 active：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
    final ProductSearchIndexContract active=new ProductSearchIndexContract("diagnostic-tests",3,2);
    // 保存 index：实际请求的物理索引，来自构造Observation。
    final ProductIndexInventory.Observation index=new ProductIndexInventory.Observation(true,"uuid-three",true);

    // 生成数据库商品或清理路由快照，包含实际版本及可选公开投影。
    ProductIndexDiagnosticSnapshotService.Snapshot snapshot(boolean indexable) {
        // 返回构造Snapshot得到的测试数据或业务结果。
        return new ProductIndexDiagnosticSnapshotService.Snapshot(7,configured,new ProductIndexRoute(3,2,null,null,8),
                new ProductIndexDiagnosticRepository.ProductState(12,4,2,indexable?"ON_SALE":"OFF_SALE",false),indexable,
                LocalDateTime.of(2026,10,27,1,2));
    }
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    @BeforeEach void setup() {
        // 预设读取数据库状态快照返回 snapshot(true)，使本例进入指定业务状态。
        when(snapshots.load(12)).thenReturn(snapshot(true));
        // 预设读取实际读别名代际返回 3，使本例进入指定业务状态。
        when(inventory.readGeneration(configured)).thenReturn(3);
        // 预设观测物理索引 UUID、别名或发布位置返回 index，使本例进入指定业务状态。
        when(inventory.inspect(active)).thenReturn(index);
        // 预设实时回读索引商品版本元数据返回 new ProductIndexMetadataReader.Observation(true,4L,5L,"ON_SALE",true)，使本例进入指定业务状态。
        when(documents.read(active,12)).thenReturn(new ProductIndexMetadataReader.Observation(true,4L,5L,"ON_SALE",true));
    }
    // 枚举或装配 SQL 与 ES 状态差异，核对诊断分类使用的真实版本事实。
    static Stream<Arguments> comparisons() {
        // 返回调用 Stream.of( Arguments.of(true,false,null,null,null,false,"MISSING_DOCUMENT"), Arguments.of…得到的测试数据或业务结果。
        return Stream.of(
        Arguments.of(true,false,null,null,null,false,"MISSING_DOCUMENT"),
        Arguments.of(false,false,null,null,null,false,"ABSENT_NOT_INDEXABLE"),
        Arguments.of(true,true,null,null,null,false,"INVALID_DOCUMENT"),
        Arguments.of(true,true,4L,9L,"ON_SALE",true,"VERSION_CONFLICT"),
        Arguments.of(true,true,3L,4L,"ON_SALE",true,"ES_BEHIND"),
        Arguments.of(true,true,5L,6L,"ON_SALE",true,"ES_AHEAD"),
        Arguments.of(true,true,4L,5L,"OFF_SALE",true,"STATE_MISMATCH"),
        Arguments.of(false,true,4L,5L,"OFF_SALE",true,"VERSION_MATCH"));}
    // 对多组边界输入重复验证同一业务约束。
    @ParameterizedTest @MethodSource("comparisons")
    // 比较数据库与 ES 实际文档，包含已下架墓碑与版本差异的诊断结果。
    void comparesRealDocumentIncludingTombstones(boolean indexable,boolean present,Long source,Long external,
            String status,boolean valid,String expected) {
        // 预设读取数据库状态快照返回 snapshot(indexable)，使本例进入指定业务状态。
        when(snapshots.load(12)).thenReturn(snapshot(indexable));
        // 预设实时回读索引商品版本元数据返回 new ProductIndexMetadataReader.Observation(present,source,external,status,valid)，使本例进入指定业务状态。
        when(documents.read(active,12)).thenReturn(new ProductIndexMetadataReader.Observation(present,source,external,status,valid));
        // 断言service.read(12).comparison()：等于 expected。
        assertThat(service.read(12).comparison()).isEqualTo(expected);
    }
    // 实际 ES 文档版本与 SQL 已确认版本分别报告，读取目标取持久化活跃代际。
    @Test void liveVersionIsIndependentOfSqlConfirmationAndUsesPersistedReadGeneration() {
        // 执行实时回读索引商品版本元数据并保存result，后续核对真实返回字段与当前场景预期。
        var result=service.read(12);
        // 断言result.businessVersion()：等于 "4"。
        assertThat(result.businessVersion()).isEqualTo("4");
        // 断言result.confirmedProjectionVersion()：等于 "2"。
        assertThat(result.confirmedProjectionVersion()).isEqualTo("2");
        // 断言result.esSourceVersion()：等于 "4"。
        assertThat(result.esSourceVersion()).isEqualTo("4");
        // 断言result.esExternalVersion()：等于 "5"。
        assertThat(result.esExternalVersion()).isEqualTo("5");
        // 断言result.comparison()：等于 "VERSION_MATCH"。
        assertThat(result.comparison()).isEqualTo("VERSION_MATCH");
        // 断言数据库活跃代际（result.activeGeneration()）：等于 3。
        assertThat(result.activeGeneration()).isEqualTo(3);
        // 断言result.observedAt()：等于 now。
        assertThat(result.observedAt()).isEqualTo(now);
        // 断言result.lastIncrementalSuccessAt()：等于 snapshot(true).lastIncrementalSuccessAt()。
        assertThat(result.lastIncrementalSuccessAt()).isEqualTo(snapshot(true).lastIncrementalSuccessAt());
        // 确认发生复核快照或确认写入结果。
        verify(snapshots).confirm(snapshot(true));
        // 确认发生实时回读索引商品版本元数据。
        verify(documents).read(active,12);
    }
    // 读别名指向冲突时不能误报商品文档缺失。
    @Test void readAliasMismatchCannotBeReportedAsMissing() {
        // 预设读取实际读别名代际返回 1，使本例进入指定业务状态。
        when(inventory.readGeneration(configured)).thenReturn(1);
        // 复用测试准备步骤：断言诊断在代际或索引身份变化后返回 STATE_CONFLICT，不能交付过期比较结果。
        conflict();
        // 确认 documents 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(documents);
    }
    // 诊断过程中同名索引重建导致 UUID 变化时返回状态冲突。
    @Test void uuidRecreationDuringReadConflicts() {
        // 预设观测物理索引 UUID、别名或发布位置返回 index, new ProductIndexInventory.Observation(true,"new-uuid",true)，使本例进入指定业务状态。
        when(inventory.inspect(active)).thenReturn(index,new ProductIndexInventory.Observation(true,"new-uuid",true));
        // 复用测试准备步骤：断言诊断在代际或索引身份变化后返回 STATE_CONFLICT，不能交付过期比较结果。
        conflict();
        // 确认没有发生复核快照或确认写入结果。
        verify(snapshots,never()).confirm(any());
    }
    // 文档读取后发生别名切换时诊断结果失效。
    @Test void aliasSwitchAfterDocumentReadConflicts() {
        // 预设读取实际读别名代际返回 3, 4，使本例进入指定业务状态。
        when(inventory.readGeneration(configured)).thenReturn(3,4);
        // 复用测试准备步骤：断言诊断在代际或索引身份变化后返回 STATE_CONFLICT，不能交付过期比较结果。
        conflict();
    }
    // 最终 SQL 快照复核发现版本变化或撤权时，保留相应冲突或拒绝错误。
    @Test void sqlChangeOrRevocationAtFinalReadIsPreserved() {
        // 使指定依赖调用抛出测试故障，核对异常不会被当成成功或泄露私有详情。
        doThrow(new ApiException(ErrorCode.ACCESS_DENIED,"revoked")).when(snapshots).confirm(any());
        // 断言实时回读索引商品版本元数据会抛出业务错误 当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertThatThrownBy(()->service.read(12)).isInstanceOf(ApiException.class)
                .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    // 依赖异常使用固定错误消息，不泄露上游详情，也不冒充文档缺失。
    @Test void dependencyFaultIsSanitizedAndNotReportedAsAbsent() {
        // 预设实时回读索引商品版本元数据抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(documents.read(active,12)).thenThrow(new IllegalStateException("private upstream detail"));
        // 断言实时回读索引商品版本元数据会抛出异常 ApiException。
        assertThatThrownBy(()->service.read(12)).isInstanceOf(ApiException.class)
                .hasMessage("Product index diagnostic is currently unavailable.");
    }
    // 断言诊断在代际或索引身份变化后返回 STATE_CONFLICT，不能交付过期比较结果。
    private void conflict() {
        // 断言实时回读索引商品版本元数据会抛出业务错误 状态冲突（ErrorCode.STATE_CONFLICT）。
        assertThatThrownBy(()->service.read(12)).isInstanceOf(ApiException.class)
            .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));}
}
