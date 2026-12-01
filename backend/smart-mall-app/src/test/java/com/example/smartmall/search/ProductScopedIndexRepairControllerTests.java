// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入 ProductScopedIndexRepairController，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.api.ProductScopedIndexRepairController;
// 引入全量重建及商品范围修复管理服务。
import com.example.smartmall.search.application.ProductRebuildService;
// 引入 ApiException，模拟或核对失败分支的异常语义。
import com.example.smartmall.shared.error.ApiException;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入 JUnit 的 ParameterizedTest，用于注册测试或表达预期结果。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 JUnit 的 ValueSource，用于注册测试或表达预期结果。
import org.junit.jupiter.params.provider.ValueSource;
// 引入允许重复键的 HTTP 查询参数，供白名单与重复参数校验。
import org.springframework.util.LinkedMultiValueMap;

// 校验商品范围修复以路径身份为准，使用独立发布确认且拒绝范围覆盖。
class ProductScopedIndexRepairControllerTests {
    // 把 service 设为 Mockito 替身，独立控制全量重建及商品范围修复管理服务的返回、故障和调用次数。
    final ProductRebuildService service=mock(ProductRebuildService.class);
    // 用本例的受控依赖组装 controller，测试ProductScopedIndexRepairController的实际实现。
    final ProductScopedIndexRepairController controller=new ProductScopedIndexRepairController(service);
    // 固定 request 的测试输入为 "{\"requestId\":\"00000000-0000-0000-0000-000000000007\",\"expectedActiveGeneration\":1,\"expectedContractFingerprint\":\""+"a".r…，保证边界条件可重复。
    final String request="{\"requestId\":\"00000000-0000-0000-0000-000000000007\",\"expectedActiveGeneration\":1,\"expectedContractFingerprint\":\""+"a".repeat(64)+"\",\"maxProducts\":10,\"maxEmbeddingCalls\":1,\"confirmation\":\"REPAIR\"}";
    // 固定 publication 的测试输入为 "{\"sourceGeneration\":1,\"targetGeneration\":2,\"contractFingerprint\":\""+"a".repeat(64)+"\",\"confirmation\":\"PUBLISH_REPAIR\…，保证边界条件可重复。
    final String publication="{\"sourceGeneration\":1,\"targetGeneration\":2,\"contractFingerprint\":\""+"a".repeat(64)+"\",\"confirmation\":\"PUBLISH_REPAIR\"}";
    // 对多组边界输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"0","01","+1","-1"," 1","1.0","9223372036854775808"})
    // 路径商品标识必须是规范正整数，非法值不能到达业务服务。
    void canonicalPathProductIsRequired(String product){
        // 断言提交已明确确认的任务会抛出异常 ApiException。
        assertThatThrownBy(()->controller.request(product,new LinkedMultiValueMap<>(),request)).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);
    }
    // 修复目标只能来自路径商品 ID，预算准确转发且受理响应禁止缓存。
    @Test void pathProductIsTheOnlyRepairTargetAndResponseIsNoStore(){
        // 执行提交已明确确认的任务并保存response，后续核对真实返回字段与当前场景预期。
        var response=controller.request("100",new LinkedMultiValueMap<>(),request);
        // 断言HTTP 状态码的值（response.getStatusCode().value()）：等于 202。
        assertThat(response.getStatusCode().value()).isEqualTo(202);
        // 断言Cache-Control 响应头（response.getHeaders().getCacheControl()）：等于 "no-store"。
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        // 确认发生提交运营者商品范围修复。
        verify(service).requestScopedRepair(argThat(c->c.productId()==100&&c.maxEmbeddingCalls()==1&&c.maxProducts()==10));
    }
    // 请求正文不能覆盖路径商品或部署命名空间。
    @Test void bodyCannotOverrideProductOrNamespace(){
        // 遍历 String field:new String[]{"productId"; "namespace"}，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
        for(String field:new String[]{"productId","namespace"}){
            // 保存 body：String，来自调用 request.substring(0,request.length()-1)+",\""+field+"\":\"101\"}"。
            String body=request.substring(0,request.length()-1)+",\""+field+"\":\"101\"}";
            // 断言提交已明确确认的任务会抛出异常 ApiException。
            assertThatThrownBy(()->controller.request("100",new LinkedMultiValueMap<>(),body)).isInstanceOf(ApiException.class);
        }
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);
    }
    // 拒绝重复确认、尾随对象、字符串预算和超限预算。
    @Test void duplicateTrailingAndWrongTypedBudgetAreRejected(){
        // 断言提交已明确确认的任务会抛出异常 ApiException。
        for(String body:new String[]{request.replace("\"REPAIR\"","\"REPAIR\",\"confirmation\":\"REPAIR\""),request+" {}",
                request.replace("\"maxEmbeddingCalls\":1","\"maxEmbeddingCalls\":\"1\""),request.replace("\"maxEmbeddingCalls\":1","\"maxEmbeddingCalls\":5")})
            assertThatThrownBy(()->controller.request("100",new LinkedMultiValueMap<>(),body)).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);
    }
    // 商品修复发布必须使用 PUBLISH_REPAIR，不能借用全量发布确认。
    @Test void genericFullPublicationConfirmationCannotBeUsedHere(){
        // 断言构造允许重复键的 HTTP 查询参数，供白名单与重复参数校验会抛出异常 ApiException。
        assertThatThrownBy(()->controller.publish("100","10",new LinkedMultiValueMap<>(),publication.replace("PUBLISH_REPAIR","PUBLISH"))).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);
    }
    // 发布与取消同时保留路径中的商品 ID 和任务 ID。
    @Test void exactRepairPublicationAndCancellationKeepBothPathIdentities(){
        // 断言HTTP 状态码的值（controller.publish("100","10",new LinkedMultiValueMap<>(),publication).getStatusCode().value()）：等于 202。
        assertThat(controller.publish("100","10",new LinkedMultiValueMap<>(),publication).getStatusCode().value()).isEqualTo(202);
        // 确认发生申请独立确认的当前商品修复发布。
        verify(service).requestRepairPublication(eq(100L),eq(10L),argThat(c->c.sourceGeneration()==1&&c.targetGeneration()==2));
        // 断言HTTP 状态码的值（controller.cancel("100","10",new LinkedMultiValueMap<>(),"{\"confirmed\":true}").getStatusCode…）：等于 200。
        assertThat(controller.cancel("100","10",new LinkedMultiValueMap<>(),"{\"confirmed\":true}").getStatusCode().value()).isEqualTo(200);
        // 确认发生只取消当前商品的修复任务。
        verify(service).cancelRepair(100,10);
    }
    // 取消只接受唯一布尔 true，不允许未知范围字段。
    @Test void cancellationMustBeExplicitAndClosed(){
        // 断言取消尚未不可逆执行的任务会抛出异常 ApiException。
        for(String body:new String[]{"{}","{\"confirmed\":false}","{\"confirmed\":\"true\"}","{\"confirmed\":true,\"productId\":\"101\"}"})
            assertThatThrownBy(()->controller.cancel("100","10",new LinkedMultiValueMap<>(),body)).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);
    }
    // 商品修复历史只接受有界游标分页，拒绝重复或额外范围参数。
    @Test void historyIsKeysetBoundedAndRejectsDuplicateOrUnknownFilters(){
        // 构造 query：允许重复键的 HTTP 查询参数，供白名单与重复参数校验，数据由本用例固定。
        var query=new LinkedMultiValueMap<String,String>();
        // 修改测试状态 query.add("cursor","10");，准备下一条断言所需的投影或观测条件。
        query.add("cursor","10");
        // 修改测试状态 query.add("limit","20");，准备下一条断言所需的投影或观测条件。
        query.add("limit","20");
        // 触发读取有界历史分页，随后用真实返回值或依赖交互核对本用例规则。
        controller.list("100",query);
        // 确认发生仅读取指定商品的修复历史。
        verify(service).listRepairs(100,10L,20);
        // 修改测试状态 query.add("limit","1");，准备下一条断言所需的投影或观测条件。
        query.add("limit","1");
        // 断言读取有界历史分页会抛出异常 ApiException。
        assertThatThrownBy(()->controller.list("100",query)).isInstanceOf(ApiException.class);
        // 构造 extra：允许重复键的 HTTP 查询参数，供白名单与重复参数校验，数据由本用例固定。
        var extra=new LinkedMultiValueMap<String,String>();
        // 修改测试状态 extra.add("productId","101");，准备下一条断言所需的投影或观测条件。
        extra.add("productId","101");
        // 断言读取有界历史分页会抛出异常 ApiException。
        assertThatThrownBy(()->controller.list("100",extra)).isInstanceOf(ApiException.class);
    }
    // 详情和预览不能用查询参数更改代际或商品范围。
    @Test void detailAndPreviewCannotReceiveQueryScope(){
        // 构造 query：允许重复键的 HTTP 查询参数，供白名单与重复参数校验，数据由本用例固定。
        var query=new LinkedMultiValueMap<String,String>();
        // 修改测试状态 query.add("generation","99");，准备下一条断言所需的投影或观测条件。
        query.add("generation","99");
        // 断言生成不触发执行的确认预览会抛出异常 ApiException。
        assertThatThrownBy(()->controller.preview("100",query)).isInstanceOf(ApiException.class);
        // 断言调用 controller.detail("100","10",query)会抛出异常 ApiException。
        assertThatThrownBy(()->controller.detail("100","10",query)).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);
    }
}
