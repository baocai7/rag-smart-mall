// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入 AdminProductIndexDiagnosticController，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.api.AdminProductIndexDiagnosticController;
// 引入数据库与 ES 文档一致性诊断服务。
import com.example.smartmall.search.application.ProductIndexDiagnosticService;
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

// 校验商品索引诊断的规范 ID、固定查询范围与禁止缓存的响应。
class AdminProductIndexDiagnosticControllerTests {
    // 把 service 设为 Mockito 替身，独立控制数据库与 ES 文档一致性诊断服务的返回、故障和调用次数。
    final ProductIndexDiagnosticService service=mock(ProductIndexDiagnosticService.class);
    // 用本例的受控依赖组装 controller，测试AdminProductIndexDiagnosticController的实际实现。
    final AdminProductIndexDiagnosticController controller=new AdminProductIndexDiagnosticController(service);
    // 对多组边界输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"0","01","+1","-1"," 1","1.0","9223372036854775808","abc"})
    // 拒绝零、符号、空格、前导零、非整数和溢出的商品标识。
    void rejectsNoncanonicalIdentity(String id) {
        // 断言实时回读索引商品版本元数据会抛出异常 ApiException。
        assertThatThrownBy(()->controller.read(id,new LinkedMultiValueMap<>())).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);
    }
    // 拒绝 namespace 等客户端范围覆盖，诊断范围只能来自部署配置。
    @Test void rejectsAllScopeOverrides() {
        // 构造 query：允许重复键的 HTTP 查询参数，供白名单与重复参数校验，数据由本用例固定。
        var query=new LinkedMultiValueMap<String,String>();
        // 修改测试状态 query.add("namespace","other");，准备下一条断言所需的投影或观测条件。
        query.add("namespace","other");
        // 断言实时回读索引商品版本元数据会抛出异常 ApiException。
        assertThatThrownBy(()->controller.read("12",query)).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);
    }
    // 成功诊断返回 HTTP 200 和 no-store，并把规范商品 ID 转成 long 传给服务。
    @Test void successfulResponseCannotBeCached() {
        // 执行实时回读索引商品版本元数据并保存response，后续核对真实返回字段与当前场景预期。
        var response=controller.read("12",new LinkedMultiValueMap<>());
        // 断言HTTP 状态码的值（response.getStatusCode().value()）：等于 200。
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        // 断言Cache-Control 响应头（response.getHeaders().getCacheControl()）：等于 "no-store"。
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        // 确认发生实时回读索引商品版本元数据。
        verify(service).read(12);
    }
}
