// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入 AdminProductRepairController，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.api.AdminProductRepairController;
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

// 校验管理员单商品修复请求，防止扩大商品范围或模型调用预算。
class AdminProductRepairControllerTests {
    // 把 service 设为 Mockito 替身，独立控制全量重建及商品范围修复管理服务的返回、故障和调用次数。
    final ProductRebuildService service=mock(ProductRebuildService.class);
    // 用本例的受控依赖组装 controller，测试AdminProductRepairController的实际实现。
    final AdminProductRepairController controller=new AdminProductRepairController(service);
    // 固定 VALID 的测试输入为 "{\"requestId\":\"00000000-0000-0000-0000-000000000007\",\"productId\":\"100\",\"expectedActiveGeneration\":1,\"expectedContractF…，保证边界条件可重复。
    static final String VALID="{\"requestId\":\"00000000-0000-0000-0000-000000000007\",\"productId\":\"100\",\"expectedActiveGeneration\":1,\"expectedContractFingerprint\":\""+"a".repeat(64)+"\",\"maxProducts\":12,\"maxEmbeddingCalls\":3,\"confirmation\":\"REPAIR\"}";
    // 修复请求不得扩大模型预算，也不能强制转换商品 ID、接受重复字段或借用重建确认。
    @Test void strictRepairRejectsModelExpansionCoercionDuplicatesAndChangedConfirmation(){
        // 断言提交已明确确认的任务会抛出异常 ApiException。
        for(String body:List.of(VALID+" {}",VALID.replace("\"100\"","100"),VALID.replace("\"100\"","\"0100\""),VALID.replace("\"maxEmbeddingCalls\":3","\"maxEmbeddingCalls\":5"),VALID.replace("REPAIR","REBUILD"),VALID.replace("\"productId\":\"100\"","\"productId\":\"100\",\"productId\":\"100\"")))
            assertThatThrownBy(()->controller.request(new LinkedMultiValueMap<>(),body)).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);
    }
    // 规范单商品修复返回异步受理，转发目标商品及预算并禁止缓存。
    @Test void canonicalRepairIsAcceptedWithoutCache(){
        // 执行提交已明确确认的任务并保存response，后续核对真实返回字段与当前场景预期。
        var response=controller.request(new LinkedMultiValueMap<>(),VALID);
        // 断言HTTP 状态码的值（response.getStatusCode().value()）：等于 202。
        assertThat(response.getStatusCode().value()).isEqualTo(202);
        // 断言Cache-Control 响应头（response.getHeaders().getCacheControl()）：包含 "no-store"。
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
        // 确认发生提交管理员确认的单商品修复。
        verify(service).requestRepair(argThat(c->c.productId()==100&&c.maxEmbeddingCalls()==3));}
    // 修复预览要求恰好一个规范商品标识，重复或非法商品参数不得访问服务。
    @Test void previewRequiresExactlyOneCanonicalProduct(){
        // 遍历 String value:List.of("0","01","9223372036854775808","")，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
        for(String value:List.of("0","01","9223372036854775808","")){
            // 构造 q：允许重复键的 HTTP 查询参数，供白名单与重复参数校验，数据由本用例固定。
            var q=new LinkedMultiValueMap<String,String>();
            // 修改测试状态 q.add("productId",value);，准备下一条断言所需的投影或观测条件。
            q.add("productId",value);
            // 断言生成不触发执行的确认预览会抛出异常 ApiException。
            assertThatThrownBy(()->controller.preview(q)).isInstanceOf(ApiException.class);}
        // 构造 q：允许重复键的 HTTP 查询参数，供白名单与重复参数校验，数据由本用例固定。
        var q=new LinkedMultiValueMap<String,String>();
        // 修改测试状态 q.add("productId","100");，准备下一条断言所需的投影或观测条件。
        q.add("productId","100");
        // 修改测试状态 q.add("productId","200");，准备下一条断言所需的投影或观测条件。
        q.add("productId","200");
        // 断言生成不触发执行的确认预览会抛出异常 ApiException。
        assertThatThrownBy(()->controller.preview(q)).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);}
}
