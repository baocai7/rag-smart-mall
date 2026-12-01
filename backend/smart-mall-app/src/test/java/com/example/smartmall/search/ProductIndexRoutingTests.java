// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;

// 引入 *，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.catalog.application.*;
// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入商品物理索引准备和读别名管理。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入集合或可选值工具 Optional，组织候选、查询条件和测试数据。
import java.util.Optional;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验活跃代与构建代双写顺序，避免未决发布期间只更新旧代。
class ProductIndexRoutingTests {
    // 构造 active：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
    final ProductSearchIndexContract active=new ProductSearchIndexContract("route-test",1,2),building=new ProductSearchIndexContract("route-test",2,2);
    // 构造 dual：活跃代、向量维度、构建代绑定与路由修订号，数据由本用例固定。
    final ProductIndexRoute dual=new ProductIndexRoute(1,2,2,99L,1);
    // 把 provisioner 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
    final ProductSearchIndexProvisioner provisioner=mock(ProductSearchIndexProvisioner.class);
    // 把 assembler 设为 Mockito 替身，独立控制商品公开字段与向量文档组装器的返回、故障和调用次数。
    final ProductIndexAssembler assembler=mock(ProductIndexAssembler.class);
    // 把 store 设为 Mockito 替身，独立控制商品索引写入端口的返回、故障和调用次数。
    final ProductIndexStore store=mock(ProductIndexStore.class);
    // 把 routing 设为 Mockito 替身，独立控制持久化索引代际路由的返回、故障和调用次数。
    final ProductIndexRoutingService routing=mock(ProductIndexRoutingService.class);
    // 把 service 设为 Mockito 替身，独立控制已发布索引向量核验复用端口的返回、故障和调用次数。
    final ProductIndexingService service=new ProductIndexingService(provisioner,assembler,store,routing,mock(com.example.smartmall.search.domain.ProductIndexReuseReader.class));
    // 把 view 设为 Mockito 替身，独立控制当前 SQL 商品公开字段、SKU 与属性投影的返回、故障和调用次数。
    final CatalogProductIndexView view=mock(CatalogProductIndexView.class);
    // 把 document 设为 Mockito 替身，独立控制公开商品索引字段、SKU 汇总、业务版本与向量的返回、故障和调用次数。
    final ProductIndexDocument document=mock(ProductIndexDocument.class);
    // 生成数据库商品或清理路由快照，包含实际版本及可选公开投影。
    CatalogProductProjectionSnapshot snapshot(){
        // 预设读取对外标识返回 100L，使本例进入指定业务状态。
        when(view.id()).thenReturn(100L);
        // 预设读取业务版本返回 4L，使本例进入指定业务状态。
        when(view.version()).thenReturn(4L);
        // 返回构造SQL 投影版本及可选公开商品视图得到的测试数据或业务结果。
        return new CatalogProductProjectionSnapshot(100,4,Optional.of(view));}
    // 准备活跃代与构建代双写路由，所有写入共用一次商品向量组装。
    void setupDual(){
        // 预设读取部署索引契约返回 active，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(active);
        // 预设读取当前持久化代际路由返回 dual，使本例进入指定业务状态。
        when(routing.resolve(active)).thenReturn(dual);
        // 预设准备指定物理代返回 active，使本例进入指定业务状态。
        when(provisioner.provisionVersion(1)).thenReturn(active);
        // 预设准备指定物理代返回 building，使本例进入指定业务状态。
        when(provisioner.provisionVersion(2)).thenReturn(building);
        // 预设从当前公开字段与模型向量组装索引返回 document，使本例进入指定业务状态。
        when(assembler.assemble(view,2)).thenReturn(document);}

