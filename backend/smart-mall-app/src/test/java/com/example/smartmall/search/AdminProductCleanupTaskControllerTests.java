// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;
// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入 AdminProductCleanupTaskController，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.api.AdminProductCleanupTaskController;
// 引入精确清理候选任务准入服务。
import com.example.smartmall.search.application.ProductCleanupAdmissionService;
// 引入 ApiException，模拟或核对失败分支的异常语义。
import com.example.smartmall.shared.error.ApiException;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入允许重复键的 HTTP 查询参数，供白名单与重复参数校验。
import org.springframework.util.LinkedMultiValueMap;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 校验索引清理任务的严格请求格式、独立确认语义和禁止缓存的响应头。
class AdminProductCleanupTaskControllerTests{
 // 把 service 设为 Mockito 替身，独立控制精确清理候选任务准入服务的返回、故障和调用次数。
 final ProductCleanupAdmissionService service=mock(ProductCleanupAdmissionService.class);
    // 把 reconciliation 设为 Mockito 替身，独立控制原索引缺失的人工核对服务的返回、故障和调用次数。
    final com.example.smartmall.search.application.ProductCleanupReconciliationService reconciliation=mock(com.example.smartmall.search.application.ProductCleanupReconciliationService.class);
    // 用本例的受控依赖组装 controller，测试AdminProductCleanupTaskController的实际实现。
    final AdminProductCleanupTaskController controller=new AdminProductCleanupTaskController(service,reconciliation);
 // 固定 body 的测试输入为 "{\"requestId\":\"00000000-0000-0000-0000-000000000001\",\"sourceJobId\":\"20\",\"physicalIndex\":\"cleanup-test_product_v2\",\"i…，保证边界条件可重复。
 final String body="{\"requestId\":\"00000000-0000-0000-0000-000000000001\",\"sourceJobId\":\"20\",\"physicalIndex\":\"cleanup-test_product_v2\",\"indexUuid\":\"uuid-2\",\"candidateFingerprint\":\""+"a".repeat(64)+"\",\"confirmation\":\"DELETE_INDEX\"}";
 // 清理确认必须是唯一完整 JSON 对象，字段类型、物理索引名和 DELETE_INDEX 文案均须精确匹配。
 @Test void onlyExactClosedCanonicalConfirmationIsAccepted(){
        // 断言提交已明确确认的任务会抛出异常 ApiException。
        for(String input:List.of(body+" {}",body.replace("DELETE_INDEX","DELETE"),body.replace("\"20\"","20"),body.replace("_v2","_*"),body.replace("\"confirmation\":\"DELETE_INDEX\"","\"confirmation\":\"DELETE_INDEX\",\"confirmation\":\"DELETE_INDEX\"")))assertThatThrownBy(()->controller.request(new LinkedMultiValueMap<>(),input)).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);}
 // 合法清理请求转为异步受理响应，保持精确来源任务与 UUID，并禁止缓存。
 @Test void exactRequestReturns202NoStore(){
        // 执行提交已明确确认的任务并保存r，后续核对真实返回字段与当前场景预期。
        var r=controller.request(new LinkedMultiValueMap<>(),body);
        // 断言HTTP 状态码的值（r.getStatusCode().value()）：等于 202。
        assertThat(r.getStatusCode().value()).isEqualTo(202);
        // 断言Cache-Control 响应头（r.getHeaders().getCacheControl()）：包含 "no-store"。
        assertThat(r.getHeaders().getCacheControl()).contains("no-store");
        // 确认发生提交已明确确认的任务。
        verify(service).request(argThat(c->c.sourceJobId()==20&&c.indexUuid().equals("uuid-2")));}
 // 取消必须显式 confirmed=true，恢复请求不能借确认字段更改已保存的清理范围。
 @Test void cancelRequiresOneTrueAndResumeHasNoScopeOverrides(){
        // 断言取消尚未不可逆执行的任务会抛出异常 ApiException。
        assertThatThrownBy(()->controller.cancel("100",new LinkedMultiValueMap<>(),"{\"confirmed\":false}")).isInstanceOf(ApiException.class);
        // 断言重新授权并恢复清理任务会抛出异常 ApiException。
        assertThatThrownBy(()->controller.resume("100",new LinkedMultiValueMap<>(),"{\"confirmation\":\"DELETE_INDEX\"}")).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);}
 // 生成原索引缺失的精确确认 JSON，其中观测 UUID 显式为 null。
 String observation(){
        // 返回调用 "{\"physicalIndex\":\"cleanup-test_product_v2\",\"indexUuid\":\"uuid-2\",\"observedIndexU…得到的测试数据或业务结果。
        return "{\"physicalIndex\":\"cleanup-test_product_v2\",\"indexUuid\":\"uuid-2\",\"observedIndexUuid\":null,\"observationFingerprint\":\""+"a".repeat(64)+"\",\"confirmation\":\"CONFIRM_ORIGINAL_ABSENT\"}";}
 // 原索引缺失时允许显式 null 观测 UUID，将其原样交给核对服务并禁止缓存。
 @Test void explicitNullObservationIsAcceptedAndNotCached(){
        // 执行凭一致观测证明完成原索引缺失核对并保存r，后续核对真实返回字段与当前场景预期。
        var r=controller.reconcile("100",new LinkedMultiValueMap<>(),observation());
        // 断言HTTP 状态码的值（r.getStatusCode().value()）：等于 200。
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        // 断言Cache-Control 响应头（r.getHeaders().getCacheControl()）：包含 "no-store"。
        assertThat(r.getHeaders().getCacheControl()).contains("no-store");
        // 确认发生复核快照或确认写入结果。
        verify(reconciliation).confirm(eq(100L),argThat(c->c.observedIndexUuid()==null));}
 // 原索引缺失确认不能混用删除意图，也不能容忍错误类型、重复字段或尾随 JSON。
 @Test void absenceConfirmationRejectsDeletionIntentUnknownTypesAndDuplicates(){
        // 断言凭一致观测证明完成原索引缺失核对会抛出异常 ApiException。
        for(String input:List.of(observation().replace("CONFIRM_ORIGINAL_ABSENT","DELETE_INDEX"),observation().replace("\"observedIndexUuid\":null","\"observedIndexUuid\":4"),observation().replace("\"observedIndexUuid\":null","\"observedIndexUuid\":null,\"observedIndexUuid\":null"),observation()+" {}"))assertThatThrownBy(()->controller.reconcile("100",new LinkedMultiValueMap<>(),input)).isInstanceOf(ApiException.class);
        // 确认 reconciliation 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(reconciliation);}
 // 观测预览拒绝范围覆盖参数和带前导零的任务 ID。
 @Test void observationPreviewRejectsScopeQueryAndNoncanonicalTask(){
        // 构造 q：允许重复键的 HTTP 查询参数，供白名单与重复参数校验，数据由本用例固定。
        var q=new LinkedMultiValueMap<String,String>();
        // 修改测试状态 q.add("namespace","other");，准备下一条断言所需的投影或观测条件。
        q.add("namespace","other");
        // 断言生成原索引缺失观测预览会抛出异常 ApiException。
        assertThatThrownBy(()->controller.reconciliationPreview("100",q)).isInstanceOf(ApiException.class);
        // 断言生成原索引缺失观测预览会抛出异常 ApiException。
        assertThatThrownBy(()->controller.reconciliationPreview("0100",new LinkedMultiValueMap<>())).isInstanceOf(ApiException.class);
        // 确认 reconciliation 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(reconciliation);}

}
