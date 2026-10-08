package com.example.smartmall.mcp.domain;

public interface DeliveryEstimateRepository {

    boolean hasAvailableSkuInRegion(String regionCode, long skuId);
}
