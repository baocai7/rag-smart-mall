package com.example.smartmall.catalog.application;

import java.util.List;

public record ReplaceProductSkuCommand(
        String skuCode,
        String barcode,
        List<ProductSkuSpecCommand> specs,
        String salePrice,
        String marketPrice,
        int weightGrams,
        boolean enabled,
        int sortOrder,
        long expectedVersion,
        long expectedProductVersion,
        long actorUserId) {
}
