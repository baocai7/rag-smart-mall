// 声明 com.example.smartmall.mcp.domain 包，归属领域契约层，描述数据与接口。
package com.example.smartmall.mcp.domain;

// 携带配送预估需要的地区编码和 SKU 标识。
public record DeliveryEstimateCommand(String regionCode, long skuId) {
}
