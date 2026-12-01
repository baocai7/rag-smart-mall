// 文件管理模块：模块边界。
package com.example.smartmall.file;
// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 AdminOwnedFailedMediaController：提供当前用户失败商品媒体的有限分页列表，拒绝扩展查询范围。
import com.example.smartmall.file.api.AdminOwnedFailedMediaController;
// 引入 OwnedFailedMediaQueryService：分页列出当前用户在配置桶中创建的失败商品媒体，仅返回有限文件元数据。
import com.example.smartmall.file.application.OwnedFailedMediaQueryService;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 LinkedMultiValueMap：LinkedMultiValueMap 提供的类型或方法支持。
import org.springframework.util.LinkedMultiValueMap;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 验证AdminOwnedFailedMediaController的正常路径、边界与失败保护。
class AdminOwnedFailedMediaControllerTests {
    // 创建 service 的模拟依赖，用于限定外部交互和故障。
    final OwnedFailedMediaQueryService service=mock(OwnedFailedMediaQueryService.class);
    // 建立 controller（controller）：AdminOwnedFailedMediaController 数据。
    final AdminOwnedFailedMediaController controller=new AdminOwnedFailedMediaController(service);
    // 测试 defaultPageIsBoundedAndNoStore：敏感操作响应设置禁止缓存。
    @Test void defaultPageIsBoundedAndNoStore(){
        // 模拟 按已校验的范围和分页边界返回业务列表；本场景返回 固定样本或只读集合。
        when(service.list(1,10)).thenReturn(new OwnedFailedMediaQueryService.Page(1,10,0,List.of()));
        // 建立 response（response）：按已校验的范围和分页边界返回业务列表。
        var response=controller.list(new LinkedMultiValueMap<>());
        // 检查response.getHeaders().getCacheControl()，下方断言限定预期状态或数据。
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
        // 确认发生预期调用：按已校验的范围和分页边界返回业务列表。
        verify(service).list(1,10);
    }
    // 验证失败媒体列表不能接受任意用户或存储范围参数。
    @Test void arbitraryScopeCannotBeSelected(){
        // 逐项处理String 数据，当前项为 name（待校验名称）。
        for(String name:new String[]{"creatorId","userId","bucket","status","role"}){
            // 建立 q（原始查询参数）：LinkedMultiValueMap 数据。
            var q=new LinkedMultiValueMap<String,String>();
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            q.add(name,"x");
            // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
            assertThatThrownBy(()->controller.list(q)).isInstanceOf(ApiException.class);
        }
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 测试 duplicateEmptyNonCanonicalAndOverLimitAreRejected：不满足约束的输入或状态被拒绝。
    @Test void duplicateEmptyNonCanonicalAndOverLimitAreRejected(){
        // 逐项处理String 数据，当前项为 value（待校验值）。
        for(String value:new String[]{"","0","01","-1","201","1.0"," 1"}){
            // 建立 q（原始查询参数）：LinkedMultiValueMap 数据。
            var q=new LinkedMultiValueMap<String,String>();
            // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
            q.add("page",value);
            // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
            assertThatThrownBy(()->controller.list(q)).isInstanceOf(ApiException.class);
        }
        // 建立 q（原始查询参数）：LinkedMultiValueMap 数据。
        var q=new LinkedMultiValueMap<String,String>();
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        q.add("size","51");
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->controller.list(q)).isInstanceOf(ApiException.class);
        // 使用 原始查询参数 的 set 处理当前参数，结果用于本段业务约束校验。
        q.set("size","1");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        q.add("size","1");
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->controller.list(q)).isInstanceOf(ApiException.class);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 验证合法最大页码与条数按原值传给服务，不被扩大。
    @Test void maximumExplicitBoundsAreForwarded(){
        // 建立 q（原始查询参数）：LinkedMultiValueMap 数据。
        var q=new LinkedMultiValueMap<String,String>();
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        q.add("page","200");
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        q.add("size","50");
        // 模拟 按已校验的范围和分页边界返回业务列表；本场景返回 固定样本或只读集合。
        when(service.list(200,50)).thenReturn(new OwnedFailedMediaQueryService.Page(200,50,0,List.of()));
        // 按已校验的范围和分页边界返回业务列表。
        controller.list(q);
        // 确认发生预期调用：按已校验的范围和分页边界返回业务列表。
        verify(service).list(200,50);
    }
}
