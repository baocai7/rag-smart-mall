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

// 引入目录应用层AdminProductListCriteria，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.AdminProductListCriteria;
// 引入目录应用层ProductAdministrationService，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.ProductAdministrationService;
// 引入目录领域层ManagedProductPage，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ManagedProductPage;
// 引入目录领域层ManagedProductQuery，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.ManagedProductQuery;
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

// 验证后台商品查询服务的业务行为、错误边界及返回数据。
class ProductAdministrationServiceTests {
    // 创建 ProductAdministrationRepository 的 Mockito 替身，精确控制仓储或身份行为。
    private final ProductAdministrationRepository repository = mock(ProductAdministrationRepository.class);
    // 创建 CurrentPrincipalProvider 的 Mockito 替身，精确控制仓储或身份行为。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 使用可控仓储和身份依赖构造待测服务，直接验证应用层业务逻辑。
    private final ProductAdministrationService service = new ProductAdministrationService(repository, principals);

    // 每个测试用例执行前调用初始化方法。
    @BeforeEach
    // 准备管理员身份及默认分页查询结果，供筛选和权限复核用例复用。
    void setUp() {
        // 为“取得当前登录身份”指定本场景需要的返回数据。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        // 将“查询当前数据库中的目录管理授权”的判断结果设为 true。
        when(repository.mayManage(7)).thenReturn(true);
        // 为“查询商品分页结果”指定本场景需要的返回数据。
        when(repository.findPage(any())).thenReturn(new ManagedProductPage(List.of(), 0, 1, 20));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证商品列表使用默认页码和页大小，并规范化关键词、分类 ID 和状态筛选。
    void appliesDefaultsAndNormalizesFilters() {
        // 调用待测业务服务，触发本场景的实际查询、校验或写入流程。
        service.list(new AdminProductListCriteria(" Alpha ", "12", " on_sale ", null, null));
        // 确认确实执行了“查询商品分页结果”，并核对传入参数。
        verify(repository).findPage(new ManagedProductQuery("Alpha", 12L, ManagedProductQuery.Status.ON_SALE, 1, 20));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证invalid Category Id非法时先返回参数错误，且不进入身份授权和数据库写入。
    void invalidCategoryIdIsRejectedBeforeAuthorization() {
        // 使用给定无效输入调用共用断言，确认参数错误在业务访问之前返回。
        invalid("not-an-id", null, null, null, null);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证invalid Status非法时先返回参数错误，且不进入身份授权和数据库写入。
    void invalidStatusIsRejectedBeforeAuthorization() {
        // 使用给定无效输入调用共用断言，确认参数错误在业务访问之前返回。
        invalid(null, "ARCHIVED", null, null, null);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证invalid Page非法时先返回参数错误，且不进入身份授权和数据库写入。
    void invalidPageIsRejectedBeforeAuthorization() {
        // 使用给定无效输入调用共用断言，确认参数错误在业务访问之前返回。
        invalid(null, null, "0", null, null);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证invalid Size非法时先返回参数错误，且不进入身份授权和数据库写入。
    void invalidSizeIsRejectedBeforeAuthorization() {
        // 使用给定无效输入调用共用断言，确认参数错误在业务访问之前返回。
        invalid(null, null, null, "101", null);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证oversized Keyword非法时先返回参数错误，且不进入身份授权和数据库写入。
    void oversizedKeywordIsRejectedBeforeAuthorization() {
        // 使用给定无效输入调用共用断言，确认参数错误在业务访问之前返回。
        invalid(null, null, null, null, "x".repeat(201));
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证列表数据已查出后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    void listThenCurrentGrantRevocationWithholdsPage() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 为“查询商品分页结果”设置回调，在数据读取或写入期间注入状态变化。
        when(repository.findPage(any())).thenAnswer(i -> {
            // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
            after.set(true);
            // 返回前面构造的测试数据或数据库查询结果，供调用方断言。
            return new ManagedProductPage(List.of(), 1, 1, 20);
        });
        // 运行本场景操作，预期返回“后续参数指定的业务错误”。
        assertCode(() -> service.list(new AdminProductListCriteria(null, null, null, null, null)),
                ErrorCode.ACCESS_DENIED);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证查询发现详情不存在后若当前授权被撤销，服务最终返回访问拒绝，不向已失权请求返回数据或业务细节。
    void missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 用原子标记记录仓储调用是否已经发生，随后据此模拟授权被撤销。
        var after = new AtomicBoolean();
        // 让当前数据库授权随回调标记变化：调用前有权，回调撤权后复核无权。
        when(repository.mayManage(7)).thenAnswer(i -> !after.get());
        // 为“读取商品聚合详情”设置回调，在数据读取或写入期间注入状态变化。
        when(repository.findDetail(12L)).thenAnswer(i -> {
            // 在本次仓储回调内把授权状态切换为已撤销，让后续权限复核失败。
            after.set(true);
            // 向服务返回未查到数据的仓储结果。
            return Optional.empty();
        });
        // 运行本场景操作，预期返回“访问拒绝”。
        assertCode(() -> service.getDetail(12L), ErrorCode.ACCESS_DENIED);
        // 确认确实执行了“读取商品聚合详情”，并核对传入参数。
        verify(repository).findDetail(12L);
    }

    // 构造无效输入并确认在读取身份、授权或写入数据库前即返回参数错误。
    private void invalid(String categoryId, String status, String page, String size, String q) {
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.list(new AdminProductListCriteria(q, categoryId, status, page, size)))
                // 确认异常类型并进入业务错误码断言。
                .isInstanceOfSatisfying(ApiException.class,
                        // 核对异常业务错误码为“参数校验失败”。
                        e -> assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 确认没有执行“查询当前数据库中的目录管理授权”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).mayManage(anyLong());
        // 确认没有执行“查询商品分页结果”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findPage(any());
        // 确认列出的依赖完全未被调用，证明失败在对应业务访问之前发生。
        verifyNoInteractions(principals);
    }

    // 运行传入操作并核对业务错误码，区分参数、权限和资源错误。
    private void assertCode(Runnable action, ErrorCode code) {
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 从业务异常中取出错误码，核对后续给出的预期错误。
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }
}
