// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;
// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入本目录共享的清理确认夹具。
import static com.example.smartmall.search.ProductCleanupTestData.*;
// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入统一业务异常与错误码。
import com.example.smartmall.shared.error.*;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入用于模拟请求中途身份切换的原子用户 ID。
import java.util.concurrent.atomic.AtomicLong;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;
// 引入 DataAccessResourceFailureException，模拟或核对失败分支的异常语义。
import org.springframework.dao.DataAccessResourceFailureException;
// 校验原索引已不存在的人工确认，要求一致观测并在返回前重新确认身份权限。
class ProductCleanupReconciliationServiceTests{
 // 把 tasks 设为 Mockito 替身，独立控制清理任务原子授权与租约管理的返回、故障和调用次数。
 final ProductCleanupTaskService tasks=mock(ProductCleanupTaskService.class);
    // 把 inventory 设为 Mockito 替身，独立控制ES 索引 UUID、别名与存在性观测端口的返回、故障和调用次数。
    final ProductIndexInventory inventory=mock(ProductIndexInventory.class);
    // 用本例的受控依赖组装 service，测试原索引缺失的人工核对服务的实际实现。
    final ProductCleanupReconciliationService service=new ProductCleanupReconciliationService(tasks,inventory,Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
    // 保存 row：清理索引代际、UUID、确认哈希、尝试预算、状态和租约，来自按状态和删除尝试次数构造清理任务，其余身份、确认和租约字段固定。
    final ProductCleanupTask row=task("REVIEW_REQUIRED",1);
 // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
 @BeforeEach void setup(){
        // 预设取得当前已认证并授权的操作者返回 7L，使本例进入指定业务状态。
        when(tasks.authenticatedActor()).thenReturn(7L);
        // 预设调用 tasks.detail(100)返回 row，使本例进入指定业务状态。
        when(tasks.detail(100)).thenReturn(row);
        // 预设凭一致观测证明完成原索引缺失核对返回 task("COMPLETED",1)，使本例进入指定业务状态。
        when(tasks.reconcile(eq(row),any(),anyString())).thenReturn(task("COMPLETED",1));}
 // 生成带精确确认文案的合法命令，绑定请求 UUID、代际及预算或清理 UUID。
 ProductCleanupAbsenceConfirmation command(ProductCleanupReconciliationService.ReconciliationPreview p){
        // 返回构造原索引身份、观测 UUID 和观测指纹的缺失确认得到的测试数据或业务结果。
        return new ProductCleanupAbsenceConfirmation(p.physicalIndex(),p.indexUuid(),p.observedIndexUuid(),p.observationFingerprint(),"CONFIRM_ORIGINAL_ABSENT");}
 // 人工确认要求提交前后两次观测一致，原索引确实缺失才能完成任务。
 @Test void missingOriginalIsConfirmedOnlyAfterTwoMatchingObservations(){
        // 预设观测物理索引 UUID、别名或发布位置返回 new ProductIndexInventory.Observation(false,null,false)，使本例进入指定业务状态。
        when(inventory.inspect(any())).thenReturn(new ProductIndexInventory.Observation(false,null,false));
        // 执行生成不触发执行的确认预览并保存p，后续核对真实返回字段与当前场景预期。
        var p=service.preview(100);
        // 断言允许确认原索引缺失标记（p.canReconcile()）：为真。
        assertThat(p.canReconcile()).isTrue();
        // 断言索引缺失或 UUID 替换的观测分类（p.observation()）：等于 "INDEX_ABSENT"。
        assertThat(p.observation()).isEqualTo("INDEX_ABSENT");
        // 断言任务或商品状态（service.confirm(100,command(p)).status()）：等于 "COMPLETED"。
        assertThat(service.confirm(100,command(p)).status()).isEqualTo("COMPLETED");
        // 确认发生凭一致观测证明完成原索引缺失核对。
        verify(tasks).reconcile(eq(row),eq(new ProductIndexInventory.Observation(false,null,false)),matches("[a-f0-9]{64}"));}
 // 可以确认原 UUID 已被替代，即使替代索引有别名；该确认不授予删除替代索引权限。
 @Test void replacementWithAliasesCanBeObservedWithoutGrantingDeletion(){
        // 预设观测物理索引 UUID、别名或发布位置返回 new ProductIndexInventory.Observation(true,"replacement",true)，使本例进入指定业务状态。
        when(inventory.inspect(any())).thenReturn(new ProductIndexInventory.Observation(true,"replacement",true));
        // 执行生成不触发执行的确认预览并保存p，后续核对真实返回字段与当前场景预期。
        var p=service.preview(100);
        // 断言索引缺失或 UUID 替换的观测分类（p.observation()）：等于 "UUID_REPLACED"。
        assertThat(p.observation()).isEqualTo("UUID_REPLACED");
        // 断言允许确认原索引缺失标记（p.canReconcile()）：为真。
        assertThat(p.canReconcile()).isTrue();
        // 触发复核快照或确认写入结果，随后用真实返回值或依赖交互核对本用例规则。
        service.confirm(100,command(p));
        // 确认发生凭一致观测证明完成原索引缺失核对。
        verify(tasks).reconcile(eq(row),eq(new ProductIndexInventory.Observation(true,"replacement",true)),anyString());}
 // 原 UUID 仍存在时不允许声明其已不存在。
 @Test void originalUuidStillPresentCannotBeReportedAbsent(){
        // 预设观测物理索引 UUID、别名或发布位置返回 new ProductIndexInventory.Observation(true,"uuid-2",false)，使本例进入指定业务状态。
        when(inventory.inspect(any())).thenReturn(new ProductIndexInventory.Observation(true,"uuid-2",false));
        // 执行生成不触发执行的确认预览并保存p，后续核对真实返回字段与当前场景预期。
        var p=service.preview(100);
        // 断言允许确认原索引缺失标记（p.canReconcile()）：为假。
        assertThat(p.canReconcile()).isFalse();
        // 断言复核快照或确认写入结果会抛出异常 ApiException。
        assertThatThrownBy(()->service.confirm(100,command(p))).isInstanceOf(ApiException.class);
        // 确认没有发生凭一致观测证明完成原索引缺失核对。
        verify(tasks,never()).reconcile(any(),any(),anyString());}
 // 确认期间索引元数据变化返回状态冲突，不能据过期观测结束任务。
 @Test void metadataChangingBetweenReadsDoesNotConcludeTask(){
        // 保存 absent：构造Observation。
        var absent=new ProductIndexInventory.Observation(false,null,false);
        // 预设观测物理索引 UUID、别名或发布位置返回 absent，使本例进入指定业务状态。
        when(inventory.inspect(any())).thenReturn(absent);
        // 保存 c：生成带精确确认文案的合法命令，绑定请求 UUID、代际及预算或清理 UUID。
        var c=command(service.preview(100));
        // 预设观测物理索引 UUID、别名或发布位置返回 absent, new ProductIndexInventory.Observation(true,"replacement",false)，使本例进入指定业务状态。
        when(inventory.inspect(any())).thenReturn(absent,new ProductIndexInventory.Observation(true,"replacement",false));
        // 断言复核快照或确认写入结果会抛出业务错误 状态冲突（ErrorCode.STATE_CONFLICT）。
        assertThatThrownBy(()->service.confirm(100,c)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
        // 确认没有发生凭一致观测证明完成原索引缺失核对。
        verify(tasks,never()).reconcile(any(),any(),anyString());}
 // 完成后的相同确认凭持久化证明幂等重放，不再访问 ES。
 @Test void completedReplayUsesStoredProofAndSkipsElasticsearch(){
        // 构造 c：原索引身份、观测 UUID 和观测指纹的缺失确认，数据由本用例固定。
        var c=new ProductCleanupAbsenceConfirmation(NS+"_product_v2","uuid-2",null,HASH,"CONFIRM_ORIGINAL_ABSENT");
        // 预设读取已完成的人工核对证明返回 Optional.of(task("COMPLETED",1))，使本例进入指定业务状态。
        when(tasks.reconciliationReplay(eq(100L),anyString())).thenReturn(Optional.of(task("COMPLETED",1)));
        // 断言任务或商品状态（service.confirm(100,c).status()）：等于 "COMPLETED"。
        assertThat(service.confirm(100,c).status()).isEqualTo("COMPLETED");
        // 确认 inventory 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(inventory);}
 // 观测依赖失败不能解释为索引不存在，返回统一安全错误。
 @Test void unavailableObservationCannotBecomeAbsence(){
        // 预设观测物理索引 UUID、别名或发布位置抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(inventory.inspect(any())).thenThrow(new IllegalStateException("Synthetic private upstream body"));
        // 断言生成不触发执行的确认预览会抛出异常 ApiException。
        assertThatThrownBy(()->service.preview(100)).isInstanceOf(ApiException.class).hasMessage("Cleanup observation could not be confirmed.");
        // 确认没有发生凭一致观测证明完成原索引缺失核对。
        verify(tasks,never()).reconcile(any(),any(),anyString());}
 // 生成 ES 明确确认物理索引不存在的观测，区别于远程依赖异常。
 ProductIndexInventory.Observation absent(){
        // 返回构造Observation得到的测试数据或业务结果。
        return new ProductIndexInventory.Observation(false,null,false);}
 // 运行给定动作并同时核对 ApiException 类型和约定业务错误码。
 void code(Runnable operation,ErrorCode expected){
        // 断言执行传入的测试动作会抛出异常 ApiException。
        assertThatThrownBy(operation::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(expected));}
 // 远程观测预览继承类级 NEVER 事务传播，不能在数据库事务中访问 ES。
 @Test void previewUsesNeverTransactionBoundary() throws Exception {
  // 反射读取 method 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
  var method = ProductCleanupReconciliationService.class.getMethod("preview", long.class)
          .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
  // 断言method：为空。
  assertThat(method).isNull();
  // 反射读取 type 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
  var type = ProductCleanupReconciliationService.class
          .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
  // 断言type：不为空。
  assertThat(type).isNotNull();
  // 断言事务传播级别（type.propagation()）：等于 org.springframework.transaction.annotation.Propagation.NEVER。
  assertThat(type.propagation())
          .isEqualTo(org.springframework.transaction.annotation.Propagation.NEVER);
 }
 // 非法清理缺失观测预览先报输入校验失败，不能先查身份权限或读取业务数据。
 @Test void invalidReconciliationPreviewIsRejectedBeforeAuthorization(){
        // 执行生成不触发执行的确认预览并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.preview(0),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生取得当前已认证并授权的操作者。
        verify(tasks,never()).authenticatedActor();
        // 确认没有发生调用 detail(anyLong());。
        verify(tasks,never()).detail(anyLong());
        // 确认没有发生观测物理索引 UUID、别名或发布位置。
        verify(inventory,never()).inspect(any());}
 // 当前数据库授权已撤销时，在返回或读取业务数据前拒绝请求；令牌中的角色声明不能替代实时权限。
 @Test void currentDatabaseRevocationStopsReconciliationPreviewBeforeObservation(){
        // 预设取得当前已认证并授权的操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(tasks.authenticatedActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
        // 执行生成不触发执行的确认预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.preview(100),ErrorCode.ACCESS_DENIED);
        // 确认没有发生观测物理索引 UUID、别名或发布位置。
        verify(inventory,never()).inspect(any());}
 // 在清理缺失观测预览过程中撤销数据库当前权限，返回前复核必须扣留远程观测，不能使用读取前的旧授权。
 @Test void reconciliationPreviewThenCurrentGrantRevocationWithholdsObservation(){
        // 拦截观测物理索引 UUID、别名或发布位置，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(inventory.inspect(any())).thenAnswer(i->{
            // 预设取得当前已认证并授权的操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(tasks.authenticatedActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
            // 返回生成 ES 明确确认物理索引不存在的观测，区别于远程依赖异常得到的测试数据或业务结果。
            return absent();});
        // 执行生成不触发执行的确认预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.preview(100),ErrorCode.ACCESS_DENIED);
        // 确认发生观测物理索引 UUID、别名或发布位置。
        verify(inventory).inspect(any());}
 // 当前数据库授权已撤销时，在返回或读取业务数据前拒绝请求；令牌中的角色声明不能替代实时权限。
 @Test void currentDatabaseRevocationDuringDetailStopsReconciliationPreviewBeforeObservation(){
        // 预设调用 tasks.detail(100)抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(tasks.detail(100)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
        // 执行生成不触发执行的确认预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.preview(100),ErrorCode.ACCESS_DENIED);
        // 确认没有发生观测物理索引 UUID、别名或发布位置。
        verify(inventory,never()).inspect(any());}
 // 在清理缺失观测预览期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回远程观测。
 @Test void reconciliationPreviewThenIdentityChangeWithholdsObservation(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截取得当前已认证并授权的操作者，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(tasks.authenticatedActor()).thenAnswer(i->id.get());
        // 拦截观测物理索引 UUID、别名或发布位置，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(inventory.inspect(any())).thenAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 返回生成 ES 明确确认物理索引不存在的观测，区别于远程依赖异常得到的测试数据或业务结果。
            return absent();});
        // 执行生成不触发执行的确认预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.preview(100),ErrorCode.ACCESS_DENIED);}
 // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的预览。
 @Test void reconciliationPreviewThenAuthorizationDependencyFailureIsUnavailable(){
        // 拦截观测物理索引 UUID、别名或发布位置，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(inventory.inspect(any())).thenAnswer(i->{
            // 预设取得当前已认证并授权的操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(tasks.authenticatedActor()).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 返回生成 ES 明确确认物理索引不存在的观测，区别于远程依赖异常得到的测试数据或业务结果。
            return absent();});
        // 执行生成不触发执行的确认预览并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.preview(100),ErrorCode.DEPENDENCY_UNAVAILABLE);}
 // 在清理缺失观测预览后的权限复核中移除身份，必须报未认证并扣留远程观测。
 @Test void absentAuthenticationDuringReconciliationPreviewRecheckStopsObservation(){
        // 拦截观测物理索引 UUID、别名或发布位置，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(inventory.inspect(any())).thenAnswer(i->{
            // 预设取得当前已认证并授权的操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(tasks.authenticatedActor()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));
            // 返回生成 ES 明确确认物理索引不存在的观测，区别于远程依赖异常得到的测试数据或业务结果。
            return absent();});
        // 执行生成不触发执行的确认预览并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.preview(100),ErrorCode.UNAUTHORIZED);}
}
