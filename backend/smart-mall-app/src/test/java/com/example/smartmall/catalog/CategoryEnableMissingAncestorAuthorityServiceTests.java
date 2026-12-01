// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 AssertJ assertThat 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ assertThatThrownBy 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito anyLong 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 Mockito anyString 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.anyString;
// 引入 Mockito 创建仓储替身的工具。
import static org.mockito.Mockito.mock;
// 引入 Mockito 声明调用不得发生的验证模式。
import static org.mockito.Mockito.never;
// 引入 Mockito 核对依赖调用的工具。
import static org.mockito.Mockito.verify;
// 引入 Mockito verifyNoInteractions 参数匹配或模拟工具。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 Mockito 设定模拟依赖返回值的工具。
import static org.mockito.Mockito.when;

// 引入目录应用层CategoryWriteService，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.CategoryWriteService;
// 引入目录应用层UpdateCategoryStatusCommand，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.UpdateCategoryStatusCommand;
// 引入目录领域层CategoryIdGenerator，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.CategoryIdGenerator;
// 引入目录领域层CategoryRecord，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.CategoryRecord;
// 引入目录领域层CategoryRepository，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.CategoryRepository;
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
// 引入表示模拟查询命中或缺失的类型。
import java.util.Optional;
// 引入构造测试角色与权限集合的接口。
import java.util.Set;
// 引入在回调之间切换授权状态的原子标记。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入在回调之间切换用户 ID 的原子变量。
import java.util.concurrent.atomic.AtomicLong;
// 引入标记测试方法的注解。
import org.junit.jupiter.api.Test;

// 验证启用分类遇到祖先缺失时的权限复核的业务行为、错误边界及返回数据。
class CategoryEnableMissingAncestorAuthorityServiceTests {
    // 构造 UpdateCategoryStatusCommand 输入，固定本场景的业务字段、预期版本及操作人。
    static final UpdateCategoryStatusCommand COMMAND = new UpdateCategoryStatusCommand(true, 1L, 7);
    // 构造 CategoryRecord 测试事实，供后续仓储返回或结果比较。
    static final CategoryRecord CHILD = new CategoryRecord(
            9, 8L, "CHILD", "Child category", 2, "/8/", 0, "DISABLED", 1);
    // 创建 CategoryRepository 的 Mockito 替身，精确控制仓储或身份行为。
    final CategoryRepository repository = mock(CategoryRepository.class);
    // 创建 CategoryIdGenerator 的 Mockito 替身，精确控制仓储或身份行为。
    final CategoryIdGenerator ids = mock(CategoryIdGenerator.class);
    // 创建 ProductAdministrationRepository 的 Mockito 替身，精确控制仓储或身份行为。
    final ProductAdministrationRepository reads = mock(ProductAdministrationRepository.class);
    // 创建 CurrentPrincipalProvider 的 Mockito 替身，精确控制仓储或身份行为。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 使用可控仓储和身份依赖构造待测服务，直接验证应用层业务逻辑。
    final CategoryWriteService service = new CategoryWriteService(repository, ids, reads, principals);

    // 准备用户 7 的登录信息及当前数据库授权，让后续用例单独改变授权或目录数据。
    void actor() {
        // 为“取得当前登录身份”指定本场景需要的返回数据。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("PLATFORM_ADMIN"), Set.of("catalog:manage"))));
        // 将“查询当前数据库中的目录管理授权”的判断结果设为 true。
        when(reads.mayManage(7)).thenReturn(true);
        // 为“锁定并读取待修改记录”指定本场景需要的返回数据。
        when(repository.findForUpdate(9)).thenReturn(Optional.of(CHILD));
    }

