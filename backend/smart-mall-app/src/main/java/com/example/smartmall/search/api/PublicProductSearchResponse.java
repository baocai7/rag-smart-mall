package com.example.smartmall.search.api;

import com.example.smartmall.search.application.PublicProductSearchResult;
import java.math.RoundingMode;
import java.util.List;

public record PublicProductSearchResponse(List<Item> items, long total, boolean totalIsExact,
        int page, int size, boolean hasNext, String mode, boolean degraded, String message,
        String degradationReason, boolean indexStale) {
    public static PublicProductSearchResponse from(PublicProductSearchResult result) {
        return new PublicProductSearchResponse(result.items().stream().map(item -> new Item(
                item.card().id(), item.card().title(), item.card().brand(),
                item.priceHint().setScale(2, RoundingMode.UNNECESSARY).toPlainString(), item.card().cover(), true,
                item.card().categoryId(), item.card().categoryName(), item.card().subtitle(),
                item.card().defaultSkuId(), item.stockAvailable())).toList(), result.total(), result.totalIsExact(),
                result.page(), result.size(), result.hasNext(), result.mode(), result.degraded(),
                result.degraded() ? "语义检索暂不可用，已展示关键词结果。" : result.indexStale()
                        ? "商品索引正在同步，已过滤失效商品。" : "",
                result.degradationReason(), result.indexStale());
    }

    public record Item(String id, String title, String brand, String price, String cover, boolean onSale,
            String categoryId, String categoryName, String subtitle, String defaultSkuId,
            boolean stockAvailable) { }
}
