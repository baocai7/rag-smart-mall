// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 AssertJ assertThat 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ assertThatThrownBy 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 声明调用不得发生的验证模式。
import static org.mockito.Mockito.never;
// 引入 Mockito 核对依赖调用的工具。
import static org.mockito.Mockito.verify;
// 引入 Mockito 设定模拟依赖返回值的工具。
import static org.mockito.Mockito.when;

// 引入目录应用层DictionaryService，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.DictionaryService;
// 引入目录领域层DictionaryCache，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.DictionaryCache;
// 引入目录领域层DictionaryDefinition，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.DictionaryDefinition;
// 引入目录领域层DictionaryItem，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.DictionaryDefinition.DictionaryItem;
// 引入目录领域层DictionaryRepository，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.DictionaryRepository;
// 引入统一业务异常类型。
import com.example.smartmall.shared.error.ApiException;
// 引入业务错误码枚举。
import com.example.smartmall.shared.error.ErrorCode;
// 引入构造有序测试集合的接口。
import java.util.List;
// 引入表示模拟查询命中或缺失的类型。
import java.util.Optional;
// 引入标记测试方法的注解。
import org.junit.jupiter.api.Test;
// 引入注册 JUnit 扩展的注解。
import org.junit.jupiter.api.extension.ExtendWith;
// 引入 Mockito Mock 参数匹配或模拟工具。
import org.mockito.Mock;
// 引入 Mockito MockitoExtension 参数匹配或模拟工具。
import org.mockito.junit.jupiter.MockitoExtension;

// 启用 Mockito 扩展，自动初始化本类的 @Mock 字段。
@ExtendWith(MockitoExtension.class)
// 验证字典缓存及数据库回源服务的业务行为、错误边界及返回数据。
class DictionaryServiceTests {

    // 构造 DictionaryDefinition 测试事实，供后续仓储返回或结果比较。
    private static final DictionaryDefinition DICTIONARY = new DictionaryDefinition(
            "PRODUCT_STATUS",
            "Product status",
            null,
            // 构造 DictionaryItem，作为本场景的确定输入或依赖。
            List.of(new DictionaryItem("DRAFT", "Draft", 10)));

    // 由 Mockito 创建仓储或缓存替身，隔离外部存储。
    @Mock
    // 保存被模拟的目录仓储，供本组用例复用。
    private DictionaryRepository repository;

    // 由 Mockito 创建仓储或缓存替身，隔离外部存储。
    @Mock
    // 保存被模拟的字典缓存，供本组用例复用。
    private DictionaryCache cache;

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证字典类型码去空格并转大写后命中缓存，且不再读取 MySQL。
    void cacheHitNormalizesTypeCodeAndSkipsMysql() {
        // 为“读取字典缓存”指定本场景需要的返回数据。
        when(cache.find("PRODUCT_STATUS")).thenReturn(Optional.of(DICTIONARY));
        // 使用可控仓储和身份依赖构造待测服务，直接验证应用层业务逻辑。
        DictionaryService service = new DictionaryService(repository, cache);

        // 断言结果等于预期值。
        assertThat(service.get(" product_status ")).isEqualTo(DICTIONARY);

        // 确认没有执行“读取启用字典”，阻止失败请求继续访问或修改数据。
        verify(repository, never()).findEnabledByTypeCode("PRODUCT_STATUS");
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证缓存未命中时读取启用字典，并将读取结果回填缓存。
    void cacheMissLoadsMysqlAndCachesResult() {
        // 模拟“读取字典缓存”没有查到结果。
        when(cache.find("PRODUCT_STATUS")).thenReturn(Optional.empty());
        // 为“读取启用字典”指定本场景需要的返回数据。
        when(repository.findEnabledByTypeCode("PRODUCT_STATUS")).thenReturn(Optional.of(DICTIONARY));
        // 使用可控仓储和身份依赖构造待测服务，直接验证应用层业务逻辑。
        DictionaryService service = new DictionaryService(repository, cache);

        // 断言结果等于预期值。
        assertThat(service.get("PRODUCT_STATUS")).isEqualTo(DICTIONARY);

        // 确认确实执行了“回填字典缓存”，并核对传入参数。
        verify(cache).put(DICTIONARY);
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证数据库和缓存都不存在字典时返回统一资源不存在错误，且不缓存空结果。
    void missingDictionaryReturnsStableNotFoundError() {
        // 模拟“读取字典缓存”没有查到结果。
        when(cache.find("MISSING")).thenReturn(Optional.empty());
        // 模拟“读取启用字典”没有查到结果。
        when(repository.findEnabledByTypeCode("MISSING")).thenReturn(Optional.empty());
        // 使用可控仓储和身份依赖构造待测服务，直接验证应用层业务逻辑。
        DictionaryService service = new DictionaryService(repository, cache);

        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.get("missing"))
                // 确认异常类型并进入业务错误码断言。
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        // 核对异常业务错误码为“资源不存在”。
                        assertThat(exception.errorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));

        // 确认没有执行“any 调用”，阻止失败请求继续访问或修改数据。
        verify(cache, never()).put(org.mockito.ArgumentMatchers.any());
    }
}
