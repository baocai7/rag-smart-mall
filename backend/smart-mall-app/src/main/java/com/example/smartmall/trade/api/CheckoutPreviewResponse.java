package com.example.smartmall.trade.api;

import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.trade.application.CheckoutPreviewResult;
import com.example.smartmall.trade.domain.CartLine;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record CheckoutPreviewResponse(
        boolean ready,
        String previewToken,
        Instant expiresAt,
        String addressId,
        String goodsAmount,
        String freightAmount,
        String payAmount,
        List<Item> items,
        List<InvalidLine> invalidLines) {

    static CheckoutPreviewResponse from(CheckoutPreviewResult result) {
        return new CheckoutPreviewResponse(
                result.ready(),
                result.previewToken(),
                result.expiresAt(),
                Long.toUnsignedString(result.addressId()),
                result.goodsAmount().toPlainString(),
                result.freightAmount().toPlainString(),
                result.payAmount().toPlainString(),
                result.items().stream().map(Item::from).toList(),
                result.invalidLines().stream().map(InvalidLine::from).toList());
    }

    public record Item(
            String productId,
            String skuId,
            String title,
            String cover,
            String specsText,
            String unitPrice,
            int quantity,
            String amount,
            long availableQuantity,
            String validity) {

        private static Item from(CartLine line) {
            BigDecimal amount = line.currentPrice()
                    .multiply(BigDecimal.valueOf(line.quantity()));
            String specsText = line.specs().entrySet().stream()
                    .map(entry -> entry.getKey() + ": " + entry.getValue())
                    .collect(Collectors.joining(" / "));
            return new Item(
                    Long.toUnsignedString(line.productId()),
                    Long.toUnsignedString(line.skuId()),
                    line.title(),
                    line.coverFileId() == null
                            ? ""
                            : ApiPaths.BASE + "/files/"
                                    + Long.toUnsignedString(line.coverFileId()) + "/content",
                    specsText,
                    line.currentPrice().toPlainString(),
                    line.quantity(),
                    amount.toPlainString(),
                    line.availableQuantity(),
                    line.validity().name());
        }
    }

    public record InvalidLine(
            String cartLineId,
            String skuId,
            String code,
            String message) {

        private static InvalidLine from(CheckoutPreviewResult.InvalidLine invalidLine) {
            String skuId = Long.toUnsignedString(invalidLine.skuId());
            return new InvalidLine(skuId, skuId, invalidLine.code(), invalidLine.message());
        }
    }
}
