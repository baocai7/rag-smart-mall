// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入 AdminProductRebuildController，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.api.AdminProductRebuildController;
// 引入全量重建及商品范围修复管理服务。
import com.example.smartmall.search.application.ProductRebuildService;
// 引入 ApiException，模拟或核对失败分支的异常语义。
import com.example.smartmall.shared.error.ApiException;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入允许重复键的 HTTP 查询参数，供白名单与重复参数校验。
import org.springframework.util.LinkedMultiValueMap;

// 校验索引重建、发布、取消和历史查询的独立确认及严格参数边界。
class AdminProductRebuildControllerTests {
    // 把 service 设为 Mockito 替身，独立控制全量重建及商品范围修复管理服务的返回、故障和调用次数。
    final ProductRebuildService service=mock(ProductRebuildService.class);
    // 用本例的受控依赖组装 controller，测试AdminProductRebuildController的实际实现。
    final AdminProductRebuildController controller=new AdminProductRebuildController(service);
    // 固定 VALID 的测试输入为 "{\"requestId\":\"00000000-0000-0000-0000-000000000007\",\"expectedActiveGeneration\":1,\"expectedContractFingerprint\":\""+"a".r…，保证边界条件可重复。
    static final String VALID="{\"requestId\":\"00000000-0000-0000-0000-000000000007\",\"expectedActiveGeneration\":1,\"expectedContractFingerprint\":\""+"a".repeat(64)+"\",\"maxProducts\":12,\"maxEmbeddingCalls\":36,\"confirmation\":\"REBUILD\"}";
    // 返回空查询参数集合，表示客户端没有覆盖任何任务范围。
    LinkedMultiValueMap<String,String> empty(){
        // 返回构造允许重复键的 HTTP 查询参数，供白名单与重复参数校验得到的测试数据或业务结果。
        return new LinkedMultiValueMap<>();}
    // 重建请求只接受封闭对象，拒绝重复字段、未知字段、尾随对象及非法 JSON。
    @Test void strictObjectRejectsDuplicatesUnknownFieldsAndTrailingValues(){
        // 断言提交已明确确认的任务会抛出异常 ApiException。
        for(String body:List.of("null","[]","{}",VALID+" {}",VALID.replace("\"maxProducts\":12","\"maxProducts\":12,\"maxProducts\":12"),VALID.replace("\"confirmation\":\"REBUILD\"","\"confirmation\":\"REBUILD\",\"namespace\":\"other\""),"x"))assertThatThrownBy(()->controller.request(empty(),body)).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);}
    // 拒绝数字类型强制转换、溢出预算、非规范 UUID、大小写错误确认和超长正文。
    @Test void coercionOversizeAndNoncanonicalUuidAreRejected(){
        // 断言提交已明确确认的任务会抛出异常 ApiException。
        for(String body:List.of(VALID.replace(":12",":12.0"),VALID.replace(":12",":\"12\""),VALID.replace(":12",":2147483648"),VALID.replace("00000000-0000-0000-0000-000000000007","0-0-0-0-7"),VALID.replace("REBUILD","rebuild")," ".repeat(2049)))assertThatThrownBy(()->controller.request(empty(),body)).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);}
    // 规范重建确认以 HTTP 202 受理，转发明确预算并禁止缓存。
    @Test void canonicalRequestIsAcceptedAndNotCached(){
        // 执行提交已明确确认的任务并保存response，后续核对真实返回字段与当前场景预期。
        var response=controller.request(empty(),VALID);
        // 断言HTTP 状态码的值（response.getStatusCode().value()）：等于 202。
        assertThat(response.getStatusCode().value()).isEqualTo(202);
        // 断言Cache-Control 响应头（response.getHeaders().getCacheControl()）：包含 "no-store"。
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
        // 确认发生提交已明确确认的任务。
        verify(service).request(argThat(c->c.requestId().toString().endsWith("000007")&&c.maxProducts()==12&&c.maxEmbeddingCalls()==36));}
    // 重建预览和提交都不能通过查询参数覆盖命名空间。
    @Test void requestCannotOverrideScopeThroughQuery(){
        // 保存 query：返回空查询参数集合，表示客户端没有覆盖任何任务范围。
        var query=empty();
        // 修改测试状态 query.add("namespace","other");，准备下一条断言所需的投影或观测条件。
        query.add("namespace","other");
        // 断言提交已明确确认的任务会抛出异常 ApiException。
        assertThatThrownBy(()->controller.request(query,VALID)).isInstanceOf(ApiException.class);
        // 断言生成不触发执行的确认预览会抛出异常 ApiException。
        assertThatThrownBy(()->controller.preview(query)).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);}
    // 历史查询使用默认上限或显式有界游标，结果禁止缓存。
    @Test void historyDefaultAndBoundedCursorAreForwarded(){
        // 触发读取有界历史分页，随后用真实返回值或依赖交互核对本用例规则。
        controller.list(empty());
        // 确认发生读取有界历史分页。
        verify(service).list(null,20);
        // 保存 query：返回空查询参数集合，表示客户端没有覆盖任何任务范围。
        var query=empty();
        // 修改测试状态 query.add("cursor","19");，准备下一条断言所需的投影或观测条件。
        query.add("cursor","19");
        // 修改测试状态 query.add("limit","50");，准备下一条断言所需的投影或观测条件。
        query.add("limit","50");
        // 执行读取有界历史分页并保存response，后续核对真实返回字段与当前场景预期。
        var response=controller.list(query);
        // 确认发生读取有界历史分页。
        verify(service).list(19L,50);
        // 断言Cache-Control 响应头（response.getHeaders().getCacheControl()）：包含 "no-store"。
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");}
    // 历史查询拒绝重复、空值、未知和非规范分页参数。
    @Test void historyRejectsDuplicateEmptyUnknownAndNoncanonicalParameters(){
        // 遍历 String value:List.of("","0","01","+1","51","1.0")，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
        for(String value:List.of("","0","01","+1","51","1.0")){
            // 保存 q：返回空查询参数集合，表示客户端没有覆盖任何任务范围。
            var q=empty();
            // 修改测试状态 q.add("limit",value);，准备下一条断言所需的投影或观测条件。
            q.add("limit",value);
            // 断言读取有界历史分页会抛出异常 ApiException。
            assertThatThrownBy(()->controller.list(q)).isInstanceOf(ApiException.class);}
        // 保存 duplicate：返回空查询参数集合，表示客户端没有覆盖任何任务范围。
        var duplicate=empty();
        // 修改测试状态 duplicate.add("limit","1");，准备下一条断言所需的投影或观测条件。
        duplicate.add("limit","1");
        // 修改测试状态 duplicate.add("limit","2");，准备下一条断言所需的投影或观测条件。
        duplicate.add("limit","2");
        // 断言读取有界历史分页会抛出异常 ApiException。
        assertThatThrownBy(()->controller.list(duplicate)).isInstanceOf(ApiException.class);
        // 保存 unknown：返回空查询参数集合，表示客户端没有覆盖任何任务范围。
        var unknown=empty();
        // 修改测试状态 unknown.add("status","READY");，准备下一条断言所需的投影或观测条件。
        unknown.add("status","READY");
        // 断言读取有界历史分页会抛出异常 ApiException。
        assertThatThrownBy(()->controller.list(unknown)).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);}
    // 详情和取消动作都要求规范正整数任务标识。
    @Test void canonicalPositiveIdsRequiredForEveryJobAction(){
        // 遍历 String id:List.of("0","01","-1","+1","9223372036854775808")，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
        for(String id:List.of("0","01","-1","+1","9223372036854775808")){
            // 断言调用 controller.detail(id,empty())会抛出异常 ApiException。
            assertThatThrownBy(()->controller.detail(id,empty())).isInstanceOf(ApiException.class);
            // 断言取消尚未不可逆执行的任务会抛出异常 ApiException。
            assertThatThrownBy(()->controller.cancel(id,empty(),"{\"confirmed\":true}")).isInstanceOf(ApiException.class);}
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);}
    // 取消请求必须是唯一布尔 true 确认，不能用字符串、false 或重复字段替代。
    @Test void cancellationNeedsOneLiteralTrueAndRejectsQuery(){
        // 断言取消尚未不可逆执行的任务会抛出异常 ApiException。
        for(String body:List.of("{}","{\"confirmed\":false}","{\"confirmed\":\"true\"}","{\"confirmed\":true,\"confirmed\":true}"))assertThatThrownBy(()->controller.cancel("1",empty(),body)).isInstanceOf(ApiException.class);
        // 触发取消尚未不可逆执行的任务，随后用真实返回值或依赖交互核对本用例规则。
        controller.cancel("1",empty(),"{\"confirmed\":true}");
        // 确认发生取消尚未不可逆执行的任务。
        verify(service).cancel(1);}
    // 发布必须使用独立 PUBLISH 确认并携带目标代际，不能沿用 REBUILD 确认。
    @Test void publicationIsAnIndependentExactConfirmation(){
        // 固定 body 的测试输入为 "{\"sourceGeneration\":1,\"targetGeneration\":2,\"contractFingerprint\":\""+"a".repeat(64)+"\",\"confirmation\":\"PUBLISH\"}"，保证边界条件可重复。
        String body="{\"sourceGeneration\":1,\"targetGeneration\":2,\"contractFingerprint\":\""+"a".repeat(64)+"\",\"confirmation\":\"PUBLISH\"}";
        // 断言调用 controller.publish("1",empty(),body.replace("PUBLISH","REBUILD"))会抛出异常 ApiException。
        assertThatThrownBy(()->controller.publish("1",empty(),body.replace("PUBLISH","REBUILD"))).isInstanceOf(ApiException.class);
        // 断言HTTP 状态码的值（controller.publish("1",empty(),body).getStatusCode().value()）：等于 202。
        assertThat(controller.publish("1",empty(),body).getStatusCode().value()).isEqualTo(202);
        // 确认发生申请独立确认的全量发布。
        verify(service).requestPublication(eq(1L),argThat(c->c.targetGeneration()==2));}
}
