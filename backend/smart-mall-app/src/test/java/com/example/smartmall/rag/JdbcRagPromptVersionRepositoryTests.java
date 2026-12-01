// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 Mockito 的 anyString，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.anyString;
// 引入 Mockito 的 eq，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.eq;
// 引入 Mockito 的 mock，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 verify，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.when;

// 引入被测 RAG 协作者或数据模型 RagPromptVersion。
import com.example.smartmall.rag.domain.RagPromptVersion;
// 引入被测 RAG 协作者或数据模型 JdbcRagPromptVersionRepository。
import com.example.smartmall.rag.infrastructure.JdbcRagPromptVersionRepository;
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 JdbcTemplate，供当前测试构造依赖、输入或读取结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 RowMapper，供当前测试构造依赖、输入或读取结果。
import org.springframework.jdbc.core.RowMapper;

// 数据库活动购物提示词的查询约束测试。
class JdbcRagPromptVersionRepositoryTests {

    @Test
    // 验证 JDBC 查询同时限定已启用模板及其活动版本，并正确关联模板编号。
    void readsOnlyEnabledTemplateAndActiveVersion() {
        // 模拟JDBC 查询模拟器，用于捕获活动提示词 SQL 与映射结果，隔离外部调用。
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        // 准备活动购物提示词版本，供仓储返回值比较。
        RagPromptVersion version = new RagPromptVersion(11L, RagPromptVersion.SHOPPING_RAG_TEMPLATE, 2,
                "approved prompt");
        // 准备模拟行为：运行模拟 JDBC 查询并捕获 SQL 约束，不访问真实外部服务。
        when(jdbcTemplate.query(anyString(),
                org.mockito.ArgumentMatchers.<RowMapper<RagPromptVersion>>any(),
                eq(RagPromptVersion.SHOPPING_RAG_TEMPLATE))).thenReturn(List.of(version));
        // 构造字段在当前代码中显式给定的 JdbcRagPromptVersionRepository 测试基准。
        JdbcRagPromptVersionRepository repository = new JdbcRagPromptVersionRepository(jdbcTemplate);

        // 检查查询指定模板唯一可用的活动提示词版本后的结果；接下来的断言核对精确值、顺序或可用性。
        assertThat(repository.findActiveByTemplateCode(RagPromptVersion.SHOPPING_RAG_TEMPLATE))
                // 要求前述实际结果包含原仓储返回实例 version。
                .containsSame(version);
        // 捕获的活动提示词 SQL，用于检查模板启用及版本状态条件。
        var sql = org.mockito.ArgumentCaptor.forClass(String.class);
        // 核对确实运行模拟 JDBC 查询并捕获 SQL 约束，使用断言中给定的所有者、状态和业务参数。
        verify(jdbcTemplate).query(sql.capture(),
                org.mockito.ArgumentMatchers.<RowMapper<RagPromptVersion>>any(),
                eq(RagPromptVersion.SHOPPING_RAG_TEMPLATE));
        // 检查捕获到的实际业务参数应包含 "t.status = 'ENABLED'"。
        assertThat(sql.getValue()).contains("t.status = 'ENABLED'")
                // 要求前述实际结果包含 "v.status = 'ACTIVE'"。
                .contains("v.status = 'ACTIVE'")
                // 要求前述实际结果包含 "v.template_id = t.id"。
                .contains("v.template_id = t.id");
    }
}
