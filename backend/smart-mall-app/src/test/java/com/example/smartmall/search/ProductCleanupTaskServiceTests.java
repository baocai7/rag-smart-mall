// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;
// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 的参数匹配器，精确控制桩与调用校验。
import static org.mockito.ArgumentMatchers.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入本目录共享的清理确认夹具。
import static com.example.smartmall.search.ProductCleanupTestData.*;
// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入ES 适配器与后台执行配置。
import com.example.smartmall.search.infrastructure.*;
// 引入统一业务异常与错误码。
import com.example.smartmall.shared.error.*;
// 引入审计或遥测的安全追踪 ID 生成器。
import com.example.smartmall.shared.trace.TraceIdGenerator;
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
// 校验清理任务的事务、幂等、删除尝试预算、审计及实时权限复核。
class ProductCleanupTaskServiceTests{
 // 把 repo 设为 Mockito 替身，独立控制清理任务、删除尝试和审计持久化端口的返回、故障和调用次数。
 final ProductCleanupRepository repo=mock(ProductCleanupRepository.class);
    // 把 history 设为 Mockito 替身，独立控制重建任务、代际路由、预算与审计持久化端口的返回、故障和调用次数。
    final ProductRebuildRepository history=mock(ProductRebuildRepository.class);
    // 把 snapshots 设为 Mockito 替身，独立控制清理候选的数据库快照与实时授权的返回、故障和调用次数。
    final ProductIndexCleanupSnapshotService snapshots=mock(ProductIndexCleanupSnapshotService.class);
    // 把 indexes 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
 // 用本例的受控依赖组装 service，测试清理任务原子授权与租约管理的实际实现。
 final ProductCleanupTaskService service=new ProductCleanupTaskService(repo,history,snapshots,indexes,Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC),new TraceIdGenerator());
 // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
 @BeforeEach void setup(){
        // 预设读取部署索引契约返回 new ProductSearchIndexContract(NS,1,2)，使本例进入指定业务状态。
        when(indexes.configuredContract()).thenReturn(new ProductSearchIndexContract(NS,1,2));
        // 预设读取并授权当前操作者返回 7L，使本例进入指定业务状态。
        when(snapshots.currentActor()).thenReturn(7L);
        // 预设锁定命名空间状态返回 true，使本例进入指定业务状态。
        when(repo.lockNamespace(NS)).thenReturn(true);}
 // 删除尝试预算耗尽后必须人工复核，不能继续预留删除许可。
 @Test void exhaustedWindowRequiresHumanReviewBeforeAnotherPermit(){
        // 保存 t：按状态和删除尝试次数构造清理任务，其余身份、确认和租约字段固定。
        var t=task("DELETING",3);
        // 构造 c：绑定精确清理任务的执行租约，数据由本用例固定。
        var c=new ProductCleanupClaim(t,"owner","token");
        // 预设核对并锁定有效清理租约返回 Optional.of(t)，使本例进入指定业务状态。
        when(repo.owned(c,NOW)).thenReturn(Optional.of(t));
        // 断言service.permit(c,review(true))：为假。
        assertThat(service.permit(c,review(true))).isFalse();
        // 确认发生持久化人工复核原因。
        verify(repo).review(100,ProductCleanupFailure.DELETE_RETRY_LIMIT.name(),NOW);
        // 确认没有发生预留一次删除尝试。
        verify(repo,never()).attempt(anyLong(),any());
        // 确认没有发生对工作者目标复核实时授权与路由。
        verify(snapshots,never()).confirmForActor(any());}
 // 过期租约不得完成清理任务或写成功审计。
 @Test void staleClaimCannotCompleteOrRecordAudit(){
        // 构造 c：绑定精确清理任务的执行租约，数据由本用例固定。
        var c=new ProductCleanupClaim(task("DELETING",1),"owner","token");
        // 断言service.complete(c,ProductIndexRemoval.Result.DELETE_CONFIRMED)：为假。
        assertThat(service.complete(c,ProductIndexRemoval.Result.DELETE_CONFIRMED)).isFalse();
        // 确认没有发生原子标记任务完成。
        verify(repo,never()).complete(anyLong(),any(),any());
        // 确认没有发生写入任务审计。
        verify(repo,never()).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());}
 // 只要已经登记删除尝试，就禁止取消可能已触发的清理动作。
 @Test void anyRegisteredDeleteAttemptPreventsCancellation(){
        // 预设锁定清理任务返回 Optional.of(task("DELETING",1))，使本例进入指定业务状态。
        when(repo.lock(100,NS)).thenReturn(Optional.of(task("DELETING",1)));
        // 断言取消尚未不可逆执行的任务会抛出业务错误 状态冲突（ErrorCode.STATE_CONFLICT）。
        assertThatThrownBy(()->service.cancel(100)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
        // 确认没有发生取消尚未不可逆执行的任务。
        verify(repo,never()).cancel(anyLong(),any());}
 // 已取消清理任务再次取消直接重放，不能重复修改和写审计。
 @Test void cancellationNaturallyReplaysWithoutDuplicateAudit(){
        // 预设锁定清理任务返回 Optional.of(task("CANCELLED",0))，使本例进入指定业务状态。
        when(repo.lock(100,NS)).thenReturn(Optional.of(task("CANCELLED",0)));
        // 断言任务或商品状态（service.cancel(100).status()）：等于 "CANCELLED"。
        assertThat(service.cancel(100).status()).isEqualTo("CANCELLED");
        // 确认没有发生取消尚未不可逆执行的任务。
        verify(repo,never()).cancel(anyLong(),any());
        // 确认没有发生写入任务审计。
        verify(repo,never()).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());}
 // 同一幂等键不能携带不同确认哈希重放另一范围。
 @Test void changedRequestHashCannotReplayAnotherConfirmedScope(){
        // 预设按发起者与请求 UUID 查重返回 Optional.of(task("PENDING",0))，使本例进入指定业务状态。
        when(repo.findRequest(7,command().requestId())).thenReturn(Optional.of(task("PENDING",0)));
        // 断言查找同一幂等请求的既有任务会抛出业务错误 状态冲突（ErrorCode.STATE_CONFLICT）。
        assertThatThrownBy(()->service.replay(command(),"b".repeat(64))).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));}
 // 人工完成重放必须与原审计证明哈希相同。
 @Test void manualCompletionReplayRequiresSameAuditProof(){
        // 保存 done：生成带 ABSENT_CONFIRMED 结果和完成时间的任务，供人工核对幂等用例复用。
        var done=completedAbsent();
        // 预设读取当前命名空间内的任务返回 Optional.of(done)，使本例进入指定业务状态。
        when(repo.find(100,NS)).thenReturn(Optional.of(done));
        // 预设读取已保存人工完成证明哈希返回 Optional.of(HASH)，使本例进入指定业务状态。
        when(repo.reconciliationHash(100)).thenReturn(Optional.of(HASH));
        // 断言service.reconciliationReplay(100,HASH)：包含 done。
        assertThat(service.reconciliationReplay(100,HASH)).contains(done);
        // 断言读取已完成的人工核对证明会抛出异常 ApiException。
        assertThatThrownBy(()->service.reconciliationReplay(100,"b".repeat(64))).isInstanceOf(ApiException.class);
        // 确认没有发生原子标记任务完成。
        verify(repo,never()).complete(anyLong(),any(),any());}
 // 任务已重新授权进入新状态后，旧人工观测不能覆盖它。
 @Test void reauthorizedTaskCannotBeOverwrittenByOldObservation(){
        // 保存 old：按状态和删除尝试次数构造清理任务，其余身份、确认和租约字段固定。
        var old=task("REVIEW_REQUIRED",1);
        // 预设锁定清理任务返回 Optional.of(task("PENDING",1))，使本例进入指定业务状态。
        when(repo.lock(100,NS)).thenReturn(Optional.of(task("PENDING",1)));
        // 断言凭一致观测证明完成原索引缺失核对会抛出异常 ApiException。
        assertThatThrownBy(()->service.reconcile(old,new ProductIndexInventory.Observation(false,null,false),HASH)).isInstanceOf(ApiException.class);
        // 确认没有发生原子标记任务完成。
        verify(repo,never()).complete(anyLong(),any(),any());}
 // 实际观测仍存在原 UUID 时，即使提交缺失声明也不能结束任务。
 @Test void presentOriginalCannotConcludeEvenWithAnAbsentClaim(){
        // 保存 old：按状态和删除尝试次数构造清理任务，其余身份、确认和租约字段固定。
        var old=task("REVIEW_REQUIRED",1);
        // 预设锁定清理任务返回 Optional.of(old)，使本例进入指定业务状态。
        when(repo.lock(100,NS)).thenReturn(Optional.of(old));
        // 断言凭一致观测证明完成原索引缺失核对会抛出异常 ApiException。
        assertThatThrownBy(()->service.reconcile(old,new ProductIndexInventory.Observation(true,"uuid-2",false),HASH)).isInstanceOf(ApiException.class);
        // 确认没有发生写入任务审计。
        verify(repo,never()).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());}
 // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 只读事务及 5 秒超时，避免把远程调用或长等待包在数据库事务内。
 @Test void listUsesShortReadCommittedReadTransaction() throws Exception {
  // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
  var transaction = ProductCleanupTaskService.class.getMethod("list", Long.class, int.class)
          .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
  // 断言transaction：不为空。
  assertThat(transaction).isNotNull();
  // 断言只读事务标记（transaction.readOnly()）：为真。
  assertThat(transaction.readOnly()).isTrue();
  // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
  assertThat(transaction.propagation())
          .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
  // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
  assertThat(transaction.isolation())
          .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
  // 断言事务超时秒数（transaction.timeout()）：等于 5。
  assertThat(transaction.timeout()).isEqualTo(5);
 }
 // 非法历史游标与页数边界先报输入校验失败，不能先查身份权限或读取业务数据。
 @Test void invalidHistoryBoundsAreRejectedBeforeAuthorization(){
        // 执行读取有界历史分页并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.list(null,21),ErrorCode.VALIDATION_FAILED);
        // 执行读取有界历史分页并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.list(0L,20),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生读取并授权当前操作者。
        verify(snapshots,never()).currentActor();
        // 确认没有发生读取有界历史分页。
        verify(repo,never()).list(anyString(),nullable(Long.class),anyInt());}
 // 当前数据库授权已撤销时，在返回或读取业务数据前拒绝请求；令牌中的角色声明不能替代实时权限。
 @Test void currentDatabaseRevocationStopsHistoryBeforeReturn(){
        // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.list(null,20),ErrorCode.ACCESS_DENIED);
        // 确认没有发生读取有界历史分页。
        verify(repo,never()).list(anyString(),nullable(Long.class),anyInt());}
 // 在任务历史分页过程中撤销数据库当前权限，返回前复核必须扣留分页结果，不能使用读取前的旧授权。
 @Test void historyThenCurrentGrantRevocationWithholdsPage(){
        // 拦截读取有界历史分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.list(null,20),ErrorCode.ACCESS_DENIED);
        // 确认发生读取有界历史分页。
        verify(repo).list(NS,null,21);
        // 确认发生读取并授权当前操作者，调用次数为 2。
        verify(snapshots,times(2)).currentActor();}
 // 在任务历史分页期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回分页结果。
 @Test void historyThenIdentityChangeWithholdsPage(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取并授权当前操作者，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(snapshots.currentActor()).thenAnswer(i->id.get());
        // 拦截读取有界历史分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.list(null,20),ErrorCode.ACCESS_DENIED);}
 // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
 @Test void historyThenAuthorizationDependencyFailureIsUnavailable(){
        // 拦截读取有界历史分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行读取有界历史分页并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.list(null,20),ErrorCode.DEPENDENCY_UNAVAILABLE);}
 // 在任务历史分页后的权限复核中移除身份，必须报未认证并扣留分页结果。
 @Test void absentAuthenticationDuringHistoryRecheckStopsPage(){
        // 拦截读取有界历史分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行读取有界历史分页并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.list(null,20),ErrorCode.UNAUTHORIZED);}
 // 在任务历史分页期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回业务结果。
 @Test void actorIdentityMismatchDuringHistoryStopsReturn(){
        // 拦截读取有界历史分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 预设读取并授权当前操作者返回 8L，使本例进入指定业务状态。
            when(snapshots.currentActor()).thenReturn(8L);
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.list(null,20),ErrorCode.ACCESS_DENIED);}
 // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 只读事务及 5 秒超时，避免把远程调用或长等待包在数据库事务内。
 @Test void detailUsesShortReadCommittedReadTransaction() throws Exception {
  // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
  var transaction = ProductCleanupTaskService.class.getMethod("detail", long.class)
          .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
  // 断言transaction：不为空。
  assertThat(transaction).isNotNull();
  // 断言只读事务标记（transaction.readOnly()）：为真。
  assertThat(transaction.readOnly()).isTrue();
  // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
  assertThat(transaction.propagation())
          .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
  // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
  assertThat(transaction.isolation())
          .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
  // 断言事务超时秒数（transaction.timeout()）：等于 5。
  assertThat(transaction.timeout()).isEqualTo(5);
 }
 // 非法详情标识先报输入校验失败，不能先查身份权限或读取业务数据。
 @Test void invalidDetailIdIsRejectedBeforeAuthorization(){
        // 执行调用 service.detail(0),ErrorCode.VALIDATION_FAILED);并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.detail(0),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生读取并授权当前操作者。
        verify(snapshots,never()).currentActor();
        // 确认没有发生读取当前命名空间内的任务。
        verify(repo,never()).find(anyLong(),anyString());}
 // 当前数据库授权已撤销时，在返回或读取业务数据前拒绝请求；令牌中的角色声明不能替代实时权限。
 @Test void currentDatabaseRevocationStopsDetailBeforeReturn(){
        // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
        // 执行调用 service.detail(100),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.detail(100),ErrorCode.ACCESS_DENIED);
        // 确认没有发生读取当前命名空间内的任务。
        verify(repo,never()).find(anyLong(),anyString());}
 // 在任务详情过程中撤销数据库当前权限，返回前复核必须扣留任务视图，不能使用读取前的旧授权。
 @Test void detailThenCurrentGrantRevocationWithholdsTask(){
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(100,NS)).thenAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
            // 返回调用 Optional.of(task("PENDING",0))得到的测试数据或业务结果。
            return Optional.of(task("PENDING",0));});
        // 执行调用 service.detail(100),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.detail(100),ErrorCode.ACCESS_DENIED);
        // 确认发生读取当前命名空间内的任务。
        verify(repo).find(100,NS);
        // 确认发生读取并授权当前操作者，调用次数为 2。
        verify(snapshots,times(2)).currentActor();}
 // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
 @Test void missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(100,NS)).thenAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行调用 service.detail(100),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.detail(100),ErrorCode.ACCESS_DENIED);}
 // 在任务详情期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回任务视图。
 @Test void detailThenIdentityChangeWithholdsTask(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取并授权当前操作者，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(snapshots.currentActor()).thenAnswer(i->id.get());
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(100,NS)).thenAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 返回调用 Optional.of(task("PENDING",0))得到的测试数据或业务结果。
            return Optional.of(task("PENDING",0));});
        // 执行调用 service.detail(100),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.detail(100),ErrorCode.ACCESS_DENIED);}
 // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
 @Test void detailThenAuthorizationDependencyFailureIsUnavailable(){
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(100,NS)).thenAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 返回调用 Optional.of(task("PENDING",0))得到的测试数据或业务结果。
            return Optional.of(task("PENDING",0));});
        // 执行调用 service.detail(100),ErrorCode.DEPENDENCY_UNAVAILABLE);并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.detail(100),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    // 在任务详情后的权限复核中移除身份，必须报未认证并扣留任务视图。
    @Test void absentAuthenticationDuringDetailRecheckStopsTask(){
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(100,NS)).thenAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));
            // 返回调用 Optional.of(task("PENDING",0))得到的测试数据或业务结果。
            return Optional.of(task("PENDING",0));});
        // 执行调用 service.detail(100),ErrorCode.UNAUTHORIZED);并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.detail(100),ErrorCode.UNAUTHORIZED);}
 // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 写事务及 10 秒超时，避免把远程调用或长等待包在数据库事务内。
 @Test void cancelUsesShortReadCommittedWriteTransaction() throws Exception {
  // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
  var transaction = ProductCleanupTaskService.class.getMethod("cancel", long.class)
          .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
  // 断言transaction：不为空。
  assertThat(transaction).isNotNull();
  // 断言只读事务标记（transaction.readOnly()）：为假。
  assertThat(transaction.readOnly()).isFalse();
  // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
  assertThat(transaction.propagation())
          .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
  // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
  assertThat(transaction.isolation())
          .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
  // 断言事务超时秒数（transaction.timeout()）：等于 10。
  assertThat(transaction.timeout()).isEqualTo(10);
 }
 // 非法取消标识先报输入校验失败，不能先查身份权限或读取业务数据。
 @Test void invalidCancelIdIsRejectedBeforeAuthorization(){
        // 执行取消尚未不可逆执行的任务并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.cancel(0),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生读取并授权当前操作者。
        verify(snapshots,never()).currentActor();
        // 确认没有发生锁定清理任务。
        verify(repo,never()).lock(anyLong(),anyString());}
 // 当前数据库授权已撤销时，在任何状态写入前拒绝请求；令牌中的角色声明不能替代实时权限。
 @Test void currentDatabaseRevocationStopsCancelBeforeWrite(){
        // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
        // 执行取消尚未不可逆执行的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.cancel(100),ErrorCode.ACCESS_DENIED);
        // 确认没有发生锁定清理任务。
        verify(repo,never()).lock(anyLong(),anyString());
        // 确认没有发生取消尚未不可逆执行的任务。
        verify(repo,never()).cancel(anyLong(),any());}
 // 在重建取消过程中撤销数据库当前权限，返回前复核必须扣留任务视图，不能使用读取前的旧授权。
 @Test void cancelThenCurrentGrantRevocationWithholdsJob(){
        // 预设锁定清理任务返回 Optional.of(task("PENDING",0))，使本例进入指定业务状态。
        when(repo.lock(100,NS)).thenReturn(Optional.of(task("PENDING",0)));
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行取消尚未不可逆执行的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.cancel(100),ErrorCode.ACCESS_DENIED);
        // 确认发生取消尚未不可逆执行的任务。
        verify(repo).cancel(eq(100L),any());
        // 确认发生读取并授权当前操作者，调用次数为 2。
        verify(snapshots,times(2)).currentActor();}
 // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
 @Test void missingCancelThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 拦截锁定清理任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.lock(100,NS)).thenAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行取消尚未不可逆执行的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.cancel(100),ErrorCode.ACCESS_DENIED);
        // 确认没有发生取消尚未不可逆执行的任务。
        verify(repo,never()).cancel(anyLong(),any());}
 // 在重建取消期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回任务视图。
 @Test void cancelThenIdentityChangeWithholdsJob(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取并授权当前操作者，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(snapshots.currentActor()).thenAnswer(i->id.get());
        // 预设锁定清理任务返回 Optional.of(task("PENDING",0))，使本例进入指定业务状态。
        when(repo.lock(100,NS)).thenReturn(Optional.of(task("PENDING",0)));
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行取消尚未不可逆执行的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.cancel(100),ErrorCode.ACCESS_DENIED);}
 // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
 @Test void cancelThenAuthorizationDependencyFailureIsUnavailable(){
        // 预设锁定清理任务返回 Optional.of(task("PENDING",0))，使本例进入指定业务状态。
        when(repo.lock(100,NS)).thenReturn(Optional.of(task("PENDING",0)));
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行取消尚未不可逆执行的任务并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.cancel(100),ErrorCode.DEPENDENCY_UNAVAILABLE);}
 // 在重建取消后的权限复核中移除身份，必须报未认证并扣留任务视图。
 @Test void absentAuthenticationDuringCancelRecheckStopsJob(){
        // 预设锁定清理任务返回 Optional.of(task("PENDING",0))，使本例进入指定业务状态。
        when(repo.lock(100,NS)).thenReturn(Optional.of(task("PENDING",0)));
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行取消尚未不可逆执行的任务并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.cancel(100),ErrorCode.UNAUTHORIZED);}
 // 建立清理准入所需的来源锁、无重复请求、无已有索引实例任务及新建后的任务回读。
 void admit(){
        // 执行持久化人工复核原因并保存r，后续核对真实返回字段与当前场景预期。
        var r=review(true);
        // 预设锁定来源重建任务返回 Optional.of(r.snapshot().jobs().getFirst())，使本例进入指定业务状态。
        when(history.lockJob(20,NS)).thenReturn(Optional.of(r.snapshot().jobs().getFirst()));
        // 预设按发起者与请求 UUID 查重返回 Optional.empty()，使本例进入指定业务状态。
        when(repo.findRequest(7,command().requestId())).thenReturn(Optional.empty());
        // 预设查询同一索引 UUID 的既有清理任务返回 Optional.empty()，使本例进入指定业务状态。
        when(repo.incarnation(NS,2,"uuid-2")).thenReturn(Optional.empty());
        // 预设读取当前命名空间内的任务返回 Optional.of(task("PENDING",0))，使本例进入指定业务状态。
        when(repo.find(anyLong(),eq(NS))).thenReturn(Optional.of(task("PENDING",0)));}
 // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 写事务及 10 秒超时，避免把远程调用或长等待包在数据库事务内。
 @Test void createUsesShortReadCommittedWriteTransaction() throws Exception {
  // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
  var transaction = ProductCleanupTaskService.class.getMethod("create", ProductCleanupCommand.class, String.class, ProductIndexCleanupService.Review.class)
          .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
  // 断言transaction：不为空。
  assertThat(transaction).isNotNull();
  // 断言只读事务标记（transaction.readOnly()）：为假。
  assertThat(transaction.readOnly()).isFalse();
  // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
  assertThat(transaction.propagation())
          .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
  // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
  assertThat(transaction.isolation())
          .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
  // 断言事务超时秒数（transaction.timeout()）：等于 10。
  assertThat(transaction.timeout()).isEqualTo(10);
 }
 // 非法清理任务创建先报输入校验失败，不能先查身份权限或读取业务数据。
 @Test void invalidCleanupRequestIsRejectedBeforeAuthorization(){
        // 执行原子创建任务并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.create(null,HASH,review(true)),ErrorCode.VALIDATION_FAILED);
        // 执行原子创建任务并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.create(command(),null,review(true)),ErrorCode.VALIDATION_FAILED);
        // 执行原子创建任务并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.create(command(),HASH,null),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生读取并授权当前操作者。
        verify(snapshots,never()).currentActor();
        // 确认没有发生保存新任务及确认预算。
        verify(repo,never()).insert(any(),any(),any());}
 // 当前数据库授权已撤销时，在任何状态写入前拒绝请求；令牌中的角色声明不能替代实时权限。
 @Test void currentDatabaseRevocationStopsCleanupRequestBeforeWrite(){
        // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
        // 执行原子创建任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.create(command(),HASH,review(true)),ErrorCode.ACCESS_DENIED);
        // 确认没有发生保存新任务及确认预算。
        verify(repo,never()).insert(any(),any(),any());
        // 确认没有发生写入任务审计。
        verify(repo,never()).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());}
 // 在清理任务创建过程中撤销数据库当前权限，返回前复核必须扣留任务视图，不能使用读取前的旧授权。
 @Test void cleanupRequestThenCurrentGrantRevocationWithholdsTask(){
        // 复用测试准备步骤：建立清理准入所需的来源锁、无重复请求、无已有索引实例任务及新建后的任务回读。
        admit();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行原子创建任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.create(command(),HASH,review(true)),ErrorCode.ACCESS_DENIED);
        // 确认发生保存新任务及确认预算。
        verify(repo).insert(any(),any(),any());
        // 确认发生读取并授权当前操作者，调用次数为 2。
        verify(snapshots,times(2)).currentActor();}
 // 在清理任务创建过程中撤销数据库当前权限，返回前复核必须扣留业务结果，不能使用读取前的旧授权。
 @Test void existingCleanupRequestThenCurrentGrantRevocationWithholdsReplay(){
        // 预设按发起者与请求 UUID 查重返回 Optional.of(task("PENDING",0))，使本例进入指定业务状态。
        when(repo.findRequest(7,command().requestId())).thenReturn(Optional.of(task("PENDING",0)));
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
            // 返回 true，作为当前模拟操作是否成功的结果。
            return true;}).when(repo).lockNamespace(NS);
        // 执行原子创建任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.create(command(),HASH,review(true)),ErrorCode.ACCESS_DENIED);
        // 确认没有发生保存新任务及确认预算。
        verify(repo,never()).insert(any(),any(),any());}
 // 在清理任务创建期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回任务视图。
 @Test void cleanupRequestThenIdentityChangeWithholdsTask(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取并授权当前操作者，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(snapshots.currentActor()).thenAnswer(i->id.get());
        // 复用测试准备步骤：建立清理准入所需的来源锁、无重复请求、无已有索引实例任务及新建后的任务回读。
        admit();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行原子创建任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.create(command(),HASH,review(true)),ErrorCode.ACCESS_DENIED);}
 // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
 @Test void cleanupRequestThenAuthorizationDependencyFailureIsUnavailable(){
        // 复用测试准备步骤：建立清理准入所需的来源锁、无重复请求、无已有索引实例任务及新建后的任务回读。
        admit();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行原子创建任务并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.create(command(),HASH,review(true)),ErrorCode.DEPENDENCY_UNAVAILABLE);}
 // 在清理任务创建后的权限复核中移除身份，必须报未认证并扣留任务视图。
 @Test void absentAuthenticationDuringCleanupRequestRecheckStopsTask(){
        // 复用测试准备步骤：建立清理准入所需的来源锁、无重复请求、无已有索引实例任务及新建后的任务回读。
        admit();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行原子创建任务并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.create(command(),HASH,review(true)),ErrorCode.UNAUTHORIZED);}
 // 建立 REVIEW_REQUIRED 清理任务恢复为 PENDING 的合法锁定和来源状态。
 void resumeAdmit(){
        // 执行持久化人工复核原因并保存r，后续核对真实返回字段与当前场景预期。
        var r=review(true);
        // 预设锁定来源重建任务返回 Optional.of(r.snapshot().jobs().getFirst())，使本例进入指定业务状态。
        when(history.lockJob(20,NS)).thenReturn(Optional.of(r.snapshot().jobs().getFirst()));
        // 预设锁定清理任务返回 Optional.of(task("REVIEW_REQUIRED",0))，使本例进入指定业务状态。
        when(repo.lock(100,NS)).thenReturn(Optional.of(task("REVIEW_REQUIRED",0)));
        // 预设读取当前命名空间内的任务返回 Optional.of(task("PENDING",0))，使本例进入指定业务状态。
        when(repo.find(100,NS)).thenReturn(Optional.of(task("PENDING",0)));}
 // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 写事务及 10 秒超时，避免把远程调用或长等待包在数据库事务内。
 @Test void resumeUsesShortReadCommittedWriteTransaction() throws Exception {
  // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
  var transaction = ProductCleanupTaskService.class.getMethod("resume", long.class, ProductIndexCleanupService.Review.class)
          .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
  // 断言transaction：不为空。
  assertThat(transaction).isNotNull();
  // 断言只读事务标记（transaction.readOnly()）：为假。
  assertThat(transaction.readOnly()).isFalse();
  // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
  assertThat(transaction.propagation())
          .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
  // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
  assertThat(transaction.isolation())
          .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
  // 断言事务超时秒数（transaction.timeout()）：等于 10。
  assertThat(transaction.timeout()).isEqualTo(10);
 }
 // 非法清理任务恢复先报输入校验失败，不能先查身份权限或读取业务数据。
 @Test void invalidCleanupResumeIsRejectedBeforeAuthorization(){
        // 执行重新授权并恢复清理任务并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.resume(0,review(true)),ErrorCode.VALIDATION_FAILED);
        // 执行重新授权并恢复清理任务并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.resume(100,null),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生读取并授权当前操作者。
        verify(snapshots,never()).currentActor();
        // 确认没有发生重新授权并恢复清理任务。
        verify(repo,never()).resume(anyLong(),anyLong(),anyString(),any());}
 // 当前数据库授权已撤销时，在任何状态写入前拒绝请求；令牌中的角色声明不能替代实时权限。
 @Test void currentDatabaseRevocationStopsCleanupResumeBeforeWrite(){
        // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
        // 执行重新授权并恢复清理任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.resume(100,review(true)),ErrorCode.ACCESS_DENIED);
        // 确认没有发生重新授权并恢复清理任务。
        verify(repo,never()).resume(anyLong(),anyLong(),anyString(),any());}
 // 在清理任务恢复过程中撤销数据库当前权限，返回前复核必须扣留任务视图，不能使用读取前的旧授权。
 @Test void cleanupResumeThenCurrentGrantRevocationWithholdsTask(){
        // 复用测试准备步骤：建立 REVIEW_REQUIRED 清理任务恢复为 PENDING 的合法锁定和来源状态。
        resumeAdmit();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行重新授权并恢复清理任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.resume(100,review(true)),ErrorCode.ACCESS_DENIED);
        // 确认发生重新授权并恢复清理任务。
        verify(repo).resume(eq(100L),eq(7L),anyString(),any());
        // 确认发生读取并授权当前操作者，调用次数为 2。
        verify(snapshots,times(2)).currentActor();}
 // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
 @Test void missingCleanupResumeThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 拦截锁定清理任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.lock(100,NS)).thenAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行重新授权并恢复清理任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.resume(100,review(true)),ErrorCode.ACCESS_DENIED);
        // 确认没有发生重新授权并恢复清理任务。
        verify(repo,never()).resume(anyLong(),anyLong(),anyString(),any());}
 // 在清理任务恢复期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回任务视图。
 @Test void cleanupResumeThenIdentityChangeWithholdsTask(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取并授权当前操作者，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(snapshots.currentActor()).thenAnswer(i->id.get());
        // 复用测试准备步骤：建立 REVIEW_REQUIRED 清理任务恢复为 PENDING 的合法锁定和来源状态。
        resumeAdmit();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行重新授权并恢复清理任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.resume(100,review(true)),ErrorCode.ACCESS_DENIED);}
 // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
 @Test void cleanupResumeThenAuthorizationDependencyFailureIsUnavailable(){
        // 复用测试准备步骤：建立 REVIEW_REQUIRED 清理任务恢复为 PENDING 的合法锁定和来源状态。
        resumeAdmit();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行重新授权并恢复清理任务并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.resume(100,review(true)),ErrorCode.DEPENDENCY_UNAVAILABLE);}
 // 在清理任务恢复后的权限复核中移除身份，必须报未认证并扣留任务视图。
 @Test void absentAuthenticationDuringCleanupResumeRecheckStopsTask(){
        // 复用测试准备步骤：建立 REVIEW_REQUIRED 清理任务恢复为 PENDING 的合法锁定和来源状态。
        resumeAdmit();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行重新授权并恢复清理任务并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.resume(100,review(true)),ErrorCode.UNAUTHORIZED);}
 // 建立可人工核对的清理任务锁及完成后的回读状态。
 void reconcileAdmit(){
        // 预设锁定清理任务返回 Optional.of(task("REVIEW_REQUIRED",1))，使本例进入指定业务状态。
        when(repo.lock(100,NS)).thenReturn(Optional.of(task("REVIEW_REQUIRED",1)));
        // 预设读取当前命名空间内的任务返回 Optional.of(completedAbsent())，使本例进入指定业务状态。
        when(repo.find(100,NS)).thenReturn(Optional.of(completedAbsent()));}
 // 生成 ES 明确确认物理索引不存在的观测，区别于远程依赖异常。
 ProductIndexInventory.Observation absent(){
        // 返回构造Observation得到的测试数据或业务结果。
        return new ProductIndexInventory.Observation(false,null,false);}
 // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 写事务及 10 秒超时，避免把远程调用或长等待包在数据库事务内。
 @Test void reconcileUsesShortReadCommittedWriteTransaction() throws Exception {
  // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
  var transaction = ProductCleanupTaskService.class.getMethod("reconcile", ProductCleanupTask.class, ProductIndexInventory.Observation.class, String.class)
          .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
  // 断言transaction：不为空。
  assertThat(transaction).isNotNull();
  // 断言只读事务标记（transaction.readOnly()）：为假。
  assertThat(transaction.readOnly()).isFalse();
  // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
  assertThat(transaction.propagation())
          .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
  // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
  assertThat(transaction.isolation())
          .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
  // 断言事务超时秒数（transaction.timeout()）：等于 10。
  assertThat(transaction.timeout()).isEqualTo(10);
 }
 // 非法清理任务人工核对先报输入校验失败，不能先查身份权限或读取业务数据。
 @Test void invalidCleanupReconcileIsRejectedBeforeAuthorization(){
        // 执行凭一致观测证明完成原索引缺失核对并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.reconcile(null,absent(),HASH),ErrorCode.VALIDATION_FAILED);
        // 执行凭一致观测证明完成原索引缺失核对并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.reconcile(task("REVIEW_REQUIRED",1),null,HASH),ErrorCode.VALIDATION_FAILED);
        // 执行凭一致观测证明完成原索引缺失核对并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.reconcile(task("REVIEW_REQUIRED",1),absent(),null),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生读取并授权当前操作者。
        verify(snapshots,never()).currentActor();
        // 确认没有发生原子标记任务完成。
        verify(repo,never()).complete(anyLong(),any(),any());}
 // 当前数据库授权已撤销时，在任何状态写入前拒绝请求；令牌中的角色声明不能替代实时权限。
 @Test void currentDatabaseRevocationStopsCleanupReconcileBeforeWrite(){
        // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
        // 执行凭一致观测证明完成原索引缺失核对并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.reconcile(task("REVIEW_REQUIRED",1),absent(),HASH),ErrorCode.ACCESS_DENIED);
        // 确认没有发生原子标记任务完成。
        verify(repo,never()).complete(anyLong(),any(),any());}
 // 在清理任务人工核对过程中撤销数据库当前权限，返回前复核必须扣留任务视图，不能使用读取前的旧授权。
 @Test void cleanupReconcileThenCurrentGrantRevocationWithholdsTask(){
        // 复用测试准备步骤：建立可人工核对的清理任务锁及完成后的回读状态。
        reconcileAdmit();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行凭一致观测证明完成原索引缺失核对并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.reconcile(task("REVIEW_REQUIRED",1),absent(),HASH),ErrorCode.ACCESS_DENIED);
        // 确认发生原子标记任务完成。
        verify(repo).complete(eq(100L),eq(ProductIndexRemoval.Result.ABSENT_CONFIRMED),any());
        // 确认发生读取并授权当前操作者，调用次数为 2。
        verify(snapshots,times(2)).currentActor();}
 // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
 @Test void missingCleanupReconcileThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 拦截锁定清理任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.lock(100,NS)).thenAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current platform maintenance permission is required."));
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行凭一致观测证明完成原索引缺失核对并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.reconcile(task("REVIEW_REQUIRED",1),absent(),HASH),ErrorCode.ACCESS_DENIED);
        // 确认没有发生原子标记任务完成。
        verify(repo,never()).complete(anyLong(),any(),any());}
 // 在清理任务人工核对期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回任务视图。
 @Test void cleanupReconcileThenIdentityChangeWithholdsTask(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取并授权当前操作者，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(snapshots.currentActor()).thenAnswer(i->id.get());
        // 复用测试准备步骤：建立可人工核对的清理任务锁及完成后的回读状态。
        reconcileAdmit();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行凭一致观测证明完成原索引缺失核对并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.reconcile(task("REVIEW_REQUIRED",1),absent(),HASH),ErrorCode.ACCESS_DENIED);}
 // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
 @Test void cleanupReconcileThenAuthorizationDependencyFailureIsUnavailable(){
        // 复用测试准备步骤：建立可人工核对的清理任务锁及完成后的回读状态。
        reconcileAdmit();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行凭一致观测证明完成原索引缺失核对并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.reconcile(task("REVIEW_REQUIRED",1),absent(),HASH),ErrorCode.DEPENDENCY_UNAVAILABLE);}
 // 在清理任务人工核对后的权限复核中移除身份，必须报未认证并扣留任务视图。
 @Test void absentAuthenticationDuringCleanupReconcileRecheckStopsTask(){
        // 复用测试准备步骤：建立可人工核对的清理任务锁及完成后的回读状态。
        reconcileAdmit();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取并授权当前操作者抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(snapshots.currentActor()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行凭一致观测证明完成原索引缺失核对并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.reconcile(task("REVIEW_REQUIRED",1),absent(),HASH),ErrorCode.UNAUTHORIZED);}
 // 运行给定动作并同时核对 ApiException 类型和约定业务错误码。
 void code(Runnable operation,ErrorCode expected){
        // 断言执行传入的测试动作会抛出异常 ApiException。
        assertThatThrownBy(operation::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(expected));}
 // 生成带 ABSENT_CONFIRMED 结果和完成时间的任务，供人工核对幂等用例复用。
 ProductCleanupTask completedAbsent(){
        // 保存 t：按状态和删除尝试次数构造清理任务，其余身份、确认和租约字段固定。
        var t=task("COMPLETED",1);
        // 返回构造清理索引代际、UUID、确认哈希、尝试预算、状态和租约得到的测试数据或业务结果。
        return new ProductCleanupTask(t.id(),t.taskNo(),t.namespace(),t.sourceJobId(),t.requestedBy(),t.authorizedBy(),t.requestHash(),t.generation(),t.dimensions(),t.indexUuid(),t.previewHash(),t.status(),t.deleteAttempts(),t.retryAttempts(),"ABSENT_CONFIRMED",null,null,null,null,t.createdAt(),t.startedAt(),NOW);}

}
