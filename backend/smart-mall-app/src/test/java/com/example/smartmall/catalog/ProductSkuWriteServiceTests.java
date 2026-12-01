// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 AssertJ assertThat 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ assertThatThrownBy 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito any 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito anyInt 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.anyInt;
// 引入 Mockito anyLong 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 Mockito anyString 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.anyString;
// 引入 Mockito eq 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.eq;
// 引入 Mockito isNull 参数匹配或模拟工具。
import static org.mockito.ArgumentMatchers.isNull;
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

// 引入目录应用层CreateProductSkuCommand，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.CreateProductSkuCommand;
// 引入目录应用层ProductSkuWriteService，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.ProductSkuWriteService;
// 引入目录应用层ReplaceProductSkuCommand，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.ReplaceProductSkuCommand;
// 引入目录领域层ManagedProductDetail，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ManagedProductDetail;
// 引入目录领域层ProductAdministrationRepository，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
// 引入目录领域层ProductSkuIdGenerator，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ProductSkuIdGenerator;
// 引入目录领域层ProductSkuWriteRepository，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository;
// 引入目录领域层ProductWriteRepository，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ProductWriteRepository;
// 引入统一业务异常类型。
import com.example.smartmall.shared.error.ApiException;
// 引入业务错误码枚举。
import com.example.smartmall.shared.error.ErrorCode;
// 引入测试登录身份数据。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入可替换的当前登录身份来源。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入JSON 序列化与解析器。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入精确表示价格的十进制类型。
import java.math.BigDecimal;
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

// 验证商品 SKU 写入服务的业务行为、错误边界及返回数据。
class ProductSkuWriteServiceTests {
    // 创建 ProductWriteRepository 的 Mockito 替身，精确控制仓储或身份行为。
    final ProductWriteRepository products = mock(ProductWriteRepository.class);
    // 创建 ProductSkuWriteRepository 的 Mockito 替身，精确控制仓储或身份行为。
    final ProductSkuWriteRepository skus = mock(ProductSkuWriteRepository.class);
    // 创建 ProductAdministrationRepository 的 Mockito 替身，精确控制仓储或身份行为。
    final ProductAdministrationRepository reads = mock(ProductAdministrationRepository.class);
    // 创建 ProductSkuIdGenerator 的 Mockito 替身，精确控制仓储或身份行为。
    final ProductSkuIdGenerator ids = mock(ProductSkuIdGenerator.class);
    // 创建 CurrentPrincipalProvider 的 Mockito 替身，精确控制仓储或身份行为。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 使用可控仓储和身份依赖构造待测服务，直接验证应用层业务逻辑。
    final ProductSkuWriteService service = new ProductSkuWriteService(
            // 创建 JSON 映射器，解析事件载荷或构造受控规格数据。
            products, skus, reads, ids, new ObjectMapper(), principals);
    // 构造 CreateProductSkuCommand 输入，固定本场景的业务字段、预期版本及操作人。
    final CreateProductSkuCommand command = new CreateProductSkuCommand(
            "SKU_OK", null, List.of(), "10.00", null, 0, true, 0, 1L, 7);
    // 构造 ReplaceProductSkuCommand 输入，固定本场景的业务字段、预期版本及操作人。
    final ReplaceProductSkuCommand replace = new ReplaceProductSkuCommand(
            "SKU_OK", null, List.of(), "10.00", null, 0, true, 0, 1L, 1L, 7);
    // 构造 ProductRecord 测试事实，供后续仓储返回或结果比较。
    final ProductWriteRepository.ProductRecord draft = new ProductWriteRepository.ProductRecord(
            1, "P-1", 12, null, "Title", null, null, null, null, "DRAFT", 1);
    // 构造 SkuRecord 测试事实，供后续仓储返回或结果比较。
    final ProductSkuWriteRepository.SkuRecord sku = new ProductSkuWriteRepository.SkuRecord(
            99, 1, "SKU_OK", null, "ENABLED", 1);
    // 构造 SkuRecord 测试事实，供后续仓储返回或结果比较。
    final ProductSkuWriteRepository.SkuRecord disabledSku = new ProductSkuWriteRepository.SkuRecord(
            99, 1, "SKU_OK", null, "DISABLED", 1);

