// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 列出购物车行有效下架规格禁用缺货和库存不足等判定结果。
public enum CartItemValidity {
    // 在当前参数位置传入商品行可正常结算。
    VALID,
    // 在当前参数位置传入商品已下架或其分类不可售。
    PRODUCT_OFF_SALE,
    // 在当前参数位置传入规格未启用或已删除。
    SKU_DISABLED,
    // 在当前参数位置传入可用库存为零。
    OUT_OF_STOCK,
    // 在当前参数位置传入购买数量超过可用库存。
    INSUFFICIENT_STOCK
}
