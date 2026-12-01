// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 AssertJ assertThat 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ assertThatThrownBy 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito anyLong 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 Mockito 创建仓储替身的工具。
import static org.mockito.Mockito.mock;
// 引入 Mockito 声明调用不得发生的验证模式。
import static org.mockito.Mockito.never;
// 引入 Mockito 核对依赖调用的工具。
import static org.mockito.Mockito.verify;
// 引入 Mockito 设定模拟依赖返回值的工具。
import static org.mockito.Mockito.when;

// 引入目录应用层CategoryAttributeAdministrationService，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.CategoryAttributeAdministrationService;
// 引入目录领域层CategoryAttributeRepository，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.CategoryAttributeRepository;
// 引入目录领域层ManagedCategoryAttribute，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ManagedCategoryAttribute;
// 引入目录领域层ProductAdministrationRepository，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
// 引入统一业务异常类型。
import com.example.smartmall.shared.error.ApiException;
// 引入业务错误码枚举。
import com.example.smartmall.shared.error.ErrorCode;
// 引入测试登录身份数据。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入可替换的当前登录身份来源。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入构造有序测试集合的接口。
import java.util.List;
// 引入表示模拟查询命中或缺失的类型。
import java.util.Optional;
// 引入构造测试角色与权限集合的接口。
import java.util.Set;
// 引入在回调之间切换授权状态的原子标记。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入标记逐测试初始化方法的注解。
import org.junit.jupiter.api.BeforeEach;
// 引入标记测试方法的注解。
import org.junit.jupiter.api.Test;
// 引入模拟数据库连接不可用的异常。
import org.springframework.dao.DataAccessResourceFailureException;

// 验证分类属性管理查询服务的业务行为、错误边界及返回数据。
class CategoryAttributeAdministrationServiceTests {
    // 创建 CategoryAttributeRepository 的 Mockito 替身，精确控制仓储或身份行为。
    final CategoryAttributeRepository repository = mock(CategoryAttributeRepository.class);
    // 创建 ProductAdministrationRepository 的 Mockito 替身，精确控制仓储或身份行为。
    final ProductAdministrationRepository reads = mock(ProductAdministrationRepository.class);
    // 创建 CurrentPrincipalProvider 的 Mockito 替身，精确控制仓储或身份行为。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 使用可控仓储和身份依赖构造待测服务，直接验证应用层业务逻辑。
    final CategoryAttributeAdministrationService service = new CategoryAttributeAdministrationService(
            repository, reads, principals);
    // 构造 ManagedCategoryAttribute 测试事实，供后续仓储返回或结果比较。
    final ManagedCategoryAttribute row = new ManagedCategoryAttribute(
            22, "ATTR_OK", "Name", "TEXT", null, null, false, false, 0);

    // 为每个测试准备默认登录身份、数据库授权和仓储返回值，个别用例再覆盖异常场景。
    @BeforeEach void setup() {
        // 为“取得当前登录身份”指定本场景需要的返回数据。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        // 将“查询当前数据库中的目录管理授权”的判断结果设为 true。
        when(reads.mayManage(7)).thenReturn(true);
        // 将“检查分类是否存在且未删除”的判断结果设为 true。
        when(repository.existsActiveCategory(11)).thenReturn(true);
        // 为“读取分类属性模板”指定本场景需要的返回数据。
        when(repository.findManagedByCategory(11)).thenReturn(List.of(row));
    }

