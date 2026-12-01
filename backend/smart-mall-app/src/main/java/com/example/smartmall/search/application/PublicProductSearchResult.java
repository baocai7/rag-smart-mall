// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入PublicProductCard，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.PublicProductCard;
// 引入BigDecimal，精确表示金额或检查无符号ID范围。
import java.math.BigDecimal;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

// 公开搜索应用结果，组合当前目录卡片与索引价格/库存提示，携带总数精确性、降级和索引过期标记。
public record PublicProductSearchResult(List<Item> items, long total, boolean totalIsExact,
        // 声明或传递page（页码或单路结果页）、size（每页条数）、hasNext（是否还有下一页）、mode（实际检索模式）、degraded（当日降级次数或当前是否降级）、degradationReason（降级原因），保持调用参数与当前业务范围一致。
        int page, int size, boolean hasNext, String mode, boolean degraded, String degradationReason,
        // 声明或传递indexStale（索引结果是否被目录事实剔除），保持调用参数与当前业务范围一致。
        boolean indexStale) {
    // 创建不可变值对象时规范化输入并校验本模型的不变量，集合使用防御性副本。
    public PublicProductSearchResult { items = List.copyOf(items); }
    // 本批结果或重建清单的一条数据。
    public record Item(PublicProductCard card, BigDecimal priceHint, boolean stockAvailable) { }
}
