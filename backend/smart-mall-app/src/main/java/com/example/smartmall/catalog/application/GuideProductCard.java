package com.example.smartmall.catalog.application;

import java.math.BigDecimal;

/** The default SKU and displayed price both refer to the same currently eligible SKU. */
public record GuideProductCard(PublicProductCard product, BigDecimal matchingPrice) { }
