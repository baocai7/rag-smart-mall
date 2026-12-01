// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

/** Catalog application DTO for bounded search enrichment; no cross-module repository access. */
// 保存商品相关的不可变字段，作为目录业务各层之间传递的数据载体。
public record PublicProductCard(String id, String title, String brand, String cover,
        // 类目 ID。
        String categoryId, String categoryName, String subtitle, String defaultSkuId) { }
