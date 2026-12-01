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
// 引入ES 适配器与后台执行配置。
import com.example.smartmall.search.infrastructure.*;
// 引入统一业务异常与错误码。
import com.example.smartmall.shared.error.*;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;
// 校验索引清理准入只接受经过复核的精确候选，同时支持已授权任务幂等重放。
class ProductCleanupAdmissionServiceTests{
 // 把 tasks 设为 Mockito 替身，独立控制清理任务原子授权与租约管理的返回、故障和调用次数。
 final ProductCleanupTaskService tasks=mock(ProductCleanupTaskService.class);
    // 把 previews 设为 Mockito 替身，独立控制物理索引清理候选资格复核的返回、故障和调用次数。
    final ProductIndexCleanupService previews=mock(ProductIndexCleanupService.class);
    // 把 indexes 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
 // 用传入开关或超时组装被测服务，使每个用例能独立控制执行边界。
 ProductCleanupAdmissionService service(boolean enabled){
        // 返回构造精确清理候选任务准入服务得到的测试数据或业务结果。
        return new ProductCleanupAdmissionService(tasks,previews,new ProductCleanupProperties(enabled,1000,0,1000,Duration.ofSeconds(10)),indexes);}
 // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
 @BeforeEach void setup(){
        // 预设读取部署索引契约返回 new ProductSearchIndexContract(NS,1,2)，使本例进入指定业务状态。
        when(indexes.configuredContract()).thenReturn(new ProductSearchIndexContract(NS,1,2));}
 // 执行开关关闭仍允许重放既有授权任务，且不再远程审查候选。
 @Test void replayWorksWithExecutionDisabledWithoutAnotherRemoteReview(){
        // 预设查找同一幂等请求的既有任务返回 Optional.of(task("COMPLETED",1))，使本例进入指定业务状态。
        when(tasks.replay(any(),anyString())).thenReturn(Optional.of(task("COMPLETED",1)));
        // 断言任务或商品状态（service(false).request(command()).status()）：等于 "COMPLETED"。
        assertThat(service(false).request(command()).status()).isEqualTo("COMPLETED");
        // 确认 previews 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(previews);}
 // 执行未启用时拒绝新清理准入，不创建任务或远程预览。
 @Test void disabledAdmissionDoesNotCreateOrReview(){
        // 断言用传入开关或超时组装被测服务，使每个用例能独立控制执行边界会抛出业务错误 依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        assertThatThrownBy(()->service(false).request(command())).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        // 确认 previews 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(previews);
        // 确认没有发生原子创建任务。
        verify(tasks,never()).create(any(),anyString(),any());}
 // 候选不合资格或 UUID 与确认不符时不能创建清理任务。
 @Test void nonEligibleOrChangedUuidCannotBeAuthorized(){
        // 执行持久化人工复核原因并保存protectedReview，后续核对真实返回字段与当前场景预期。
        var protectedReview=review(false);
        // 预设重新审查精确清理来源任务返回 protectedReview，使本例进入指定业务状态。
        when(previews.reviewTarget(20)).thenReturn(protectedReview);
        // 断言用传入开关或超时组装被测服务，使每个用例能独立控制执行边界会抛出异常 ApiException。
        assertThatThrownBy(()->service(true).request(command())).isInstanceOf(ApiException.class);
        // 预设重新审查精确清理来源任务返回 review(true)，使本例进入指定业务状态。
        when(previews.reviewTarget(20)).thenReturn(review(true));
        // 保存 c：生成带精确确认文案的合法命令，绑定请求 UUID、代际及预算或清理 UUID。
        var c=command();
        // 断言用传入开关或超时组装被测服务，使每个用例能独立控制执行边界会抛出异常 ApiException。
        assertThatThrownBy(()->service(true).request(new ProductCleanupCommand(c.requestId(),20,c.physicalIndex(),"other-uuid",HASH,"DELETE_INDEX"))).isInstanceOf(ApiException.class);
        // 确认没有发生原子创建任务。
        verify(tasks,never()).create(any(),anyString(),any());}
 // 精确复核候选与确认请求一并传给原子任务创建，并绑定规范哈希。
 @Test void exactConfirmedCandidateIsPassedToAtomicStore(){
        // 执行持久化人工复核原因并保存r，后续核对真实返回字段与当前场景预期。
        var r=review(true);
        // 预设重新审查精确清理来源任务返回 r，使本例进入指定业务状态。
        when(previews.reviewTarget(20)).thenReturn(r);
        // 预设原子创建任务返回 task("PENDING",0)，使本例进入指定业务状态。
        when(tasks.create(any(),anyString(),eq(r))).thenReturn(task("PENDING",0));
        // 断言任务或商品状态（service(true).request(command()).status()）：等于 "PENDING"。
        assertThat(service(true).request(command()).status()).isEqualTo("PENDING");
        // 确认发生原子创建任务。
        verify(tasks).create(eq(command()),matches("[a-f0-9]{64}"),eq(r));}
 // 外部任务视图保留删除尝试计数，但不暴露租约令牌、拥有者或请求哈希。
 @Test void taskViewOmitsPrivateLeaseAndRequestHashes()throws Exception{
        // 构造 value：测试 JSON 编解码器，数据由本用例固定。
        String value=new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules().writeValueAsString(ProductCleanupAdmissionService.view(task("DELETING",1)));
        // 断言value：不包含 "leaseUntil", "requestHash", "previewHash", "token", "owner"。
        assertThat(value).doesNotContain("leaseUntil","requestHash","previewHash","token","owner");
        // 断言value：包含 "reservedDeleteAttempts"。
        assertThat(value).contains("reservedDeleteAttempts");}
}