    // 为每个测试准备默认登录身份、数据库授权和仓储返回值，个别用例再覆盖异常场景。
    @BeforeEach void setup() {
        // 为“取得当前登录身份”指定本场景需要的返回数据。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        // 将“查询当前数据库中的目录管理授权”的判断结果设为 true。
        when(reads.mayManage(7)).thenReturn(true);
        // 为“锁定并读取待修改记录”指定本场景需要的返回数据。
        when(products.findForUpdate(1)).thenReturn(Optional.of(draft));
        // 为“生成新记录 ID”指定本场景需要的返回数据。
        when(ids.nextId()).thenReturn(99L);
        // 为“读取分类 SKU 规格模板”指定本场景需要的返回数据。
        when(skus.findSkuAttributeDefinitions(12)).thenReturn(List.of());
        // 将“检查 SKU 编码是否重复”的判断结果设为 false。
        when(skus.existsSkuCode(anyString(), anyLong())).thenReturn(false);
        // 将“检查商品下的规格组合是否重复”的判断结果设为 false。
        when(skus.existsSpecHash(anyLong(), any(), anyLong())).thenReturn(false);
        // 将“按预期版本递增商品版本”的判断结果设为 true。
        when(products.bumpVersion(1, 1, 7)).thenReturn(true);
        // 为“读取商品聚合详情”指定本场景需要的返回数据。
        when(reads.findDetail(1)).thenReturn(Optional.of(mock(ManagedProductDetail.class)));
        // 为“锁定并读取待修改记录”指定本场景需要的返回数据。
        when(skus.findForUpdate(1, 99)).thenReturn(Optional.of(sku));
        // 设置“按预期版本更新目录记录”的模拟调用，后续给出返回值或回调。
        when(skus.update(anyLong(), anyLong(), anyString(), nullable(String.class), anyString(),
                any(), any(), nullable(BigDecimal.class), anyInt(), anyString(), anyInt(), anyLong()))
                // 为上面的模拟仓储调用给出预期成功返回值。
                .thenReturn(true);
    }

