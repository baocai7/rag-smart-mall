package com.example.smartmall.catalog.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ManagedProductSummary(
        long id,
        String productNo,
        String title,
        String brand,
        Long coverFileId,
        long categoryId,
        String categoryName,
        long skuCount,
        String status,
        int mysqlVersion,
        long esVersion,
        LocalDateTime updatedAt,
        BigDecimal price) {
}
