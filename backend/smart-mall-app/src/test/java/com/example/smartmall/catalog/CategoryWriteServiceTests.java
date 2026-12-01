// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 AssertJ assertThat 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ assertThatThrownBy 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito anyInt 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.anyInt;
// 引入 Mockito anyLong 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 Mockito anyString 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.anyString;
// 引入 Mockito nullable 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.nullable;
// 引入 Mockito 为依赖调用设置回调的工具。
import static org.mockito.Mockito.doAnswer;
// 引入 Mockito 创建仓储替身的工具。
import static org.mockito.Mockito.mock;
// 引入 Mockito 声明调用不得发生的验证模式。
import static org.mockito.Mockito.never;
// 引入 Mockito 核对依赖调用的工具。
import static org.mockito.Mockito.verify;
// 引入 Mockito 设定模拟依赖返回值的工具。
import static org.mockito.Mockito.when;

// 引入目录应用层CategoryWriteService，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.CategoryWriteService;
// 引入目录应用层CreateCategoryCommand，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.CreateCategoryCommand;
// 引入目录应用层UpdateCategoryCommand，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.UpdateCategoryCommand;
// 引入目录应用层UpdateCategoryStatusCommand，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.UpdateCategoryStatusCommand;
// 引入目录领域层CategoryIdGenerator，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.CategoryIdGenerator;
// 引入目录领域层CategoryRecord，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.CategoryRecord;
// 引入目录领域层CategoryRepository，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.CategoryRepository;
// 引入目录领域层ManagedCategory，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ManagedCategory;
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

// 验证分类写入服务的业务行为、错误边界及返回数据。
class CategoryWriteServiceTests {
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
    // 构造 UpdateCategoryCommand 输入，固定本场景的业务字段、预期版本及操作人。
    final UpdateCategoryCommand command = new UpdateCategoryCommand(
            "Updated category", false, null, null, 1L, 7);
    // 构造 CreateCategoryCommand 输入，固定本场景的业务字段、预期版本及操作人。
    final CreateCategoryCommand createCommand = new CreateCategoryCommand("CAT_OK", "Created category", null, 0, 7);
    // 构造 UpdateCategoryStatusCommand 输入，固定本场景的业务字段、预期版本及操作人。
    final UpdateCategoryStatusCommand statusCommand = new UpdateCategoryStatusCommand(false, 1L, 7);
    // 构造 CategoryRecord 测试事实，供后续仓储返回或结果比较。
    final CategoryRecord current = new CategoryRecord(9, null, "CODE", "Old category", 1, "/", 1, "ENABLED", 1);
    // 构造 CategoryRecord 测试事实，供后续仓储返回或结果比较。
    final CategoryRecord disabled = new CategoryRecord(9, null, "CODE", "Old category", 1, "/", 1, "DISABLED", 1);
    // 构造 ManagedCategory 测试事实，供后续仓储返回或结果比较。
    final ManagedCategory managed = new ManagedCategory(9, null, "CODE", "Updated category", 1, 1, true, 0, 2);
    // 构造 ManagedCategory 测试事实，供后续仓储返回或结果比较。
    final ManagedCategory created = new ManagedCategory(99, null, "CAT_OK", "Created category", 1, 0, false, 0, 0);

    // 为每个测试准备默认登录身份、数据库授权和仓储返回值，个别用例再覆盖异常场景。
    @BeforeEach void setup() {
        // 为“取得当前登录身份”指定本场景需要的返回数据。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        // 将“查询当前数据库中的目录管理授权”的判断结果设为 true。
        when(reads.mayManage(7)).thenReturn(true);
        // 为“锁定并读取待修改记录”指定本场景需要的返回数据。
        when(repository.findForUpdate(9)).thenReturn(Optional.of(current));
        // 将“按预期版本更新目录记录”的判断结果设为 true。
        when(repository.update(9, null, "Updated category", 1, "/", 1, 1)).thenReturn(true);
        // 为“回读管理详情”指定本场景需要的返回数据。
        when(repository.findManagedById(9)).thenReturn(Optional.of(managed));
        // 为“生成新记录 ID”指定本场景需要的返回数据。
        when(ids.nextId()).thenReturn(99L);
        // 将“检查编码是否已被占用”的判断结果设为 false。
        when(repository.existsCode(anyString(), anyLong())).thenReturn(false);
        // 为“回读管理详情”指定本场景需要的返回数据。
        when(repository.findManagedById(99)).thenReturn(Optional.of(created));
        // 为“锁定分类子树”指定本场景需要的返回数据。
        when(repository.findSubtreeForUpdate(anyString())).thenReturn(List.of());
        // 将“按预期版本修改启停或商品状态”的判断结果设为 true。
        when(repository.updateStatus(9, "DISABLED", 1)).thenReturn(true);
        // 将“repository.hasActiveChild 调用”的判断结果设为 false。
        when(repository.hasActiveChild(9)).thenReturn(false);
        // 将“repository.hasActiveProduct 调用”的判断结果设为 false。
        when(repository.hasActiveProduct(9)).thenReturn(false);
        // 将“软删除记录”的判断结果设为 true。
        when(repository.softDelete(9, 1)).thenReturn(true);
    }

