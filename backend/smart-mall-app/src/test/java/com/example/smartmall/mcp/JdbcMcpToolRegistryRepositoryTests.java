// 声明 com.example.smartmall.mcp 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.mcp;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;
// 静态引入 anyString，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.ArgumentMatchers.anyString;
// 静态引入 eq，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.ArgumentMatchers.eq;
// 静态引入 mock，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.mock;
// 静态引入 verify，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.verify;
// 静态引入 when，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.when;

// 引入 McpToolRegistryEntry，用于项目内模块类型。
import com.example.smartmall.mcp.domain.McpToolRegistryEntry;
// 引入 JdbcMcpToolRegistryRepository，用于项目内模块类型。
import com.example.smartmall.mcp.infrastructure.JdbcMcpToolRegistryRepository;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 ArgumentCaptor，用于模拟依赖与调用验证。
import org.mockito.ArgumentCaptor;
// 引入 JdbcTemplate，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 RowMapper，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.RowMapper;

// 验证 JdbcMcpToolRegistryRepository 的实现、边界和失败处理；下方用例给出具体场景。
class JdbcMcpToolRegistryRepositoryTests {
    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证工具查询只返回启用工具及有效版本，并应用角色筛选。
    void readsEnabledToolsAndOnlyActiveVersionsWithRoleFilter() {
        // 创建数据库查询模板的模拟依赖，供测试控制返回值和检查调用。
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        // 执行参数化数据库读取，将结果交给当前行映射或目标类型处理。
        when(jdbc.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<McpToolRegistryEntry>>any(),
                // 配置依赖桩返回指定结果：eq("CUSTOMER"), eq("CUSTOMER"))).thenReturn(List.of())。
                eq("CUSTOMER"), eq("CUSTOMER"))).thenReturn(List.of());
        // 创建数据访问接口（JdbcMcpToolRegistryRepository），初始化参数见当前表达式。
        JdbcMcpToolRegistryRepository repository = new JdbcMcpToolRegistryRepository(jdbc);

        // 开始校验实际结果 repository.findActive("CUSTOMER")).isEmpty()，后续链式断言给出期望。
        assertThat(repository.findActive("CUSTOMER")).isEmpty();

        // 计算SQL文本（ArgumentCaptor<String>）：`ArgumentCaptor.forClass(String.class)`。
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        // 核对模拟依赖的调用及次数：verify(jdbc).query(sql.capture(), org.mockito.ArgumentMatchers.<RowMapper<McpToolRegistryEntry>>any(),。
        verify(jdbc).query(sql.capture(), org.mockito.ArgumentMatchers.<RowMapper<McpToolRegistryEntry>>any(),
                // 通过 `eq("CUSTOMER"), eq("CUSTOMER"))` 完成当前依赖调用或数据转换。
                eq("CUSTOMER"), eq("CUSTOMER"));
        // 开始校验实际结果 sql.getValue()).contains("t.status = 'ENABLED'")，后续链式断言给出期望。
        assertThat(sql.getValue()).contains("t.status = 'ENABLED'")
                // 断言结果包含指定内容：.contains("v.status = 'ACTIVE'")。
                .contains("v.status = 'ACTIVE'")
                // 断言结果包含指定内容：.contains("ai_mcp_tool_role")。
                .contains("ai_mcp_tool_role")
                // 断言结果包含指定内容：.contains("r.role_code = ?")。
                .contains("r.role_code = ?")
                // 断言结果包含指定内容：.contains("ORDER BY t.tool_code")。
                .contains("ORDER BY t.tool_code");
    }
}
