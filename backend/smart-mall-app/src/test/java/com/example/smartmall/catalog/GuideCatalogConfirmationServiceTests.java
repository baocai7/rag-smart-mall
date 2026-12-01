// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 AssertJ 流式断言工具，核对结果和异常。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 模拟、桩设定与交互验证工具。
import static org.mockito.Mockito.*;
// 引入目录应用层服务、命令及视图类型，构造待测调用。
import com.example.smartmall.catalog.application.*;
// 引入目录领域层GuideCatalogRepository，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.GuideCatalogRepository;
// 引入JSON 序列化与解析器。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 java.util 中本组测试使用的类型。
import java.util.*;
// 引入标记测试方法的注解。
import org.junit.jupiter.api.Test;

// 验证导购目录事实确认指纹的业务行为、错误边界及返回数据。
class GuideCatalogConfirmationServiceTests {
    // 创建 GuideCatalogRepository 的 Mockito 替身，精确控制仓储或身份行为。
    final GuideCatalogRepository repository=mock(GuideCatalogRepository.class);
    // 使用可控仓储和身份依赖构造待测服务，直接验证应用层业务逻辑。
    final GuideCatalogConfirmationService service=new GuideCatalogConfirmationService(repository,
            // 创建 JSON 映射器，解析事件载荷或构造受控规格数据。
            new GuideCatalogMappingService(repository,new ObjectMapper()),new ObjectMapper());
    // 准备唯一有效的分类、颜色选项及品牌身份，作为导购确认指纹的基准事实。
    void valid() {
        // 为“按 ID 取得当前分类名称”指定本场景需要的返回数据。
        when(repository.findCategoryNames(7)).thenReturn(List.of("耳机"));
        // 为“按名称查找启用叶子分类”指定本场景需要的返回数据。
        when(repository.findLeafCategoryIds("耳机")).thenReturn(List.of(7L));
        // 为“按分类和名称或编码读取规格定义”指定本场景需要的返回数据。
        when(repository.findSkuAttributes(7,"color")).thenReturn(List.of(new GuideCatalogRepository.Attribute("color","OPTION","[\"黑色\"]")));
        // 为“按名称匹配当前品牌”指定本场景需要的返回数据。
        when(repository.findBrandNames("品牌A")).thenReturn(List.of("品牌A"));
        // 为“读取品牌的真实 ID”指定本场景需要的返回数据。
        when(repository.findBrandIds("品牌A")).thenReturn(List.of(8L));
    }
    // 根据分类、规格和排除品牌生成目录确认指纹，用于比较事实变化前后的凭据。
    Optional<String> stamp() { return service.fingerprint("7",Map.of("color","黑色"),List.of("品牌A")); }
    // 验证确认指纹稳定且为 SHA-256 十六进制格式，并且品牌 ID 改变时指纹随之变化。
    @Test void bindsCanonicalDefinitionsAndBrandIdentity() {
        // 准备唯一有效的分类、颜色选项及品牌身份，作为导购确认指纹的基准事实。
        valid();var first=stamp().orElseThrow();assertThat(first).matches("[0-9a-f]{64}");assertThat(stamp()).contains(first);
        // 为“读取品牌的真实 ID”指定本场景需要的返回数据。
        when(repository.findBrandIds("品牌A")).thenReturn(List.of(9L));assertThat(stamp().orElseThrow()).isNotEqualTo(first);
    }
    // 验证目录选项集合变化会使原确认指纹失效，即使原选择仍在新选项中。
    @Test void changedOptionsInvalidateProofEvenIfSelectedValueRemainsValid() {
        // 准备唯一有效的分类、颜色选项及品牌身份，作为导购确认指纹的基准事实。
        valid();var first=stamp().orElseThrow();
        // 为“按分类和名称或编码读取规格定义”指定本场景需要的返回数据。
        when(repository.findSkuAttributes(7,"color")).thenReturn(List.of(new GuideCatalogRepository.Attribute("color","OPTION","[\"黑色\",\"白色\"]")));
        // 断言目录确认指纹与原结果不同。
        assertThat(stamp().orElseThrow()).isNotEqualTo(first);
    }
    // 验证分类失效或映射不唯一时不生成可用于确认的目录指纹。
    @Test void disabledAmbiguousOrNonCanonicalDefinitionsHaveNoProof() {
        // 准备唯一有效的分类、颜色选项及品牌身份，作为导购确认指纹的基准事实。
        valid();when(repository.findLeafCategoryIds("耳机")).thenReturn(List.of(7L,9L));assertThat(stamp()).isEmpty();
        // 为“按 ID 取得当前分类名称”指定本场景需要的返回数据。
        when(repository.findCategoryNames(7)).thenReturn(List.of());assertThat(stamp()).isEmpty();
    }
    // 验证没有分类、规格和品牌约束时仍可生成确认指纹，且无需访问目录仓储。
    @Test void emptyCatalogSlotsCanStillConfirmExplicitBudgetOrScenario() {
        // 断言结果存在。
        assertThat(service.fingerprint(null,Map.of(),List.of())).isPresent();verifyNoInteractions(repository);
    }
}
