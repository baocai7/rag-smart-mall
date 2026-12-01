// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 AssertJ 流式断言工具，核对结果和异常。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 模拟、桩设定与交互验证工具。
import static org.mockito.Mockito.*;
// 引入目录应用层GuideCatalogMappingService，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.GuideCatalogMappingService;
// 引入目录领域层GuideCatalogRepository，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.GuideCatalogRepository;
// 引入JSON 序列化与解析器。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入构造有序测试集合的接口。
import java.util.List;
// 引入标记测试方法的注解。
import org.junit.jupiter.api.Test;

// 验证导购输入到真实目录的精确映射的业务行为、错误边界及返回数据。
class GuideCatalogMappingServiceTests {
    // 创建 GuideCatalogRepository 的 Mockito 替身，精确控制仓储或身份行为。
    final GuideCatalogRepository repository = mock(GuideCatalogRepository.class);
    // 使用可控仓储和身份依赖构造待测服务，直接验证应用层业务逻辑。
    final GuideCatalogMappingService service = new GuideCatalogMappingService(repository, new ObjectMapper());
    // 构造 Spec 测试事实，供后续仓储返回或结果比较。
    final GuideCatalogMappingService.Spec black = new GuideCatalogMappingService.Spec("颜色", "黑色");
    // 提供分类测试事实，供分类树或导购目录映射用例构造确定输入。
    void category() { when(repository.findLeafCategoryIds("耳机")).thenReturn(List.of(7L)); }
    // 准备颜色规格的受控选项定义，将中文名称映射为真实规格编码 color。
    void color() { when(repository.findSkuAttributes(7, "颜色")).thenReturn(List.of(new GuideCatalogRepository.Attribute("color", "OPTION", "[\"黑色\",\"白色\"]"))); }