    // 通过反射验证创建方法的事务注解：新事务、读已提交隔离级别和 10 秒超时，并核对是否只读。
    @Test void createUsesShortReadCommittedWriteTransaction() throws Exception {
        // 通过反射定位待测业务方法，检查其事务边界声明。
        var transaction = ProductSkuWriteService.class.getMethod("create", long.class, CreateProductSkuCommand.class)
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

    // 通过反射验证替换方法的事务注解：新事务、读已提交隔离级别和 10 秒超时，并核对是否只读。
    @Test void replaceUsesShortReadCommittedWriteTransaction() throws Exception {
        // 通过反射定位待测业务方法，检查其事务边界声明。
        var transaction = ProductSkuWriteService.class.getMethod("replace", long.class, long.class, ReplaceProductSkuCommand.class)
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
        var transaction = ProductSkuWriteService.class.getMethod("delete", long.class, long.class, long.class, long.class, long.class)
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

    // 验证invalid Sku Code非法时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void invalidSkuCodeIsRejectedBeforeAuthorization() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.create(1, new CreateProductSkuCommand(
                "???", null, List.of(), "10.00", null, 0, true, 0, 1L, 7)), ErrorCode.VALIDATION_FAILED);
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(skus, never()).insert(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt());
    }

    // 验证invalid Sale Price非法时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void invalidSalePriceIsRejectedBeforeAuthorization() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.create(1, new CreateProductSkuCommand(
                "SKU_OK", null, List.of(), "x", null, 0, true, 0, 1L, 7)), ErrorCode.VALIDATION_FAILED);
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
    }

    // 验证创建写入已发生后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void createThenCurrentGrantRevocationWithholdsTheRow() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        doAnswer(i -> { after.set(true); return null; }).when(skus)
                .insert(eq(99L), eq(1L), eq("SKU_OK"), isNull(), anyString(), any(),
                        any(BigDecimal.class), isNull(), eq(0), eq("ENABLED"), eq(0));
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.create(1, command), ErrorCode.ACCESS_DENIED);
        // 确认确实执行了“插入目录记录”，并核对传入参数。
        verify(skus).insert(eq(99L), eq(1L), eq("SKU_OK"), isNull(), anyString(), any(),
                any(BigDecimal.class), isNull(), eq(0), eq("ENABLED"), eq(0));
    }

    // 验证查询发现商品不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void missingProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，同时返回缺失结果。
        when(products.findForUpdate(1)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.create(1, command), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(skus, never()).insert(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt());
    }

    // 验证检测到SKU 编码重复后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void duplicateSkuCodeThenCurrentGrantRevocationIsDeniedNotConflict() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(skus.existsSkuCode("SKU_OK", 99L)).thenAnswer(i -> { after.set(true); return true; });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.create(1, command), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(skus, never()).insert(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt());
    }

    // 验证命令中的操作人 ID 与当前登录身份不一致时，在查询或写入业务数据前拒绝请求。
    @Test void createActorMismatchIsDeniedBeforeFind() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.create(1, new CreateProductSkuCommand(
                "SKU_OK", null, List.of(), "10.00", null, 0, true, 0, 1L, 8)), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(products, never()).findForUpdate(anyLong());
    }

    // 模拟权限查询的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    @Test void createAuthorizationDatabaseFailureIsSanitized() {
        // 模拟“查询当前数据库中的目录管理授权”发生数据库异常，检验错误转换和信息脱敏。
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.create(1, command)).isInstanceOf(ApiException.class)
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL")
                // 核对异常业务错误码为“依赖不可用”。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        // 确认没有执行“插入目录记录”，阻止失败请求继续访问或修改数据。
        verify(skus, never()).insert(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt());
    }

    // 验证SKU 编码非法时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void replaceInvalidSkuCodeIsRejectedBeforeAuthorization() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.replace(1, 99, new ReplaceProductSkuCommand(
                "???", null, List.of(), "10.00", null, 0, true, 0, 1L, 1L, 7)), ErrorCode.VALIDATION_FAILED);
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
        // 确认没有执行“按预期版本更新目录记录”，阻止失败请求继续访问或修改数据。
        verify(skus, never()).update(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt(), anyLong());
    }

    // 验证销售价非法时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void replaceInvalidSalePriceIsRejectedBeforeAuthorization() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.replace(1, 99, new ReplaceProductSkuCommand(
                "SKU_OK", null, List.of(), "x", null, 0, true, 0, 1L, 1L, 7)), ErrorCode.VALIDATION_FAILED);
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
    }

    // 验证替换写入已发生后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void replaceThenCurrentGrantRevocationWithholdsTheWrite() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 设置“按预期版本更新目录记录”的模拟调用，后续给出返回值或回调。
        when(skus.update(eq(99L), eq(1L), eq("SKU_OK"), isNull(), anyString(), any(),
                any(BigDecimal.class), isNull(), eq(0), eq("ENABLED"), eq(0), eq(1L)))
                // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
                .thenAnswer(i -> { after.set(true); return true; });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.replace(1, 99, replace), ErrorCode.ACCESS_DENIED);
        // 确认确实执行了“按预期版本更新目录记录”，并核对传入参数。
        verify(skus).update(eq(99L), eq(1L), eq("SKU_OK"), isNull(), anyString(), any(),
                any(BigDecimal.class), isNull(), eq(0), eq("ENABLED"), eq(0), eq(1L));
    }

    // 验证查询发现商品不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void replaceMissingProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，同时返回缺失结果。
        when(products.findForUpdate(1)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.replace(1, 99, replace), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“按预期版本更新目录记录”，阻止失败请求继续访问或修改数据。
        verify(skus, never()).update(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt(), anyLong());
    }

    // 验证业务仓储调用期间后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void replaceDuplicateSkuCodeThenCurrentGrantRevocationIsDeniedNotConflict() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(skus.existsSkuCode("SKU_OK", 99L)).thenAnswer(i -> { after.set(true); return true; });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.replace(1, 99, replace), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“按预期版本更新目录记录”，阻止失败请求继续访问或修改数据。
        verify(skus, never()).update(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt(), anyLong());
    }

    // 验证命令中的操作人 ID 与当前登录身份不一致时，在查询或写入业务数据前拒绝请求。
    @Test void replaceActorMismatchIsDeniedBeforeFind() {
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        expect(() -> service.replace(1, 99, new ReplaceProductSkuCommand(
                "SKU_OK", null, List.of(), "10.00", null, 0, true, 0, 1L, 1L, 8)), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(products, never()).findForUpdate(anyLong());
    }

    // 模拟权限查询的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    @Test void replaceAuthorizationDatabaseFailureIsSanitized() {
        // 模拟“查询当前数据库中的目录管理授权”发生数据库异常，检验错误转换和信息脱敏。
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.replace(1, 99, replace)).isInstanceOf(ApiException.class)
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL")
                // 核对异常业务错误码为“依赖不可用”。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        // 确认没有执行“按预期版本更新目录记录”，阻止失败请求继续访问或修改数据。
        verify(skus, never()).update(anyLong(), anyLong(), anyString(), nullable(String.class),
                anyString(), any(), any(), any(), anyInt(), anyString(), anyInt(), anyLong());
    }

    // 验证版本号为负数时先返回参数错误，且不进入身份授权和数据库写入。
    @Test void deleteNegativeVersionIsRejectedBeforeAuthorization() {
        // 运行本场景操作，预期返回“参数校验失败”。
        expect(() -> service.delete(1, 99, -1, 1, 7), ErrorCode.VALIDATION_FAILED);
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(reads, never()).mayManage(anyLong());
        // 确认没有执行“软删除记录”，阻止失败请求继续访问或修改数据。
        verify(skus, never()).softDelete(anyLong(), anyLong(), anyLong());
    }

    // 验证删除写入已发生后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void deleteThenCurrentGrantRevocationWithholdsTheRow() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 为“锁定并读取待修改记录”指定本场景需要的返回数据。
        when(skus.findForUpdate(1, 99)).thenReturn(Optional.of(disabledSku));
        // 将“检查 SKU 是否已被订单引用”的判断结果设为 false。
        when(skus.hasOrderReference(99)).thenReturn(false);
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(skus.softDelete(99, 1, 1)).thenAnswer(i -> { after.set(true); return true; });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.delete(1, 99, 1, 1, 7), ErrorCode.ACCESS_DENIED);
        // 确认确实执行了“软删除记录”，并核对传入参数。
        verify(skus).softDelete(99, 1, 1);
    }

    // 验证查询发现商品不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void deleteMissingProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，同时返回缺失结果。
        when(products.findForUpdate(1)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.delete(1, 99, 1, 1, 7), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“软删除记录”，阻止失败请求继续访问或修改数据。
        verify(skus, never()).softDelete(anyLong(), anyLong(), anyLong());
    }

    // 验证查询发现SKU不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void deleteMissingSkuThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，同时返回缺失结果。
        when(skus.findForUpdate(1, 99)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.delete(1, 99, 1, 1, 7), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“软删除记录”，阻止失败请求继续访问或修改数据。
        verify(skus, never()).softDelete(anyLong(), anyLong(), anyLong());
    }

    // 验证检测到 SKU 启用阻止删除后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    @Test void deleteEnabledSkuThenCurrentGrantRevocationIsDeniedNotBusiness() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(reads.mayManage(7)).thenAnswer(i -> !after.get());
        // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
        when(skus.findForUpdate(1, 99)).thenAnswer(i -> { after.set(true); return Optional.of(sku); });
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.delete(1, 99, 1, 1, 7), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“软删除记录”，阻止失败请求继续访问或修改数据。
        verify(skus, never()).softDelete(anyLong(), anyLong(), anyLong());
    }

    // 验证命令中的操作人 ID 与当前登录身份不一致时，在查询或写入业务数据前拒绝请求。
    @Test void deleteActorMismatchIsDeniedBeforeFind() {
        // 运行本场景操作，预期返回“访问拒绝”。
        expect(() -> service.delete(1, 99, 1, 1, 8), ErrorCode.ACCESS_DENIED);
        // 确认没有执行“锁定并读取待修改记录”，阻止失败请求继续访问或修改数据。
        verify(products, never()).findForUpdate(anyLong());
    }

    // 模拟权限查询的数据库故障，验证转换为依赖不可用错误且不泄露内部 SQL 内容。
    @Test void deleteAuthorizationDatabaseFailureIsSanitized() {
        // 模拟“查询当前数据库中的目录管理授权”发生数据库异常，检验错误转换和信息脱敏。
        when(reads.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.delete(1, 99, 1, 1, 7)).isInstanceOf(ApiException.class)
                // 确认对外异常消息不包含模拟的私有 SQL 或数据库内部细节。
                .hasMessageNotContaining("private SQL")
                // 核对异常业务错误码为“依赖不可用”。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        // 确认没有执行“软删除记录”，阻止失败请求继续访问或修改数据。
        verify(skus, never()).softDelete(anyLong(), anyLong(), anyLong());
    }

    // 运行传入操作并核对 ApiException 的业务错误码，使各失败场景保持相同断言口径。
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                // 从业务异常中取出错误码，核对后续给出的预期错误。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
