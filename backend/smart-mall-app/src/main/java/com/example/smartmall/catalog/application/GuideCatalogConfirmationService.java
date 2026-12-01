// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入目录数据持久化访问端口。
import com.example.smartmall.catalog.domain.GuideCatalogRepository;
// 引入JSON 编解码。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入固定 UTF-8 文本编码。
import java.nio.charset.StandardCharsets;
// 引入SHA-256 摘要计算。
import java.security.MessageDigest;
// 引入Java 集合与相关基础工具。
import java.util.*;
// 引入Spring 应用服务注册注解。
import org.springframework.stereotype.Service;
// 引入Spring 事务边界。
import org.springframework.transaction.annotation.Transactional;

/** Current semantic catalog proof for a short-lived confirmation; not a catalog lock across HTTP requests. */
// 注册为 Spring 应用服务，负责组合目录业务规则。
@Service
// 根据当前类目、规格定义及品牌实体生成 SHA-256 语义指纹，用于短期确认时检查目录是否变化；该指纹不持有跨请求数据库锁。
public class GuideCatalogConfirmationService {
    // 目录数据访问端口。
    private final GuideCatalogRepository repository;
    // 导购目录映射服务。
    private final GuideCatalogMappingService mapping;
    // JSON 文本或序列化工具。
    private final ObjectMapper json;
    // 注入目录数据处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public GuideCatalogConfirmationService(GuideCatalogRepository repository, GuideCatalogMappingService mapping, ObjectMapper json) {
        // 保存注入的目录数据访问端口、导购目录映射服务、JSON 文本或序列化工具。
        this.repository = repository; this.mapping = mapping; this.json = json;
    }

    // 使用只读事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly = true)
    // 重新验证已确认目录含义，并对当前定义与品牌身份计算稳定的语义指纹。
    public Optional<String> fingerprint(String categoryId, Map<String, String> specs, List<String> brands) {
        // 设置用于目录匹配的标签：空值，表示该可选字段未设置。
        String label = null;
        // 存在类目约束，继续按指定类目读取或校验。
        if (categoryId != null) {
            // 确认类目 ID 必须是最多 19 位的正整数字符串。
            if (!categoryId.matches("[1-9][0-9]{0,18}")) throw new IllegalArgumentException("Invalid categoryId.");
            // 设置匹配到的类目名称：按类目 ID 反查当前启用的正式名称。
            var labels = repository.findCategoryNames(Long.parseLong(categoryId));
            // 类目 ID 没有唯一有效名称，无法建立可靠语义指纹。
            if (labels.size() != 1) return Optional.empty();
            // 设置用于目录匹配的标签：取得已经完成数量校验的首条结果。
            label = labels.getFirst();
        }
        // 按属性编码排序后重新解析已确认的规格与品牌，检查当前目录语义是否仍相同。
        var resolved = mapping.resolve(label, specs.entrySet().stream().sorted(Map.Entry.comparingByKey())
                // 将每条已读取数据转换为所需的目录数据结果结构。
                .map(e -> new GuideCatalogMappingService.Spec(e.getKey(), e.getValue())).toList(), brands);
        // 重新映射必须成功，且类目身份、规格和品牌均与确认内容一致，否则不生成指纹。
        if (!"MAPPED".equals(resolved.outcome()) || !Objects.equals(categoryId, resolved.categoryId())
                || !specs.equals(resolved.specs()) || !brands.equals(resolved.excludeBrands())) return Optional.empty();
        // 设置目录语义证明的内容：可按顺序追加的列表。
        List<Object> proof = new ArrayList<>();
        // 把当前目录的语义或实体身份加入指纹输入，确保变化能被识别。
        proof.add(categoryId); proof.add(label);
        // 逐项处理当前映射键值项，把当前定义和实体身份加入语义证明。
        for (var entry : new TreeMap<>(specs).entrySet()) {
            // 设置属性集合：在指定类目内按名称或编码查找启用的 SKU 规格定义。
            var attributes = repository.findSkuAttributes(Long.parseLong(categoryId), entry.getKey());
            // 规格轴没有唯一当前定义，拒绝生成可用的确认指纹。
            if (attributes.size() != 1) return Optional.empty();
            // 设置属性定义：取得已经完成数量校验的首条结果。
            var attribute = attributes.getFirst();
            // 向当前命令、记录或响应传入业务编码、属性值类型、属性允许选项的 JSON。
            proof.add(List.of(attribute.code(), attribute.valueType(), attribute.optionJson(), entry.getValue()));
        }
        // 逐项处理品牌名称或记录，把当前定义和实体身份加入语义证明。
        for (var brand : brands) {
            // 设置匹配到的实体 ID：按正式品牌名读取当前启用的品牌实体 ID。
            var ids = repository.findBrandIds(brand);
            // 排除品牌没有唯一当前实体，拒绝生成可用的确认指纹。
            if (ids.size() != 1) return Optional.empty();
            // 把当前目录的语义或实体身份加入指纹输入，确保变化能被识别。
            proof.add(List.of(brand, ids.getFirst()));
        }
        // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
        try {
            // 重新验证已确认目录含义，并对当前定义与品牌身份计算稳定的语义指纹。
            return Optional.of(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    // 对规范内容的 UTF-8 字节计算摘要。
                    .digest(json.writeValueAsString(proof).getBytes(StandardCharsets.UTF_8))));
        // 捕获此处解析或内部处理异常，并按当前操作约定返回错误。
        } catch (Exception ex) { throw new IllegalStateException("Catalog confirmation proof is unavailable."); }
    }
}
