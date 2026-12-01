// 搜索模块HTTP接口与响应模型所在包。
package com.example.smartmall.search.api;

// 引入PublicProductSearchResult，用于公开搜索应用结果，组合当前目录卡片与索引价格/库存提示，携带总数精确性、降级和索引过期标记。
import com.example.smartmall.search.application.PublicProductSearchResult;
// 引入RoundingMode，精确表示金额或检查无符号ID范围。
import java.math.RoundingMode;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

// 公开商品搜索响应，组合卡片、搜索提示、分页、降级和索引过期信息，不暴露内部向量或存储细节。
public record PublicProductSearchResponse(List<Item> items, long total, boolean totalIsExact,
        // 声明或传递page（页码或单路结果页）、size（每页条数）、hasNext（是否还有下一页）、mode（实际检索模式）、degraded（当日降级次数或当前是否降级），保持调用参数与当前业务范围一致。
        int page, int size, boolean hasNext, String mode, boolean degraded, String message,
        // 声明或传递degradationReason（降级原因）、indexStale（索引结果是否被目录事实剔除），保持调用参数与当前业务范围一致。
        String degradationReason, boolean indexStale) {
    // 把应用或领域结果转换为HTTP响应模型，标识转字符串避免前端整数精度损失。
    public static PublicProductSearchResponse from(PublicProductSearchResult result) {
        // 返回公开商品搜索响应对象。
        return new PublicProductSearchResponse(result.items().stream().map(item -> new Item(
                // 传递当前目录商品卡片、业务标识、商品标题、品牌名称筛选，用于当前结果组装或下一步核验。
                item.card().id(), item.card().title(), item.card().brand(),
                // 传递当前目录商品卡片，用于当前结果组装或下一步核验。
                item.priceHint().setScale(2, RoundingMode.UNNECESSARY).toPlainString(), item.card().cover(), true,
                // 传递当前目录商品卡片、类目标识、商品副标题，用于当前结果组装或下一步核验。
                item.card().categoryId(), item.card().categoryName(), item.card().subtitle(),
                // 传递当前目录商品卡片、索引库存提示、检索总数、总数是否精确，用于当前结果组装或下一步核验。
                item.card().defaultSkuId(), item.stockAvailable())).toList(), result.total(), result.totalIsExact(),
                // 比较可选页码，允许双方同时为空，其余情况必须是相同整数。
                result.page(), result.size(), result.hasNext(), result.mode(), result.degraded(),
                // 传递当日降级次数或当前是否降级、索引结果是否被目录事实剔除，用于当前结果组装或下一步核验。
                result.degraded() ? "语义检索暂不可用，已展示关键词结果。" : result.indexStale()
                        ? "商品索引正在同步，已过滤失效商品。" : "",
                // 传递降级原因、索引结果是否被目录事实剔除，用于当前结果组装或下一步核验。
                result.degradationReason(), result.indexStale());
    }

    // 本批结果或重建清单的一条数据。
    public record Item(String id, String title, String brand, String price, String cover, boolean onSale,
            // 声明或传递categoryId（类目标识）、subtitle（商品副标题），保持调用参数与当前业务范围一致。
            String categoryId, String categoryName, String subtitle, String defaultSkuId,
            // 声明或传递stockAvailable（索引库存提示），保持调用参数与当前业务范围一致。
            boolean stockAvailable) { }
}
