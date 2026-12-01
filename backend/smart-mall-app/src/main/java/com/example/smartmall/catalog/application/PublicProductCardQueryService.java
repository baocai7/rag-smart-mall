// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.PublicProductRepository;
// 引入有序列表。
import java.util.List;
// 引入键值映射。
import java.util.Map;
// 引入精确金额和数值处理。
import java.math.BigDecimal;
// 引入Spring 应用服务注册注解。
import org.springframework.stereotype.Service;
// 引入Spring 事务边界。
import org.springframework.transaction.annotation.Transactional;

/** Hydrates at most 100 ES-selected IDs; never a keyword lookup or search fallback. */
// 注册为 Spring 应用服务，负责组合目录业务规则。
@Service
// 根据搜索选定的至多 100 个商品 ID 回查公开卡片；导购入口同时按类目、预算、规格、排除品牌和库存重新校验候选。
public class PublicProductCardQueryService {
    // 目录数据访问端口。
    private final PublicProductRepository repository;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public PublicProductCardQueryService(PublicProductRepository repository) { this.repository = repository; }

    // 使用只读事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly = true)
    // 仅按已有候选 ID 回查公开商品卡片，并将文件 ID 转为封面访问地址。
    public List<PublicProductCard> findByIds(List<Long> productIds) {
        // 限制候选集合最多 100 个且每个 ID 为正数，防止无界回查。
        if (productIds == null || productIds.size() > 100
                || productIds.stream().anyMatch(id -> id == null || id <= 0)) {
            // 抛出错误：卡片回查只接受最多 100 个正数候选 ID。
            throw new IllegalArgumentException("Card enrichment requires at most 100 positive IDs.");
        }
        // 候选 ID 列表为空，直接返回空列表，避免扩大到全目录。
        if (productIds.isEmpty()) { return List.of(); }
        // 返回为当前集合建立逐项转换的数据流。
        return repository.findSummariesByIds(productIds.stream().distinct().toList()).stream()
                // 将每条已读取数据转换为所需的商品结果结构。
                .map(item -> new PublicProductCard(Long.toString(item.id()), item.title(), item.brand(),
                        item.coverFileId() == null ? "" : "/api/v1/files/" + item.coverFileId() + "/content",
                        Long.toString(item.categoryId()), item.categoryName(), item.subtitle(),
                        item.defaultSkuId() == null ? null : Long.toString(item.defaultSkuId()))).toList();
    }

    // 使用只读事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly = true)
    // 在已有候选 ID 内重新校验导购约束，返回可用 SKU 及其实际价格。
    public List<GuideProductCard> findGuideEligible(List<Long> productIds, String categoryId,
            // 导购预算下限。
            BigDecimal budgetMin, BigDecimal budgetMax, Map<String, String> specs,
            // 需要排除的品牌名称。
            List<String> excludeBrands, boolean onlyInStock) {
        // 限制候选集合最多 100 个且每个 ID 为正数，防止无界回查。
        if (productIds == null || productIds.size() > 100
                || productIds.stream().anyMatch(id -> id == null || id <= 0)) {
            // 抛出错误：导购回查只接受最多 100 个正数候选 ID。
            throw new IllegalArgumentException("Guide enrichment requires at most 100 positive IDs.");
        }
        // 检查导购类目 ID、预算区间、规格及排除品牌的格式和数量边界。
        if (categoryId != null && !categoryId.matches("[1-9][0-9]{0,18}")
                || !validBudget(budgetMin) || !validBudget(budgetMax)
                || budgetMin != null && budgetMax != null && budgetMin.compareTo(budgetMax) > 0
                || specs == null || specs.size() > 10 || specs.entrySet().stream().anyMatch(e ->
                        // 每个规格编码都必须符合受控字符格式，避免非法 JSON 属性路径。
                        e.getKey() == null || !e.getKey().matches("[A-Za-z0-9_-]{1,64}")
                                || e.getValue() == null || e.getValue().isBlank() || e.getValue().length() > 128)
                || excludeBrands == null || excludeBrands.size() > 10 || excludeBrands.stream()
                        // 拒绝空品牌名及超过 128 字符的排除品牌。
                        .anyMatch(b -> b == null || b.isBlank() || b.length() > 128)) {
            // 抛出错误：导购类目、预算、规格或品牌约束不合法。
            throw new IllegalArgumentException("Invalid guide eligibility constraints.");
        }
        // 候选 ID 列表为空，直接返回空列表，避免扩大到全目录。
        if (productIds.isEmpty()) return List.of();
        // 在已有候选 ID 内重新校验导购约束，返回可用 SKU 及其实际价格。
        return repository.findGuideEligibleByIds(productIds.stream().distinct().toList(), categoryId,
                // 把预算、规格、排除品牌及库存约束一起交给仓储，映射合格商品及实际 SKU 价格。
                budgetMin, budgetMax, specs, excludeBrands, onlyInStock).stream().map(item -> new GuideProductCard(
                        new PublicProductCard(Long.toString(item.id()), item.title(), item.brand(),
                                item.coverFileId() == null ? "" : "/api/v1/files/" + item.coverFileId() + "/content",
                                Long.toString(item.categoryId()), item.categoryName(), item.subtitle(),
                                Long.toString(item.defaultSkuId())), item.price())).toList();
    }

    // 检查导购预算是否为范围内的非负金额，且有效小数位不超过两位。
    private boolean validBudget(BigDecimal value) {
        // 检查导购预算是否为范围内的非负金额，且有效小数位不超过两位。
        return value == null || value.signum() >= 0 && value.stripTrailingZeros().scale() <= 2
                && value.compareTo(new BigDecimal("9999999999.99")) <= 0;
    }
}
