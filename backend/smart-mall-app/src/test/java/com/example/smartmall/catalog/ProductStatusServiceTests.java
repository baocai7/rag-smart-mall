// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 AssertJ assertThat 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ assertThatThrownBy 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito any 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito anyLong 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 Mockito anyString 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.anyString;
// 引入 Mockito 声明调用不得发生的验证模式。
import static org.mockito.Mockito.never;
// 引入 Mockito 核对依赖调用的工具。
import static org.mockito.Mockito.verify;
// 引入 Mockito 设定模拟依赖返回值的工具。
import static org.mockito.Mockito.when;

// 引入目录应用层ChangeProductStatusCommand，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.ChangeProductStatusCommand;
// 引入目录应用层ProductStatusService，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.ProductStatusService;
// 引入目录领域层ManagedProductDetail，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ManagedProductDetail;
// 引入目录领域层ProductAdministrationRepository，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
// 引入目录领域层ProductStatusRepository，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ProductStatusRepository;
// 引入目录领域层LockedProduct，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ProductStatusRepository.LockedProduct;
// 引入目录领域层PublicationReadiness，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ProductStatusRepository.PublicationReadiness;
// 引入统一业务异常类型。
import com.example.smartmall.shared.error.ApiException;
// 引入业务错误码枚举。
import com.example.smartmall.shared.error.ErrorCode;
// 引入测试登录身份数据。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入可替换的当前登录身份来源。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入生成索引事件及审计追踪 ID 的组件。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入JSON 序列化与解析器。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入固定测试时刻的时钟抽象。
import java.time.Clock;
// 引入解析固定 UTC 时刻的类型。
import java.time.Instant;
// 引入表示无时区数据库时间的类型。
import java.time.LocalDateTime;
// 引入指定 UTC 时区偏移的类型。
import java.time.ZoneOffset;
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

// 验证商品状态变更服务的业务行为、错误边界及返回数据。
class ProductStatusServiceTests {
    // 创建 ProductStatusRepository 的 Mockito 替身，精确控制仓储或身份行为。
    final ProductStatusRepository repository = org.mockito.Mockito.mock(ProductStatusRepository.class);
    // 创建 ProductAdministrationRepository 的 Mockito 替身，精确控制仓储或身份行为。
    final ProductAdministrationRepository reads = org.mockito.Mockito.mock(ProductAdministrationRepository.class);
    // 创建 CurrentPrincipalProvider 的 Mockito 替身，精确控制仓储或身份行为。
    final CurrentPrincipalProvider principals = org.mockito.Mockito.mock(CurrentPrincipalProvider.class);
    final LocalDateTime now = LocalDateTime.of(2026, 10, 27, 6, 0);
    // 使用可控仓储和身份依赖构造待测服务，直接验证应用层业务逻辑。
    final ProductStatusService service = new ProductStatusService(
            // 创建 JSON 映射器，解析事件载荷或构造受控规格数据。
            repository, reads, new TraceIdGenerator(), new ObjectMapper(),
            // 注入固定 UTC 时刻，避免状态变更时间断言随系统时钟漂移。
            Clock.fixed(Instant.parse("2026-10-27T06:00:00Z"), ZoneOffset.UTC), principals);
    // 构造 ChangeProductStatusCommand 输入，固定本场景的业务字段、预期版本及操作人。
    final ChangeProductStatusCommand command = new ChangeProductStatusCommand(
            "PENDING_REVIEW", 2, 7, Set.of("PRODUCT_OPERATOR"));
    // 构造 LockedProduct，作为本场景的确定输入或依赖。
    final LockedProduct draft = new LockedProduct(1, 2, "DRAFT", 2);