    // 首次无路由记录才用静态代际，已有路由优先且维度不兼容应拒绝。
    @Test void absentStateKeepsConfiguredGenerationAndPersistedStateOverridesOldConfig(){
        // 把 repo 设为 Mockito 替身，独立控制索引路由持久化端口的返回、故障和调用次数。
        var repo=mock(ProductIndexRoutingRepository.class);
        // 用本例的受控依赖组装 routes，测试持久化索引代际路由的实际实现。
        var routes=new ProductIndexRoutingService(repo);
        // 预设读取当前命名空间内的任务返回 Optional.empty()，使本例进入指定业务状态。
        when(repo.find("route-test")).thenReturn(Optional.empty());
        // 断言数据库活跃代际（routes.resolve(active).activeGeneration()）：等于 1。
        assertThat(routes.resolve(active).activeGeneration()).isEqualTo(1);
        // 预设读取当前命名空间内的任务返回 Optional.of(new ProductIndexRoute(5,2,null,null,6))，使本例进入指定业务状态。
        when(repo.find("route-test")).thenReturn(Optional.of(new ProductIndexRoute(5,2,null,null,6)));
        // 断言数据库活跃代际（routes.resolve(active).activeGeneration()）：等于 5。
        assertThat(routes.resolve(active).activeGeneration()).isEqualTo(5);
        // 预设读取当前命名空间内的任务返回 Optional.of(new ProductIndexRoute(5,3,null,null,6))，使本例进入指定业务状态。
        when(repo.find("route-test")).thenReturn(Optional.of(new ProductIndexRoute(5,3,null,null,6)));
        // 断言读取当前持久化代际路由会抛出异常 IllegalStateException。
        assertThatThrownBy(()->routes.resolve(active)).isInstanceOf(IllegalStateException.class);
    }
    // 双写先构建代后活跃代，只生成一次向量，并返回活跃代写入结果。
    @Test void buildingWritePrecedesActiveWithOneEmbeddingAndActiveOutcomeReturned(){
        // 执行读取当前 SQL 商品投影及业务版本并保存input，后续核对真实返回字段与当前场景预期。
        var input=snapshot();
        // 复用测试准备步骤：准备活跃代与构建代双写路由，所有写入共用一次商品向量组装。
        setupDual();
        // 预设以业务版本保护上架索引文档返回 ProductIndexStore.WriteOutcome.APPLIED，使本例进入指定业务状态。
        when(store.upsert(building,document)).thenReturn(ProductIndexStore.WriteOutcome.APPLIED);
        // 预设以业务版本保护上架索引文档返回 ProductIndexStore.WriteOutcome.REPLAYED，使本例进入指定业务状态。
        when(store.upsert(active,document)).thenReturn(ProductIndexStore.WriteOutcome.REPLAYED);
        // 断言检索结果分类（service.write(input).outcome()）：等于 ProductIndexStore.WriteOutcome.REPLAYED。
        assertThat(service.write(input).outcome()).isEqualTo(ProductIndexStore.WriteOutcome.REPLAYED);
        // 建立跨依赖调用顺序校验器，确保授权、远程变更和确认的先后关系。
        var order=inOrder(store);
        // 按顺序确认以业务版本保护上架索引文档。
        order.verify(store).upsert(building,document);
        // 按顺序确认以业务版本保护上架索引文档。
        order.verify(store).upsert(active,document);
        // 确认发生从当前公开字段与模型向量组装索引，调用次数为 1。
        verify(assembler,times(1)).assemble(view,2);
        // 确认没有发生仅原子放弃尚未发布的构建代。
        verify(routing,never()).abandonUnpublishedBuilding(any(),any());
    }
    // 未发布构建代写失败可原子放弃，随后仍完成活跃代更新。
    @Test void failedUnpublishedBuildingCanBeAbandonedWithoutLosingActiveUpdate(){
        // 执行读取当前 SQL 商品投影及业务版本并保存input，后续核对真实返回字段与当前场景预期。
        var input=snapshot();
        // 复用测试准备步骤：准备活跃代与构建代双写路由，所有写入共用一次商品向量组装。
        setupDual();
        // 预设以业务版本保护上架索引文档抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(store.upsert(building,document)).thenThrow(new IllegalStateException("synthetic"));
        // 预设仅原子放弃尚未发布的构建代返回 true，使本例进入指定业务状态。
        when(routing.abandonUnpublishedBuilding(active,dual)).thenReturn(true);
        // 预设以业务版本保护上架索引文档返回 ProductIndexStore.WriteOutcome.APPLIED，使本例进入指定业务状态。
        when(store.upsert(active,document)).thenReturn(ProductIndexStore.WriteOutcome.APPLIED);
        // 断言检索结果分类（service.write(input).outcome()）：等于 ProductIndexStore.WriteOutcome.APPLIED。
        assertThat(service.write(input).outcome()).isEqualTo(ProductIndexStore.WriteOutcome.APPLIED);
        // 把 order 设为 Mockito 替身，独立控制已发布索引向量核验复用端口的返回、故障和调用次数。
        var order=inOrder(store,routing,mock(com.example.smartmall.search.domain.ProductIndexReuseReader.class));
        // 按顺序确认以业务版本保护上架索引文档。
        order.verify(store).upsert(building,document);
        // 按顺序确认仅原子放弃尚未发布的构建代。
        order.verify(routing).abandonUnpublishedBuilding(active,dual);
        // 按顺序确认以业务版本保护上架索引文档。
        order.verify(store).upsert(active,document);
        // 确认发生从当前公开字段与模型向量组装索引，调用次数为 1。
        verify(assembler,times(1)).assemble(view,2);
    }
    // 构建代已进入不可放弃发布窗口时，写失败不得只推进旧活跃代。
    @Test void publishingBuildingFailureMustNotAdvanceOldActiveAlone(){
        // 执行读取当前 SQL 商品投影及业务版本并保存input，后续核对真实返回字段与当前场景预期。
        var input=snapshot();
        // 复用测试准备步骤：准备活跃代与构建代双写路由，所有写入共用一次商品向量组装。
        setupDual();
        // 预设以业务版本保护上架索引文档抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(store.upsert(building,document)).thenThrow(new IllegalStateException("synthetic"));
        // 预设仅原子放弃尚未发布的构建代返回 false，使本例进入指定业务状态。
        when(routing.abandonUnpublishedBuilding(active,dual)).thenReturn(false);
        // 断言写入并回读核验商品或知识索引会抛出异常 ProductIndexExecutionException。
        assertThatThrownBy(()->service.write(input)).isInstanceOf(ProductIndexExecutionException.class).satisfies(e->assertThat(((ProductIndexExecutionException)e).failure()).isEqualTo(ProductIndexFailure.INDEX_UNAVAILABLE));
        // 确认没有发生以业务版本保护上架索引文档。
        verify(store,never()).upsert(active,document);
    }
    // 构建代准备失败但可放弃时，只为活跃代生成一次向量并写入。
    @Test void failedBuildingProvisionCanBeAbandonedBeforeOneActiveEmbedding(){
        // 执行读取当前 SQL 商品投影及业务版本并保存input，后续核对真实返回字段与当前场景预期。
        var input=snapshot();
        // 复用测试准备步骤：准备活跃代与构建代双写路由，所有写入共用一次商品向量组装。
        setupDual();
        // 预设准备指定物理代抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(provisioner.provisionVersion(2)).thenThrow(new IllegalStateException("synthetic"));
        // 预设仅原子放弃尚未发布的构建代返回 true，使本例进入指定业务状态。
        when(routing.abandonUnpublishedBuilding(active,dual)).thenReturn(true);
        // 预设以业务版本保护上架索引文档返回 ProductIndexStore.WriteOutcome.APPLIED，使本例进入指定业务状态。
        when(store.upsert(active,document)).thenReturn(ProductIndexStore.WriteOutcome.APPLIED);
        // 触发写入并回读核验商品或知识索引，随后用真实返回值或依赖交互核对本用例规则。
        service.write(input);
        // 确认发生以业务版本保护上架索引文档。
        verify(store).upsert(active,document);
        // 确认没有发生以业务版本保护上架索引文档。
        verify(store,never()).upsert(eq(building),any());
        // 确认发生从当前公开字段与模型向量组装索引，调用次数为 1。
        verify(assembler,times(1)).assemble(view,2);
    }
    // 下架墓碑也必须先写构建代再写活跃代，但无需调用模型。
    @Test void tombstoneAlsoWritesBuildingFirstWithoutEmbedding(){
        // 复用测试准备步骤：准备活跃代与构建代双写路由，所有写入共用一次商品向量组装。
        setupDual();
        // 预设写下架墓碑或删除测试分块返回 ProductIndexStore.WriteOutcome.APPLIED，使本例进入指定业务状态。
        when(store.delete(building,"100",4)).thenReturn(ProductIndexStore.WriteOutcome.APPLIED);
        // 预设写下架墓碑或删除测试分块返回 ProductIndexStore.WriteOutcome.APPLIED，使本例进入指定业务状态。
        when(store.delete(active,"100",4)).thenReturn(ProductIndexStore.WriteOutcome.APPLIED);
        // 触发写入并回读核验商品或知识索引，随后用真实返回值或依赖交互核对本用例规则。
        service.write(new CatalogProductProjectionSnapshot(100,4,Optional.empty()));
        // 建立跨依赖调用顺序校验器，确保授权、远程变更和确认的先后关系。
        var order=inOrder(store);
        // 按顺序确认写下架墓碑或删除测试分块。
        order.verify(store).delete(building,"100",4);
        // 按顺序确认写下架墓碑或删除测试分块。
        order.verify(store).delete(active,"100",4);
        // 确认 assembler 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(assembler);
    }
    // 显式回填只写指定代际，不触碰活跃代或一般双写路由。
    @Test void explicitBackfillWritesOnlyItsTargetAndNeverAcknowledgesOtherGeneration(){
        // 执行读取当前 SQL 商品投影及业务版本并保存input，后续核对真实返回字段与当前场景预期。
        var input=snapshot();
        // 预设准备指定物理代返回 building，使本例进入指定业务状态。
        when(provisioner.provisionVersion(2)).thenReturn(building);
        // 预设从当前公开字段与模型向量组装索引返回 document，使本例进入指定业务状态。
        when(assembler.assemble(view,2)).thenReturn(document);
        // 预设以业务版本保护上架索引文档返回 ProductIndexStore.WriteOutcome.APPLIED，使本例进入指定业务状态。
        when(store.upsert(building,document)).thenReturn(ProductIndexStore.WriteOutcome.APPLIED);
        // 触发只向指定重建代际写入商品，随后用真实返回值或依赖交互核对本用例规则。
        service.writeInto(input,2);
        // 确认发生以业务版本保护上架索引文档。
        verify(store).upsert(building,document);
        // 确认没有发生以业务版本保护上架索引文档。
        verify(store,never()).upsert(eq(active),any());
        // 确认 routing 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(routing);
    }
    // 活跃代准备失败时不调用模型、不写索引，也不能放弃构建代掩盖故障。
    @Test void activeProvisionFailureSpendsNoModelCallsAndDoesNotAbandonBuilding(){
        // 执行读取当前 SQL 商品投影及业务版本并保存input，后续核对真实返回字段与当前场景预期。
        var input=snapshot();
        // 复用测试准备步骤：准备活跃代与构建代双写路由，所有写入共用一次商品向量组装。
        setupDual();
        // 预设准备指定物理代抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(provisioner.provisionVersion(1)).thenThrow(new IllegalStateException("synthetic"));
        // 断言写入并回读核验商品或知识索引会抛出异常 ProductIndexExecutionException。
        assertThatThrownBy(()->service.write(input)).isInstanceOf(ProductIndexExecutionException.class);
        // 确认 assembler,store 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(assembler,store);
        // 确认没有发生仅原子放弃尚未发布的构建代。
        verify(routing,never()).abandonUnpublishedBuilding(any(),any());
    }
    // 构建代必须高于活跃代且绑定任务，非法路由不能丢失任务关联。
    @Test void malformedRouteCannotDropItsBuildingJobBinding(){
        // 断言构造活跃代、向量维度、构建代绑定与路由修订号会抛出异常 IllegalArgumentException。
        assertThatThrownBy(()->new ProductIndexRoute(2,2,1,99L,0)).isInstanceOf(IllegalArgumentException.class);
        // 断言构造活跃代、向量维度、构建代绑定与路由修订号会抛出异常 IllegalArgumentException。
        assertThatThrownBy(()->new ProductIndexRoute(1,2,2,null,0)).isInstanceOf(IllegalArgumentException.class);
    }
}
