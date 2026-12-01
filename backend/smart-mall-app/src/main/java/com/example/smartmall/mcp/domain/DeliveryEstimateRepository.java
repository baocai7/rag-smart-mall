// 声明 com.example.smartmall.mcp.domain 包，归属领域契约层，描述数据与接口。
package com.example.smartmall.mcp.domain;

// 定义按地区确认 SKU 可售库存是否存在的查询契约。
public interface DeliveryEstimateRepository {

    // 判断指定地区是否存在启用 SKU、在售商品、启用仓库及大于零的可用库存。
    boolean hasAvailableSkuInRegion(String regionCode, long skuId);
}