    // 验证导购输入必须精确映射到真实分类 ID、受控规格编码和值及当前品牌名称。
    @Test void mapsOnlyExactDefinitionsToCodesAndCurrentBrandNames() {
        // 提供分类测试事实，供分类树或导购目录映射用例构造确定输入。
        category(); color(); when(repository.findBrandNames("品牌A")).thenReturn(List.of("品牌A"));
        var result = service.resolve("耳机", List.of(black), List.of("品牌A"));
        // 断言映射结果等于预期值。
        assertThat(result.outcome()).isEqualTo("MAPPED"); assertThat(result.categoryId()).isEqualTo("7");
        // 核对结果与预期数据完全一致，并保留预期顺序。
        assertThat(result.specs()).containsExactlyEntriesOf(java.util.Map.of("color", "黑色"));
        // 核对结果与预期数据完全一致，并保留预期顺序。
        assertThat(result.excludeBrands()).containsExactly("品牌A");
    }
    // 验证分类缺失或同名歧义均返回明确原因，并拒绝无分类的规格约束。
    @Test void categoryMissingOrAmbiguousNeverChoosesFirst() {
        // 断言拒绝原因等于预期值。
        assertThat(service.resolve("耳机", List.of(), List.of()).reason()).isEqualTo("UNKNOWN_CATEGORY");
        // 为“按名称查找启用叶子分类”指定本场景需要的返回数据。
        when(repository.findLeafCategoryIds("耳机")).thenReturn(List.of(7L, 8L));
        // 断言拒绝原因等于预期值。
        assertThat(service.resolve("耳机", List.of(), List.of()).reason()).isEqualTo("AMBIGUOUS_CATEGORY");
        // 断言拒绝原因等于预期值。
        assertThat(service.resolve(null, List.of(black), List.of()).reason()).isEqualTo("SPEC_REQUIRES_CATEGORY");
    }
    // 验证未知规格、同名规格和非受控文本规格都会拒绝整次映射预览。
    @Test void unknownAmbiguousOrUncontrolledSpecsRejectWholePreview() {
        // 提供分类测试事实，供分类树或导购目录映射用例构造确定输入。
        category();
        // 断言拒绝原因等于预期值。
        assertThat(service.resolve("耳机", List.of(black), List.of()).reason()).isEqualTo("UNKNOWN_SPEC");
        // 构造 Attribute 测试事实，供后续仓储返回或结果比较。
        var attribute = new GuideCatalogRepository.Attribute("color", "OPTION", "[\"黑色\"]");
        // 为“按分类和名称或编码读取规格定义”指定本场景需要的返回数据。
        when(repository.findSkuAttributes(7, "颜色")).thenReturn(List.of(attribute, attribute));
        // 断言拒绝原因等于预期值。
        assertThat(service.resolve("耳机", List.of(black), List.of()).reason()).isEqualTo("AMBIGUOUS_SPEC");
        // 为“按分类和名称或编码读取规格定义”指定本场景需要的返回数据。
        when(repository.findSkuAttributes(7, "颜色")).thenReturn(List.of(new GuideCatalogRepository.Attribute("color", "TEXT", null)));
        // 断言拒绝原因等于预期值。
        assertThat(service.resolve("耳机", List.of(black), List.of()).reason()).isEqualTo("UNCONTROLLED_SPEC");
    }
    // 逐个验证非法选项 JSON，并确认目录中不存在的规格值不会被模型臆造补全。
    @Test void malformedOptionsAndInventedValuesAreRejected() {
        // 提供分类测试事实，供分类树或导购目录映射用例构造确定输入。
        category();
        // 逐个遍历本组边界输入，对每种无效定义或商品状态重复验证同一规则。
        for (var options : List.of("{}", "null", "[]", "[1]", "[\"黑色\",\"黑色\"]", "[\"黑色\"] {}", "broken")) {
            // 为“按分类和名称或编码读取规格定义”指定本场景需要的返回数据。
            when(repository.findSkuAttributes(7, "颜色")).thenReturn(List.of(new GuideCatalogRepository.Attribute("color", "OPTION", options)));
            // 断言拒绝原因等于预期值。
            assertThat(service.resolve("耳机", List.of(black), List.of()).reason()).as(options).isEqualTo("INVALID_CATALOG_DEFINITION");
        }
        // 为“按分类和名称或编码读取规格定义”指定本场景需要的返回数据。
        when(repository.findSkuAttributes(7, "颜色")).thenReturn(List.of(new GuideCatalogRepository.Attribute("color", "OPTION", "[\"白色\"]")));
        // 断言拒绝原因等于预期值。
        assertThat(service.resolve("耳机", List.of(black), List.of()).reason()).isEqualTo("UNKNOWN_SPEC_VALUE");
    }
    // 验证同一规格轴的别名冲突和品牌名称歧义不能通过覆盖已有值来忽略。
    @Test void duplicateAxisAliasesAndAmbiguousBrandsCannotSilentlyOverwrite() {
        // 提供分类测试事实，供分类树或导购目录映射用例构造确定输入。
        category(); color();
        // 为“按分类和名称或编码读取规格定义”指定本场景需要的返回数据。
        when(repository.findSkuAttributes(7, "color")).thenReturn(List.of(new GuideCatalogRepository.Attribute("color", "OPTION", "[\"白色\"]")));
        // 断言拒绝原因等于预期值。
        assertThat(service.resolve("耳机", List.of(black, new GuideCatalogMappingService.Spec("color", "白色")), List.of()).reason()).isEqualTo("CONFLICTING_SPEC");
        // 断言拒绝原因等于预期值。
        assertThat(service.resolve("耳机", List.of(), List.of("品牌A")).reason()).isEqualTo("UNKNOWN_BRAND");
        // 为“按名称匹配当前品牌”指定本场景需要的返回数据。
        when(repository.findBrandNames("品牌A")).thenReturn(List.of("品牌A", "品牌A"));
        // 断言拒绝原因等于预期值。
        assertThat(service.resolve("耳机", List.of(), List.of("品牌A")).reason()).isEqualTo("AMBIGUOUS_BRAND");
    }
    // 验证增量约束可复用已确认分类解析规格名称，同时拒绝不存在或发生歧义的分类事实。
    @Test void incrementCanResolveSpecNamesAgainstConfirmedCategoryWithoutModelInventedIds(){
        // 提供分类测试事实，供分类树或导购目录映射用例构造确定输入。
        category();color();when(repository.findCategoryNames(7)).thenReturn(List.of("耳机"));
        // 核对规格编码到选项值的映射与真实目录定义一致。
        assertThat(service.resolveIncrement("7",null,List.of(black),List.of()).specs()).containsEntry("color","黑色");
        // 断言拒绝原因等于预期值。
        assertThat(service.resolveIncrement("8",null,List.of(black),List.of()).reason()).isEqualTo("UNKNOWN_CATEGORY");
        // 为“按名称查找启用叶子分类”指定本场景需要的返回数据。
        when(repository.findLeafCategoryIds("耳机")).thenReturn(List.of(9L));
        // 断言拒绝原因等于预期值。
        assertThat(service.resolveIncrement("7",null,List.of(),List.of()).reason()).isEqualTo("AMBIGUOUS_CATEGORY");
    }
    // 验证名称不规范、约束数量超限等请求在访问目录数据库前即被拒绝。
    @Test void invalidRequestsAreRejectedBeforeDatabaseAccess() {
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.resolve(" 耳机", List.of(), List.of())).isInstanceOf(IllegalArgumentException.class);
        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> service.resolve(null, java.util.Collections.nCopies(11, black), List.of())).isInstanceOf(IllegalArgumentException.class);
        // 确认列出的依赖完全未被调用，证明失败在对应业务访问之前发生。
        verifyNoInteractions(repository);
    }
    // 验证移除规格只需唯一有效的规格轴引用，未知、歧义或非法编码均不能生成引用。
    @Test void specificationRemovalReferencesRequireOneExactValidAxisWithoutInventingAValue(){
        // 断言拒绝原因等于预期值。
        assertThat(service.resolveSpecificationReference("7","颜色").reason()).isEqualTo("UNKNOWN_SPEC");color();
        // 断言编码等于预期值。
        assertThat(service.resolveSpecificationReference("7","颜色").code()).isEqualTo("color");
        // 构造 Attribute 测试事实，供后续仓储返回或结果比较。
        var a=new GuideCatalogRepository.Attribute("color","OPTION","[]");when(repository.findSkuAttributes(7,"颜色")).thenReturn(List.of(a,a));
        // 断言拒绝原因等于预期值。
        assertThat(service.resolveSpecificationReference("7","颜色").reason()).isEqualTo("AMBIGUOUS_SPEC");
        // 为“按分类和名称或编码读取规格定义”指定本场景需要的返回数据。
        when(repository.findSkuAttributes(7,"颜色")).thenReturn(List.of(new GuideCatalogRepository.Attribute("bad code","OPTION","[]")));
        // 断言拒绝原因等于预期值。
        assertThat(service.resolveSpecificationReference("7","颜色").reason()).isEqualTo("INVALID_CATALOG_DEFINITION");
    }
}
