// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入 AdminProductIndexCleanupController，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.api.AdminProductIndexCleanupController;
// 引入物理索引清理候选资格复核。
import com.example.smartmall.search.application.ProductIndexCleanupService;
// 引入 ApiException，模拟或核对失败分支的异常语义。
import com.example.smartmall.shared.error.ApiException;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入允许重复键的 HTTP 查询参数，供白名单与重复参数校验。
import org.springframework.util.LinkedMultiValueMap;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;

// 校验清理预览的游标分页白名单，确保非法参数在业务服务前被拒绝。
class AdminProductIndexCleanupControllerTests {
    // 把 service 设为 Mockito 替身，独立控制物理索引清理候选资格复核的返回、故障和调用次数。
    final ProductIndexCleanupService service=mock(ProductIndexCleanupService.class);
    // 用本例的受控依赖组装 controller，测试AdminProductIndexCleanupController的实际实现。
    final AdminProductIndexCleanupController controller=new AdminProductIndexCleanupController(service);
    // 默认分页和规范游标按约定转发，预览结果一律禁止缓存。
    @Test void defaultAndCanonicalPageAreForwardedWithNoStore(){
        // 断言Cache-Control 响应头（controller.preview(new LinkedMultiValueMap<>()).getHeaders().getCacheControl()）：包含 "no-store"。
        assertThat(controller.preview(new LinkedMultiValueMap<>()).getHeaders().getCacheControl()).contains("no-store");
        // 确认发生生成不触发执行的确认预览。
        verify(service).preview(null,10);
        // 构造 q：允许重复键的 HTTP 查询参数，供白名单与重复参数校验，数据由本用例固定。
        var q=new LinkedMultiValueMap<String,String>();
        // 修改测试状态 q.add("cursor","7");，准备下一条断言所需的投影或观测条件。
        q.add("cursor","7");
        // 修改测试状态 q.add("limit","20");，准备下一条断言所需的投影或观测条件。
        q.add("limit","20");
        // 触发生成不触发执行的确认预览，随后用真实返回值或依赖交互核对本用例规则。
        controller.preview(q);
        // 确认发生生成不触发执行的确认预览。
        verify(service).preview(7L,20);}
    // 未知、重复、越界及非规范数字查询参数必须在访问清理服务前失败。
    @Test void unknownDuplicateUnboundedAndNoncanonicalQueriesFailBeforeService(){
        // 遍历 String value:List.of("0","01","21","-1","9223372036854775808","1.0")，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
        for(String value:List.of("0","01","21","-1","9223372036854775808","1.0")){
            // 构造 q：允许重复键的 HTTP 查询参数，供白名单与重复参数校验，数据由本用例固定。
            var q=new LinkedMultiValueMap<String,String>();
            // 修改测试状态 q.add("limit",value);，准备下一条断言所需的投影或观测条件。
            q.add("limit",value);
            // 断言生成不触发执行的确认预览会抛出异常 ApiException。
            assertThatThrownBy(()->controller.preview(q)).isInstanceOf(ApiException.class);}
        // 构造 q：允许重复键的 HTTP 查询参数，供白名单与重复参数校验，数据由本用例固定。
        var q=new LinkedMultiValueMap<String,String>();
        // 修改测试状态 q.add("cursor","1");，准备下一条断言所需的投影或观测条件。
        q.add("cursor","1");
        // 修改测试状态 q.add("cursor","2");，准备下一条断言所需的投影或观测条件。
        q.add("cursor","2");
        // 断言生成不触发执行的确认预览会抛出异常 ApiException。
        assertThatThrownBy(()->controller.preview(q)).isInstanceOf(ApiException.class);
        // 清空调用方持有的可变测试容器，验证查询已防御性复制或复用下一组输入。
        q.clear();
        // 修改测试状态 q.add("namespace","other");，准备下一条断言所需的投影或观测条件。
        q.add("namespace","other");
        // 断言生成不触发执行的确认预览会抛出异常 ApiException。
        assertThatThrownBy(()->controller.preview(q)).isInstanceOf(ApiException.class);
        // 确认 service 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(service);}
}
