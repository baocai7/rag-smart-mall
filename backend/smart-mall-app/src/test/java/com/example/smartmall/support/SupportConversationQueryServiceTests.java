// 声明 com.example.smartmall.support 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.support;

// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.*;
// 静态引入 *，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.*;

// 引入 ApiException，用于项目内模块类型。
import com.example.smartmall.shared.error.ApiException;
// 引入 CurrentPrincipal，用于项目内模块类型。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider，用于项目内模块类型。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 SupportConversationQueryService，用于项目内模块类型。
import com.example.smartmall.support.application.SupportConversationQueryService;
// 引入 SupportConversationPage，用于项目内模块类型。
import com.example.smartmall.support.domain.SupportConversationPage;
// 引入 SupportConversationQuery，用于项目内模块类型。
import com.example.smartmall.support.domain.SupportConversationQuery;
// 引入 SupportConversationRepository，用于项目内模块类型。
import com.example.smartmall.support.domain.SupportConversationRepository;
// 引入 LocalDateTime，用于时间表示与可替换时钟。
import java.time.LocalDateTime;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Optional，用于集合、空值包装或通用工具。
import java.util.Optional;
// 引入 Set，用于集合、空值包装或通用工具。
import java.util.Set;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;

// 验证 SupportConversationQueryService 的实现、边界和失败处理；下方用例给出具体场景。
class SupportConversationQueryServiceTests {
    // 初始化数据访问接口（SupportConversationRepository），保存当前对象需要的状态。
    final SupportConversationRepository repository = mock(SupportConversationRepository.class);
    // 初始化当前身份提供器（CurrentPrincipalProvider），保存当前对象需要的状态。
    final CurrentPrincipalProvider principals = () -> Optional.of(new CurrentPrincipal(959001, Set.of(), Set.of()));
    // 初始化业务服务（SupportConversationQueryService），保存当前对象需要的状态。
    final SupportConversationQueryService service = new SupportConversationQueryService(repository, principals);

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证结构化筛选值规范化，并将未指定布尔筛选保留为 null。
    void normalizesStructuredFiltersAndPreservesUnknownBooleanAsNull() {
        // 配置依赖桩返回指定结果：when(repository.canReadCurrent(959001)).thenReturn(true)。
        when(repository.canReadCurrent(959001)).thenReturn(true);
        // 创建预期值（var），初始化参数见当前表达式。
        var expected = new SupportConversationQuery(LocalDateTime.parse("2026-10-23T00:00:00"),
                // 将 `null, "KNOWLEDGE", "NEGATIVE", true, false, "CLOSED", 2, 10)` 作为当前调用的后续参数传入。
                null, "KNOWLEDGE", "NEGATIVE", true, false, "CLOSED", 2, 10);
        // 创建页码（var），初始化参数见当前表达式。
        var page = new SupportConversationPage(List.of(), 0, 2, 10);
        // 配置依赖桩返回指定结果：when(repository.findPage(expected)).thenReturn(page)。
        when(repository.findPage(expected)).thenReturn(page);
        // 开始校验实际结果 service.list("2026-10-23T00:00:00", null, " knowledge ", "negative", "TRUE", "false", "closed", "2"…，后续链式断言给出期望。
        assertThat(service.list("2026-10-23T00:00:00", null, " knowledge ", "negative", "TRUE", "false", "closed", "2", "10")).isEqualTo(page);
        // 通过 `service.list(null, null, null, null, null, null, null, null, null)` 完成当前依赖调用或数据转换。
        service.list(null, null, null, null, null, null, null, null, null);
        // 核对模拟依赖的调用及次数：verify(repository).findPage(new SupportConversationQuery(null, null, null, null, null, null, null, 1, 20))。
        verify(repository).findPage(new SupportConversationQuery(null, null, null, null, null, null, null, 1, 20));
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证非法布尔或枚举筛选在数据库访问前被拒绝。
    void rejectsInvalidBooleanAndEnumsBeforeReadingDatabase() {
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> service.list(null,null,null,null,"0",null,null,null,null)).isInstanceOf(ApiException.class);
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> service.list(null,null,"' OR 1=1",null,null,null,null,null,null)).isInstanceOf(ApiException.class);
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> service.list(null,null,null,"NONE",null,null,null,null,null)).isInstanceOf(ApiException.class);
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> service.list(null,null,null,null,null,null,"DELETED",null,null)).isInstanceOf(ApiException.class);
        // 断言相关依赖完全没有被调用，确认前置拒绝阻止了后续操作。
        verifyNoInteractions(repository);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证无效时间范围及越界分页参数在数据库访问前被拒绝。
    void rejectsInvalidRangesAndUnboundedPaginationBeforeReadingDatabase() {
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> service.list("2026-10-24T00:00:00","2026-10-23T00:00:00",null,null,null,null,null,null,null)).isInstanceOf(ApiException.class);
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> service.list("invalid",null,null,null,null,null,null,null,null)).isInstanceOf(ApiException.class);
        // 逐个处理 `List.of("0", "10001", "999999999999999999999")` 中的 页码。
        for (String page : List.of("0", "10001", "999999999999999999999")) {
            // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
            assertThatThrownBy(() -> service.list(null,null,null,null,null,null,null,page,null)).isInstanceOf(ApiException.class);
        }
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> service.list(null,null,null,null,null,null,null,null,"101")).isInstanceOf(ApiException.class);
        // 断言相关依赖完全没有被调用，确认前置拒绝阻止了后续操作。
        verifyNoInteractions(repository);
    }
}