    // 通过反射验证创建方法的事务注解：新事务、读已提交隔离级别和 10 秒超时，并核对是否只读。
    @Test void createUsesShortReadCommittedWriteTransaction() throws Exception {
        // 通过反射定位待测业务方法，检查其事务边界声明。
        var transaction = CategoryWriteService.class.getMethod("create", CreateCategoryCommand.class)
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

    // 通过反射验证更新方法的事务注解：新事务、读已提交隔离级别和 10 秒超时，并核对是否只读。
    @Test void updateUsesShortReadCommittedWriteTransaction() throws Exception {
        // 通过反射定位待测业务方法，检查其事务边界声明。
        var transaction = CategoryWriteService.class.getMethod("update", long.class, UpdateCategoryCommand.class)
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

    // 通过反射验证状态更新方法的事务注解：新事务、读已提交隔离级别和 10 秒超时，并核对是否只读。
    @Test void updateStatusUsesShortReadCommittedWriteTransaction() throws Exception {
        // 通过反射定位待测业务方法，检查其事务边界声明。
        var transaction = CategoryWriteService.class.getMethod("updateStatus", long.class, UpdateCategoryStatusCommand.class)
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

    // 通过反射验证删除方法的事务注解：新事务、读已提交隔离级别和 10 秒超时，并核对是否只读。
    @Test void deleteUsesShortReadCommittedWriteTransaction() throws Exception {
        // 通过反射定位待测业务方法，检查其事务边界声明。
        var transaction = CategoryWriteService.class.getMethod("delete", long.class, long.class, long.class)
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

    // 验证查询发现分类不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void missingCategoryThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 在本次仓储回调内把授权状态切换为已撤销，同时返回缺失结果。
        when(repository.findForUpdate(9)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.update(9, command), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“按预期版本更新目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).update(anyLong(), nullable(Long.class), anyString(), anyInt(),
                anyString(), anyInt(), anyLong());
    }

    // 验证查询发现父分类不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void missingParentThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，同时返回缺失结果。
        when(repository.findForUpdate(8)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.update(9, new UpdateCategoryCommand(null, true, "8", null, 1L, 7)),
                ErrorCode.ACCESS_DENIED);
        // 确认没有执行“按预期版本更新目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).update(anyLong(), nullable(Long.class), anyString(), anyInt(),
                anyString(), anyInt(), anyLong());
    }

    // 验证更新写入已发生后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void updateThenCurrentGrantRevocationWithholdsTheWrite() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 设置“按预期版本更新目录记录”的模拟调用，后续给出返回值或回调。
        when(repository.update(9, null, "Updated category", 1, "/", 1, 1))
                // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
                .thenAnswer(i -> { after.set(true); return true; });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.update(9, command), ErrorCode.ACCESS_DENIED);
        // 确认确实执行了“按预期版本更新目录记录”，并核对传入参数。
        verify(repository).update(9, null, "Updated category", 1, "/", 1, 1);
    }

    // 验证invalid Name非法时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void invalidNameIsRejectedBeforeAuthorization() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.update(9, new UpdateCategoryCommand("", false, null, null, 1L, 7)),
                ErrorCode.VALIDATION_FAILED);
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
    }

    // 验证missing Version非法时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void missingVersionIsRejectedBeforeAuthorization() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.update(9, new UpdateCategoryCommand("Updated category", false, null, null, null, 7)),
                ErrorCode.VALIDATION_FAILED);
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
    }

    // 验证命令中的操作人 ID 与当前登录身份不一致时，在查询或写入业务数据前拒绝请求。
    @Test void actorMismatchIsDeniedBeforeFind() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.update(9, new UpdateCategoryCommand("Updated category", false, null, null, 1L, 8)),
                ErrorCode.ACCESS_DENIED);
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
    }

    // 模拟权限查询的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    @Test void authorizationDatabaseFailureIsSanitized() {
        // 模拟“查询当前数据库中的目录管理授权”发生数据库异常，检验错误转换和信息脱敏。
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.update(9, command)).isInstanceOf(ApiException.class)
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL")
                // 核对异常业务错误码为“依赖不可用”。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
    }

    // 验证invalid Create Code非法时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void invalidCreateCodeIsRejectedBeforeAuthorization() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.create(new CreateCategoryCommand("???", "Created category", null, 0, 7)),
                ErrorCode.VALIDATION_FAILED);
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).insert(anyLong(), nullable(Long.class), anyString(), anyString(),
                anyInt(), anyString(), anyInt());
    }

    // 验证invalid Create Name非法时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void invalidCreateNameIsRejectedBeforeAuthorization() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.create(new CreateCategoryCommand("CAT_OK", "", null, 0, 7)),
                ErrorCode.VALIDATION_FAILED);
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).insert(anyLong(), nullable(Long.class), anyString(), anyString(),
                anyInt(), anyString(), anyInt());
    }

    // 验证创建写入已发生后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void createThenCurrentGrantRevocationWithholdsTheRow() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        doAnswer(i -> { after.set(true); return null; }).when(repository)
                .insert(99L, null, "CAT_OK", "Created category", 1, "/", 0);
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.create(createCommand), ErrorCode.ACCESS_DENIED);
        // 确认确实执行了“插入目录记录”，并核对传入参数。
        verify(repository).insert(99L, null, "CAT_OK", "Created category", 1, "/", 0);
    }

    // 验证查询发现创建时引用的父分类不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void missingCreateParentThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，同时返回缺失结果。
        when(repository.findForUpdate(8)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.create(new CreateCategoryCommand("CAT_OK", "Created category", "8", 0, 7)),
                ErrorCode.ACCESS_DENIED);
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).insert(anyLong(), nullable(Long.class), anyString(), anyString(),
                anyInt(), anyString(), anyInt());
    }

    // 验证检测到编码重复后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void duplicateCodeThenCurrentGrantRevocationIsDeniedNotConflict() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(repository.existsCode("CAT_OK", 99L)).thenAnswer(i -> { after.set(true); return true; });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.create(createCommand), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).insert(anyLong(), nullable(Long.class), anyString(), anyString(),
                anyInt(), anyString(), anyInt());
    }

    // 验证命令中的操作人 ID 与当前登录身份不一致时，在查询或写入业务数据前拒绝请求。
    @Test void createActorMismatchIsDeniedBeforeInsert() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.create(new CreateCategoryCommand("CAT_OK", "Created category", null, 0, 8)),
                ErrorCode.ACCESS_DENIED);
        // 确认没有执行“生成新记录 ID”，阻止失败请求继续访问或修改数据。
        verify(ids, never()).nextId();
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).insert(anyLong(), nullable(Long.class), anyString(), anyString(),
                anyInt(), anyString(), anyInt());
    }

    // 模拟权限查询的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    @Test void createAuthorizationDatabaseFailureIsSanitized() {
        // 模拟“查询当前数据库中的目录管理授权”发生数据库异常，检验错误转换和信息脱敏。
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(createCommand)).isInstanceOf(ApiException.class)
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL")
                // 核对异常业务错误码为“依赖不可用”。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).insert(anyLong(), nullable(Long.class), anyString(), anyString(),
                anyInt(), anyString(), anyInt());
    }

    // 验证missing Status Version非法时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void missingStatusVersionIsRejectedBeforeAuthorization() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.updateStatus(9, new UpdateCategoryStatusCommand(false, null, 7)),
                ErrorCode.VALIDATION_FAILED);
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
    }

    // 验证状态写入已发生后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void statusThenCurrentGrantRevocationWithholdsTheWrite() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(repository.updateStatus(9, "DISABLED", 1)).thenAnswer(i -> { after.set(true); return true; });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.updateStatus(9, statusCommand), ErrorCode.ACCESS_DENIED);
        // 确认确实执行了“按预期版本修改启停或商品状态”，并核对传入参数。
        verify(repository).updateStatus(9, "DISABLED", 1);
    }

    // 验证查询发现状态变更目标分类不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void missingStatusCategoryThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 在本次仓储回调内把授权状态切换为已撤销，同时返回缺失结果。
        when(repository.findForUpdate(9)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.updateStatus(9, statusCommand), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“按预期版本修改启停或商品状态”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }

    // 验证当前身份仍有数据库授权时，缺失的资源或管理详情返回资源不存在。
    @Test void missingStatusCategoryWhenStillAuthorizedIsNotFound() {
        // 模拟“锁定并读取待修改记录”没有查到结果。
        when(repository.findForUpdate(9)).thenReturn(Optional.empty());
        // 运行本场景操作，预期返回“资源不存在”。
        expect(() -> service.updateStatus(9, statusCommand), ErrorCode.RESOURCE_NOT_FOUND);
    }

    // 验证检测到启用子分类阻止停用后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void enabledDescendantDisableThenCurrentGrantRevocationIsDeniedNotRuleViolation() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 为“锁定分类子树”设置回调，在数据读取或写入期间注入状态变化。
        when(repository.findSubtreeForUpdate("/9/")).thenAnswer(i -> {
            // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
            after.set(true);
            // 返回前面构造的测试数据或数据库查询结果，供调用方断言。
            return List.of(new CategoryRecord(10, 9L, "CHILD", "Child", 2, "/9/", 0, "ENABLED", 1));
        });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.updateStatus(9, statusCommand), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“按预期版本修改启停或商品状态”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong());
    }

    // 验证命令中的操作人 ID 与当前登录身份不一致时，在查询或写入业务数据前拒绝请求。
    @Test void statusActorMismatchIsDeniedBeforeFind() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.updateStatus(9, new UpdateCategoryStatusCommand(false, 1L, 8)),
                ErrorCode.ACCESS_DENIED);
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
    }

    // 模拟权限查询的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    @Test void statusAuthorizationDatabaseFailureIsSanitized() {
        // 模拟“查询当前数据库中的目录管理授权”发生数据库异常，检验错误转换和信息脱敏。
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.updateStatus(9, statusCommand)).isInstanceOf(ApiException.class)
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL")
                // 核对异常业务错误码为“依赖不可用”。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
    }

    // 验证negative Delete Version非法时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void negativeDeleteVersionIsRejectedBeforeAuthorization() {
        // 运行本场景操作，预期返回“参数校验失败”。
        expect(() -> service.delete(9, -1, 7), ErrorCode.VALIDATION_FAILED);
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
    }

    // 验证删除写入已发生后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void deleteThenCurrentGrantRevocationWithholdsTheRow() {
        // 为“锁定并读取待修改记录”指定本场景需要的返回数据。
        when(repository.findForUpdate(9)).thenReturn(Optional.of(disabled));
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(repository.softDelete(9, 1)).thenAnswer(i -> { after.set(true); return true; });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.delete(9, 1, 7), ErrorCode.ACCESS_DENIED);
        // 确认确实执行了“软删除记录”，并核对传入参数。
        verify(repository).softDelete(9, 1);
    }

    // 验证查询发现删除目标分类不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void missingDeleteCategoryThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 在本次仓储回调内把授权状态切换为已撤销，同时返回缺失结果。
        when(repository.findForUpdate(9)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.delete(9, 1, 7), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“软删除记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).softDelete(anyLong(), anyLong());
    }

    // 验证检测到启用记录阻止删除后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void enabledDeleteThenCurrentGrantRevocationIsDeniedNotRuleViolation() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(repository.findForUpdate(9)).thenAnswer(i -> { after.set(true); return Optional.of(current); });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.delete(9, 1, 7), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“软删除记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).softDelete(anyLong(), anyLong());
    }

    // 验证检测到业务引用阻止删除后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void referencedDeleteThenCurrentGrantRevocationIsDeniedNotRuleViolation() {
        // 为“锁定并读取待修改记录”指定本场景需要的返回数据。
        when(repository.findForUpdate(9)).thenReturn(Optional.of(disabled));
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(repository.hasActiveProduct(9)).thenAnswer(i -> { after.set(true); return true; });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.delete(9, 1, 7), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“软删除记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).softDelete(anyLong(), anyLong());
    }

    // 验证命令中的操作人 ID 与当前登录身份不一致时，在查询或写入业务数据前拒绝请求。
    @Test void deleteActorMismatchIsDeniedBeforeFind() {
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.delete(9, 1, 8), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
    }

    // 模拟权限查询的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    @Test void deleteAuthorizationDatabaseFailureIsSanitized() {
        // 模拟“查询当前数据库中的目录管理授权”发生数据库异常，检验错误转换和信息脱敏。
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.delete(9, 1, 7)).isInstanceOf(ApiException.class)
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL")
                // 核对异常业务错误码为“依赖不可用”。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
    }

    // 运行传入操作并核对 ApiException 的业务错误码，使各失败场景保持相同断言口径。
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                // 从业务异常中取出错误码，核对后续给出的预期错误。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