    // 运行传入操作并核对 ApiException 的业务错误码，使各失败场景保持相同断言口径。
    void expect(Runnable action, ErrorCode code) {
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 从业务异常中取出错误码，核对后续给出的预期错误。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    // 通过反射验证启用分类方法的事务注解：新事务、读已提交隔离级别和 10 秒超时，并核对是否只读。
    @Test void enableUsesShortReadCommittedWriteTransaction() throws Exception {
        // 通过反射定位待测业务方法，检查其事务边界声明。
        var transaction = com.example.smartmall.catalog.application.CategoryWriteService.class.getMethod("updateStatus", long.class, com.example.smartmall.catalog.application.UpdateCategoryStatusCommand.class)
                // 从反射得到的方法上读取事务注解，供后续核对事务配置。
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 确认待测方法确实声明了事务注解。
        assertThat(transaction).isNotNull();
        // 核对事务的只读标记为 false，确保写入方法可修改数据库。
        assertThat(transaction.readOnly()).isFalse();
        // 核对事务的传播方式符合本用例要求。
        assertThat(transaction.propagation())
                // 确认每次调用开启独立新事务。
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 核对事务的隔离级别符合本用例要求。
        assertThat(transaction.isolation())
                // 确认读取已提交数据，避免长事务快照影响当前授权复核。
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 核对事务的超时秒数符合本用例要求。
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    // 验证没有当前登录身份时直接返回未认证错误，不查询或写入业务数据。
    @Test void missingPrincipalIsUnauthorizedBeforeLookup() {
        // 模拟“取得当前登录身份”没有查到结果。
        when(principals.current()).thenReturn(Optional.empty());
        // 运行本场景操作，预期返回“未认证”。
        expect(() -> service.updateStatus(9, COMMAND), ErrorCode.UNAUTHORIZED);
        // 确认列出的依赖完全未被调用，证明失败在对应业务访问之前发生。
        verifyNoInteractions(repository, ids);
    }

    // 验证身份对象中的角色及权限声明不能替代当前数据库授权，授权被撤销时必须拒绝。
    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant() {
        // 准备用户 7 的登录信息及当前数据库授权，让后续用例单独改变授权或目录数据。
        actor();
        // 将“查询当前数据库中的目录管理授权”的判断结果设为 false。
        when(reads.mayManage(7)).thenReturn(false);
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.updateStatus(9, COMMAND), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
        // 确认没有执行“按预期版本修改启停或商品状态”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }

    // 验证missing Version非法时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void missingVersionIsRejectedBeforeAuthorize() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.updateStatus(9, new UpdateCategoryStatusCommand(true, null, 7)),
                ErrorCode.VALIDATION_FAILED);
        // 确认列出的依赖完全未被调用，证明失败在对应业务访问之前发生。
        verifyNoInteractions(principals, reads, repository, ids);
    }

    // 验证当前身份仍有数据库授权时，缺失的资源或管理详情返回资源不存在。
    @Test void missingAncestorStillGrantedIsNotFound() {
        // 准备用户 7 的登录信息及当前数据库授权，让后续用例单独改变授权或目录数据。
        actor();
        // 模拟“锁定并读取待修改记录”没有查到结果。
        when(repository.findForUpdate(8)).thenReturn(Optional.empty());
        // 运行本场景操作，预期返回“资源不存在”。
        expect(() -> service.updateStatus(9, COMMAND), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认没有执行“按预期版本修改启停或商品状态”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }

    // 验证查询发现祖先分类不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void missingAncestorThenCurrentGrantRevocationIsDeniedNotFound() {
        // 准备用户 7 的登录信息及当前数据库授权，让后续用例单独改变授权或目录数据。
        actor();
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 为“锁定并读取待修改记录”设置回调，在数据读取或写入期间注入状态变化。
        when(repository.findForUpdate(8)).thenAnswer(i -> {
            // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
            after.set(true);
            // 向服务返回未查到数据的仓储结果。
            return Optional.empty();
        });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.updateStatus(9, COMMAND), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“按预期版本修改启停或商品状态”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }

    // 模拟查询缺失数据时登录用户发生改变，验证复核身份不一致后返回访问拒绝。
    @Test void missingAncestorThenIdentityChangeIsDeniedNotFound() {
        // 保存可在查询回调中改变的用户 ID，模拟请求期间身份切换。
        var id = new AtomicLong(7);
        // 为“取得当前登录身份”设置回调，在数据读取或写入期间注入状态变化。
        when(principals.current()).thenAnswer(i -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("PLATFORM_ADMIN"), Set.of("catalog:manage"))));
        // 将“查询当前数据库中的目录管理授权”的判断结果设为 true。
        when(reads.mayManage(anyLong())).thenReturn(true);
        // 为“锁定并读取待修改记录”指定本场景需要的返回数据。
        when(repository.findForUpdate(9)).thenReturn(Optional.of(CHILD));
        // 为“锁定并读取待修改记录”设置回调，在数据读取或写入期间注入状态变化。
        when(repository.findForUpdate(8)).thenAnswer(i -> {
            // 将当前身份从用户 7 切换为用户 8，触发同一请求的身份一致性校验。
            id.set(8);
            // 向服务返回未查到数据的仓储结果。
            return Optional.empty();
        });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.updateStatus(9, COMMAND), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“按预期版本修改启停或商品状态”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }

    // 验证命令中的操作人 ID 与当前登录身份不一致时，在查询或写入业务数据前拒绝请求。
    @Test void actorMismatchIsDeniedBeforeLookup() {
        // 准备用户 7 的登录信息及当前数据库授权，让后续用例单独改变授权或目录数据。
        actor();
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.updateStatus(9, new UpdateCategoryStatusCommand(true, 1L, 8)),
                ErrorCode.ACCESS_DENIED);
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
        // 确认没有执行“按预期版本修改启停或商品状态”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }
}