    // 通过反射验证列表查询方法的事务注解：新事务、读已提交隔离级别和 10 秒超时，并核对是否只读。
    @Test void listUsesShortReadCommittedReadTransaction() throws Exception {
        // 通过反射定位待测业务方法，检查其事务边界声明。
        var transaction = com.example.smartmall.catalog.application.CategoryAttributeAdministrationService.class.getMethod("list", long.class)
                // 从反射得到的方法上读取事务注解，供后续核对事务配置。
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 确认待测方法确实声明了事务注解。
        assertThat(transaction).isNotNull();
        // 核对事务的只读标记符合本用例要求。
        assertThat(transaction.readOnly()).isTrue();
        // 核对事务的传播方式符合本用例要求。
        assertThat(transaction.propagation())
                // 确认每次调用开启独立新事务。
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 核对事务的隔离级别符合本用例要求。
        assertThat(transaction.isolation())
                // 确认读取已提交数据，避免长事务快照影响当前授权复核。
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 核对事务的超时秒数符合本用例要求。
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    // 验证查询发现分类不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void missingCategoryThenCurrentGrantRevocationIsDeniedNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(repository.existsActiveCategory(11)).thenAnswer(i -> { after.set(true); return false; });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.list(11), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“读取分类属性模板”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findManagedByCategory(anyLong());
    }

    // 验证列表数据已查出后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void listThenCurrentGrantRevocationWithholdsRows() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 为“读取分类属性模板”设置回调，在数据读取或写入期间注入状态变化。
        when(repository.findManagedByCategory(11)).thenAnswer(i -> {
            // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
            after.set(true);
            // 返回默认管理记录，触发服务在返回结果前再次检查当前授权。
            return List.of(row);
        });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.list(11), ErrorCode.ACCESS_DENIED);
        // 确认确实执行了“读取分类属性模板”，并核对传入参数。
        verify(repository).findManagedByCategory(11);
    }

    // 验证没有当前登录身份时直接返回未认证错误，不查询或写入业务数据。
    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        // 模拟“取得当前登录身份”没有查到结果。
        when(principals.current()).thenReturn(Optional.empty());
        // 运行本场景操作，预期返回“未认证”。
        expect(() -> service.list(11), ErrorCode.UNAUTHORIZED);
        // 确认没有执行“检查分类是否存在且未删除”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).existsActiveCategory(anyLong());
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
    }

    // 验证当前数据库没有目录管理授权时直接拒绝请求，不读取目录数据。
    @Test void missingGrantIsDeniedBeforeExists() {
        // 将“查询当前数据库中的目录管理授权”的判断结果设为 false。
        when(reads.mayManage(7)).thenReturn(false);
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.list(11), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“检查分类是否存在且未删除”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).existsActiveCategory(anyLong());
    }

    // 模拟权限查询的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    @Test void listAuthorizationDatabaseFailureIsSanitized() {
        // 模拟“查询当前数据库中的目录管理授权”发生数据库异常，检验错误转换和信息脱敏。
        when(reads.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.list(11)).isInstanceOf(ApiException.class)
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL")
                // 核对异常业务错误码为“依赖不可用”。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        // 确认没有执行“读取分类属性模板”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findManagedByCategory(anyLong());
    }

    // 模拟目录数据查询的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    @Test void findDatabaseFailureIsSanitized() {
        // 模拟“读取分类属性模板”发生数据库异常，检验错误转换和信息脱敏。
        when(repository.findManagedByCategory(11)).thenThrow(new DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.list(11)).isInstanceOf(ApiException.class)
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL")
                // 核对异常业务错误码为“依赖不可用”。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
    }

    // 验证查询中途当前用户身份改变时，即使新用户有权限也不得返回原请求结果。
    @Test void identityChangeOnRecheckIsDenied() {
        // 为“读取分类属性模板”设置回调，在数据读取或写入期间注入状态变化。
        when(repository.findManagedByCategory(11)).thenAnswer(i -> {
            // 为“取得当前登录身份”指定本场景需要的返回数据。
            when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8, Set.of(), Set.of())));
            // 将“查询当前数据库中的目录管理授权”的判断结果设为 true。
            when(reads.mayManage(8)).thenReturn(true);
            // 返回默认管理记录，触发服务在返回结果前再次检查当前授权。
            return List.of(row);
        });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.list(11), ErrorCode.ACCESS_DENIED);
        // 确认确实执行了“读取分类属性模板”，并核对传入参数。
        verify(repository).findManagedByCategory(11);
    }

    // 运行传入操作并核对 ApiException 的业务错误码，使各失败场景保持相同断言口径。
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                // 从业务异常中取出错误码，核对后续给出的预期错误。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
