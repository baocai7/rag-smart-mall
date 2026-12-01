// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入显式表达可能不存在的结果。
import java.util.Optional;
// 引入有序列表。
import java.util.List;
// 引入键值映射。
import java.util.Map;
// 引入精确金额和数值处理。
import java.math.BigDecimal;

// 定义商品持久化访问契约，将业务规则与具体 JDBC 实现分离。
public interface PublicProductRepository {

    // 按筛选条件计算总数并读取当前页商品摘要。
    PublicProductPage findPage(PublicProductQuery query);

    // 读取未删除的商品主体，再补齐媒体、SKU 与规格轴等详情。
    Optional<PublicProductDetail> findDetail(long productId);

    // 仅从指定候选商品 ID 中读取公开可见的商品摘要。
    List<PublicProductSummary> findSummariesByIds(List<Long> productIds);

    // 仅回查指定候选，要求同一个 SKU 同时满足预算、规格和库存条件，再选每商品价格最低的合格 SKU。
    List<PublicProductSummary> findGuideEligibleByIds(List<Long> productIds, String categoryId,
            // 导购预算下限。
            BigDecimal budgetMin, BigDecimal budgetMax, Map<String, String> specs,
            // 需要排除的品牌名称。
            List<String> excludeBrands, boolean onlyInStock);
}
