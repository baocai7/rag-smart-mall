// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入精确金额和数值处理。
import java.math.BigDecimal;

/** The default SKU and displayed price both refer to the same currently eligible SKU. */
// 保存商品相关的不可变字段，作为目录业务各层之间传递的数据载体。
public record GuideProductCard(PublicProductCard product, BigDecimal matchingPrice) { }
