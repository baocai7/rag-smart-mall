// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入目录数据持久化访问端口。
import com.example.smartmall.catalog.domain.GuideCatalogRepository;
// 引入严格检查 JSON 尾随内容。
import com.fasterxml.jackson.databind.DeserializationFeature;
// 引入JSON 编解码。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入保持插入顺序的映射。
import java.util.LinkedHashMap;
// 引入有序列表。
import java.util.List;
// 引入键值映射。
import java.util.Map;
// 引入Spring 应用服务注册注解。
import org.springframework.stereotype.Service;
// 引入Spring 事务边界。
import org.springframework.transaction.annotation.Transactional;

/** Read-only catalog preview. Consumers must request confirmation and revalidate before use. */
// 注册为 Spring 应用服务，负责组合目录业务规则。
@Service
// 将用户的类目、规格与排除品牌标签映射到受控目录；只接受唯一匹配的启用数据，规格仅支持已定义的 OPTION 选项，结果仍需用户确认。
public class GuideCatalogMappingService {
    // 目录数据访问端口。
    private final GuideCatalogRepository repository;
    // JSON 文本或序列化工具。
    private final ObjectMapper json;
    // 注入目录数据处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public GuideCatalogMappingService(GuideCatalogRepository repository, ObjectMapper json) {
        // 保存注入的目录数据访问端口、JSON 文本或序列化工具。
        this.repository = repository; this.json = json;
    }

    // 使用只读事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly = true)
    // 把类目、受控规格选项和排除品牌解析为唯一目录实体，任何未知、歧义或冲突都返回拒绝原因。
    public Result resolve(String category, List<Spec> specs, List<String> excludedBrands) {
        // 检查目录标签不含空白和控制字符，并限制规格与排除品牌的数量。
        if (category != null && !label(category) || specs == null || excludedBrands == null
                || specs.size() > 10 || excludedBrands.size() > 10
                || specs.stream().anyMatch(s -> s == null || !label(s.name()) || !label(s.value()))
                || excludedBrands.stream().anyMatch(b -> !label(b))) {
            // 抛出错误：目录映射标签、规格或排除品牌的格式和数量不合法。
            throw new IllegalArgumentException("Invalid catalog mapping request.");
        }
        // 设置类目 ID：空值，表示该可选字段未设置。
        Long categoryId = null;
        // 请求提供类目标签，先查找唯一启用叶子类目。
        if (category != null) {
            // 设置目录匹配结果：按类目标签查找当前启用的叶子类目 ID。
            var matches = repository.findLeafCategoryIds(category);
            // 检测到没有找到当前启用的唯一类目或类目标签有歧义或增量解析改变了类目身份时返回明确拒绝原因。
            if (matches.size() != 1) return rejected(matches.isEmpty() ? "UNKNOWN_CATEGORY" : "AMBIGUOUS_CATEGORY");
            // 设置类目 ID：取得已经完成数量校验的首条结果。
            categoryId = matches.getFirst();
        }
        // 检测到缺少类目时不能解析规格时返回明确拒绝原因。
        if (categoryId == null && !specs.isEmpty()) return rejected("SPEC_REQUIRES_CATEGORY");
        // 设置已映射为属性编码的规格：保持插入顺序的映射。
        Map<String, String> mappedSpecs = new LinkedHashMap<>();
        // 逐项处理规格项，要求每个标签都唯一映射到受控目录定义。
        for (var spec : specs) {
            // 设置目录匹配结果：在指定类目内按名称或编码查找启用的 SKU 规格定义。
            var matches = repository.findSkuAttributes(categoryId, spec.name());
            // 检测到该类目中没有匹配规格轴或该类目中规格轴标签存在歧义时返回明确拒绝原因。
            if (matches.size() != 1) return rejected(matches.isEmpty() ? "UNKNOWN_SPEC" : "AMBIGUOUS_SPEC");
            // 设置属性定义：取得已经完成数量校验的首条结果。
            var attribute = matches.getFirst();
            // 检测到目录属性编码或选项定义不合法时返回明确拒绝原因。
            if (!attribute.code().matches("[A-Za-z0-9_-]{1,64}")) return rejected("INVALID_CATALOG_DEFINITION");
            // Free text/numeric/boolean interpretations require a separate, explicit normalization contract.
            // 检测到自由文本、数值及布尔规格尚无确认规范，拒绝自动解释时返回明确拒绝原因。
            if (!"OPTION".equals(attribute.valueType())) return rejected("UNCONTROLLED_SPEC");
            // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
            try {
                // 选项定义必须存在且 JSON 文本不超过 32000 个字符，拒绝异常目录定义。
                if (attribute.optionJson() == null || attribute.optionJson().length() > 32000) return rejected("INVALID_CATALOG_DEFINITION");
                // 设置允许的属性选项：将存储的 JSON 解析为可检查类型的节点树。
                var options = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(attribute.optionJson());
                // 选项 JSON 必须是非空数组，最多 200 项，防止无界或非选项定义。
                if (!options.isArray() || options.isEmpty() || options.size() > 200) return rejected("INVALID_CATALOG_DEFINITION");
                // 设置用于检查重复值的集合：用于去重的集合。
                var unique = new java.util.HashSet<String>();
                // 逐项处理选项文本，要求每个标签都唯一映射到受控目录定义。
                for (var option : options) {
                    // 每个选项都必须是合法且唯一的文本标签，拒绝控制字符、空白和重复选项。
                    if (!option.isTextual() || !label(option.textValue()) || !unique.add(option.textValue())) return rejected("INVALID_CATALOG_DEFINITION");
                }
                // 检测到规格值不在属性允许的选项内时返回明确拒绝原因。
                if (!unique.contains(spec.value())) return rejected("UNKNOWN_SPEC_VALUE");
            // 捕获此处解析或内部处理异常，并按当前操作约定返回错误。
            } catch (java.io.IOException ex) { return rejected("INVALID_CATALOG_DEFINITION"); }
            // Name and code aliases may resolve to the same axis. Never silently overwrite either proposal.
            // 检测到不同标签映射到同一规格轴，拒绝静默覆盖时返回明确拒绝原因。
            if (mappedSpecs.putIfAbsent(attribute.code(), spec.value()) != null) return rejected("CONFLICTING_SPEC");
        }
        // 设置品牌集合：可按顺序追加的列表。
        var brands = new java.util.ArrayList<String>();
        // 逐项处理品牌名称或记录，要求每个标签都唯一映射到受控目录定义。
        for (var brand : excludedBrands) {
            // 设置目录匹配结果：按品牌标签查找唯一的启用品牌正式名称。
            var matches = repository.findBrandNames(brand);
            // 检测到没有找到匹配的启用品牌或品牌标签存在歧义时返回明确拒绝原因。
            if (matches.size() != 1) return rejected(matches.isEmpty() ? "UNKNOWN_BRAND" : "AMBIGUOUS_BRAND");
            // 检测到排除品牌解析后重复时返回明确拒绝原因。
            if (brands.contains(matches.getFirst())) return rejected("CONFLICTING_BRAND");
            // 收集唯一匹配的品牌正式名称，作为最终排除约束。
            brands.add(matches.getFirst());
        }
        // 返回目录映射状态、拒绝原因及已解析的约束。
        return new Result("MAPPED", null, categoryId == null ? null : categoryId.toString(), Map.copyOf(mappedSpecs), List.copyOf(brands));
    }

    /** Resolve explicit delta labels against the confirmed category when this message omits it. */
    // 使用只读事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly=true)
    // 本轮省略类目时沿用已确认类目解析增量标签，并阻止同名类目导致类目身份发生变化。
    public Result resolveIncrement(String confirmedCategoryId,String explicitCategory,List<Spec> specs,List<String> excludedBrands){
        // 设置类目记录或标签：本轮明确提出的类目标签。
        String category=explicitCategory;
        // 本轮没有明确提出新类目，先从已确认类目 ID 反查名称再解析增量。
        if(category==null && confirmedCategoryId!=null){
            // 记录标识。
            long id;
            // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
            try{id=Long.parseLong(confirmedCategoryId);if(id<=0)throw new NumberFormatException();}
            // 把整数、金额的格式或精度问题转换为参数校验错误。
            catch(NumberFormatException ex){throw new IllegalArgumentException("Invalid confirmed category.");}
            // 设置已确认类目当前对应的名称列表：按类目 ID 反查当前启用的正式名称。
            var names=repository.findCategoryNames(id);
            // 检测到没有找到当前启用的唯一类目时返回明确拒绝原因。
            if(names.size()!=1)return rejected("UNKNOWN_CATEGORY");
            // 设置类目记录或标签：取得已经完成数量校验的首条结果。
            category=names.getFirst();
        }
        // 设置本次组装的结果：把类目、受控规格选项和排除品牌解析为唯一目录实体，任何未知、歧义或冲突都返回拒绝原因。
        var result=resolve(category,specs,excludedBrands);
        // 沿用类目名称解析后得到不同 ID，返回类目歧义而不悄悄替换已确认身份。
        if(explicitCategory==null && !java.util.Objects.equals(confirmedCategoryId,result.categoryId()) && "MAPPED".equals(result.outcome()))
            // 返回构建带拒绝原因的目录映射结果，并清空可执行的类目、规格和品牌数据。
            return rejected("AMBIGUOUS_CATEGORY");
        // 返回已经完成目录唯一性与约束校验的解析结果。
        return result;
    }

    /** Only resolves an axis reference; removal still requires membership in the confirmed specification map. */
    // 使用只读事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly=true)
    // 只解析类目下唯一的规格轴编码；是否可移除仍由调用方对已确认规格检查。
    public SpecificationReference resolveSpecificationReference(String categoryId,String label){
        // 检测到该类目中没有匹配规格轴时返回明确拒绝原因。
        if(categoryId==null || !categoryId.matches("[1-9][0-9]{0,18}") || !label(label))return new SpecificationReference("UNKNOWN_SPEC",null);
        // 设置属性集合：在指定类目内按名称或编码查找启用的 SKU 规格定义。
        var attributes=repository.findSkuAttributes(Long.parseLong(categoryId),label);
        // 规格轴匹配数不是一条时，区分未知规格与名称歧义，不返回可执行编码。
        if(attributes.size()!=1)return new SpecificationReference(attributes.isEmpty()?"UNKNOWN_SPEC":"AMBIGUOUS_SPEC",null);
        // 设置业务编码：取得已经完成数量校验的首条结果。
        String code=attributes.getFirst().code();
        // 检测到目录属性编码或选项定义不合法时返回明确拒绝原因。
        if(!code.matches("[A-Za-z0-9_-]{1,64}"))return new SpecificationReference("INVALID_CATALOG_DEFINITION",null);
        // 返回规格轴编码或无法唯一解析的原因。
        return new SpecificationReference(null,code);
    }
    // 定义规格轴编码或无法唯一解析的原因。
    public record SpecificationReference(String reason,String code) { }

    // 要求目录标签非空、长度有限、两端无空白且不含控制字符。
    private static boolean label(String value) {
        // 要求目录标签非空、长度有限、两端无空白且不含控制字符。
        return value != null && !value.isBlank() && value.length() <= 128 && value.equals(value.trim())
                && value.codePoints().noneMatch(Character::isISOControl);
    }
    // 构建带拒绝原因的目录映射结果，并清空可执行的类目、规格和品牌数据。
    private Result rejected(String reason) { return new Result("REJECTED", reason, null, Map.of(), List.of()); }
    // 定义用户提出的规格轴标签和值。
    public record Spec(String name, String value) { }
    // 定义目录映射状态、拒绝原因及已解析的约束。
    public record Result(String outcome, String reason, String categoryId, Map<String, String> specs, List<String> excludeBrands) { }
}
