package com.example.smartmall.trade.api;

import com.example.smartmall.trade.domain.CartLine;
import com.example.smartmall.trade.domain.CartSnapshot;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record CartResponse(
        List<Item> items,
        Summary summary) {

    public static CartResponse from(CartSnapshot cart) {
        List<Item> items = cart.items().stream().map(Item::from).toList();
        int totalQuantity = cart.items().stream().mapToInt(CartLine::quantity).sum();
        int selectedQuantity = cart.items().stream()
                .filter(CartLine::selected)
                .mapToInt(CartLine::quantity)
                .sum();
        BigDecimal selectedAmount = cart.items().stream()
                .filter(line -> line.selected() && line.valid())
                .map(line -> line.currentPrice().multiply(BigDecimal.valueOf(line.quantity())))
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        boolean hasInvalidSelectedItems = cart.items().stream()
                .anyMatch(line -> line.selected() && !line.valid());
        return new CartResponse(items, new Summary(
                items.size(),
                totalQuantity,
                selectedQuantity,
                selectedAmount.toPlainString(),
                hasInvalidSelectedItems));
    }

    public record Item(
            String productId,
            String skuId,
            String title,
            String skuCode,
            Map<String, String> specs,
            String cover,
            int quantity,
            boolean selected,
            String currentPrice,
            long availableQuantity,
            String lineAmount,
            boolean valid,
            String validity) {

        private static Item from(CartLine line) {
            BigDecimal lineAmount = line.currentPrice()
                    .multiply(BigDecimal.valueOf(line.quantity()));
            return new Item(
                    Long.toUnsignedString(line.productId()),
                    Long.toUnsignedString(line.skuId()),
                    line.title(),
                    line.skuCode(),
                    line.specs(),
                    line.coverFileId() == null
                            ? ""
                            : "/api/v1/files/"
                                    + Long.toUnsignedString(line.coverFileId())
                                    + "/content",
                    line.quantity(),
                    line.selected(),
                    line.currentPrice().toPlainString(),
                    line.availableQuantity(),
                    lineAmount.toPlainString(),
                    line.valid(),
                    line.validity().name());
        }
    }

    public record Summary(
            int lineCount,
            int totalQuantity,
            int selectedQuantity,
            String selectedAmount,
            boolean hasInvalidSelectedItems) {
    }
}
