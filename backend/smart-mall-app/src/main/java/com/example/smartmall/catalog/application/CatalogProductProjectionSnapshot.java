// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入显式表达可能不存在的结果。
import java.util.Optional;

/** The latest catalog version and its searchable view are read in one consistent transaction. */
// 绑定商品 ID、当前版本与可选索引视图，校验快照身份和版本一致性；无视图表示该版本不应进入公开搜索。
public record CatalogProductProjectionSnapshot(long productId, long version,
        // 商品记录。
        Optional<CatalogProductIndexView> product) {
    // 在记录构造入口校验字段与版本一致性，拒绝无法安全传递的目录数据。
    public CatalogProductProjectionSnapshot {
        // 快照 ID、版本、可选视图必须有效，并与内嵌商品视图保持一致。
        if (productId <= 0 || version < 0 || version == Long.MAX_VALUE || product == null
                // 向当前命令、记录或响应传入isPresent、get。
                || (product.isPresent() && (product.get().id() != productId || product.get().version() != version))) {
            // 抛出错误：商品投影身份、版本或内嵌视图不一致。
            throw new IllegalArgumentException("Catalog projection identity or version is inconsistent.");
        }
    }
}