    // 每个测试用例执行前调用初始化方法。
    @BeforeEach
    // 为每个测试准备默认登录身份、数据库授权和仓储返回值，个别用例再覆盖异常场景。
    void setup() {
        // 为“取得当前登录身份”指定本场景需要的返回数据。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        // 将“查询当前数据库中的目录管理授权”的判断结果设为 true。
        when(reads.mayManage(7)).thenReturn(true);
        // 为“锁定并读取待修改记录”指定本场景需要的返回数据。
        when(repository.findForUpdate(1)).thenReturn(Optional.of(draft));
        // 将“按预期版本修改启停或商品状态”的判断结果设为 true。
        when(repository.updateStatus(1, "PENDING_REVIEW", 2, 7, now)).thenReturn(true);
        // 为“读取商品聚合详情”指定本场景需要的返回数据。
        when(reads.findDetail(1)).thenReturn(Optional.of(org.mockito.Mockito.mock(ManagedProductDetail.class)));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 通过反射验证状态变更方法的事务注解：新事务、读已提交隔离级别和 10 秒超时，并核对是否只读。
    void changeUsesShortReadCommittedWriteTransaction() throws Exception {
        // 通过反射定位待测业务方法，检查其事务边界声明。
        var transaction = ProductStatusService.class.getMethod("change", long.class, ChangeProductStatusCommand.class)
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

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证invalid Status非法时先返回参数错误，且不进入身份授权和数据库写入。
    void invalidStatusIsRejectedBeforeAuthorization() {
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.change(1, new ChangeProductStatusCommand("UNKNOWN", 2, 7, Set.of())))
                // 核对异常业务错误码为“参数校验失败”。
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证状态及事件写入已发生后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    void statusChangeThenCurrentGrantRevocationRollsBackWrite() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 为“按预期版本修改启停或商品状态”设置回调，在数据读取或写入期间注入状态变化。
        when(repository.updateStatus(1, "PENDING_REVIEW", 2, 7, now)).thenAnswer(i -> {
            // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
            after.set(true);
            // 模拟条件写入成功，让服务继续执行事件记录及最终权限复核。
            return true;
        });
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.change(1, command)).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“访问拒绝”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认确实执行了“按预期版本修改启停或商品状态”，并核对传入参数。
        verify(repository).updateStatus(1, "PENDING_REVIEW", 2, 7, now);
        // 确认确实执行了“持久化商品索引同步事件”，并核对传入参数。
        verify(repository).appendOutbox(any());
        // 确认确实执行了“持久化商品状态变更审计”，并核对传入参数。
        verify(repository).appendAudit(any());
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证查询发现商品不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    void missingProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 为“锁定并读取待修改记录”设置回调，在数据读取或写入期间注入状态变化。
        when(repository.findForUpdate(1)).thenAnswer(i -> {
            // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
            after.set(true);
            // 向服务返回未查到数据的仓储结果。
            return Optional.empty();
        });
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.change(1, command)).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“访问拒绝”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认没有执行“按预期版本修改启停或商品状态”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong(), anyLong(), any());
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证查询发现详情不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    void missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 为“读取商品聚合详情”设置回调，在数据读取或写入期间注入状态变化。
        when(reads.findDetail(1)).thenAnswer(i -> {
            // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
            after.set(true);
            // 向服务返回未查到数据的仓储结果。
            return Optional.empty();
        });
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.change(1, command)).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“访问拒绝”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认确实执行了“按预期版本修改启停或商品状态”，并核对传入参数。
        verify(repository).updateStatus(1, "PENDING_REVIEW", 2, 7, now);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证检测到发布条件不满足后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    void unpublishedThenCurrentGrantRevocationIsDeniedNotRuleViolation() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 为“锁定并读取待修改记录”指定本场景需要的返回数据。
        when(repository.findForUpdate(1)).thenReturn(Optional.of(new LockedProduct(1, 2, "PENDING_REVIEW", 2)));
        // 为“检查启用分类、主图和 SKU 是否满足发布条件”设置回调，在数据读取或写入期间注入状态变化。
        when(repository.publicationReadiness(1, 2)).thenAnswer(i -> {
            // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
            after.set(true);
            // 模拟条件写入成功，让服务继续执行事件记录及最终权限复核。
            return new PublicationReadiness(false, true, true);
        });
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.change(1, new ChangeProductStatusCommand("ON_SALE", 2, 7, Set.of("PRODUCT_OPERATOR"))))
                // 核对异常业务错误码为“访问拒绝”。
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认没有执行“按预期版本修改启停或商品状态”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyLong(), anyLong(), any());
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证命令中的操作人 ID 与当前登录身份不一致时，在查询或写入业务数据前拒绝请求。
    void actorMismatchIsDeniedBeforeLookup() {
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.change(1, new ChangeProductStatusCommand("PENDING_REVIEW", 2, 8, Set.of())))
                // 核对异常业务错误码为“访问拒绝”。
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findForUpdate(anyLong());
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 模拟权限查询的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    void authorizationDatabaseFailureIsSanitized() {
        // 模拟“查询当前数据库中的目录管理授权”发生数据库异常，检验错误转换和信息脱敏。
        when(reads.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.change(1, command)).isInstanceOfSatisfying(ApiException.class,
                // 核对异常业务错误码为“依赖不可用”。
                e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL");
    }
}
