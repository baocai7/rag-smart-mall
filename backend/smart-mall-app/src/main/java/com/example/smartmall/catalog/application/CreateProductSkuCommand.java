package com.example.smartmall.catalog.application;

import java.util.List;

public record CreateProductSkuCommand(
        String skuCode,
        String barcode,
        List<ProductSkuSpecCommand> specs,
        String salePrice,
        String marketPrice,
        Integer weightGrams,
        Boolean enabled,
        Integer sortOrder,
        long expectedProductVersion,
        long actorUserId) {
}
