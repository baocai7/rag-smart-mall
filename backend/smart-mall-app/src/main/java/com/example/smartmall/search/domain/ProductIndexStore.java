// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

/** Version-aware write boundary for the rebuildable product search index. */
// 支持版本防护的商品索引写入端口，区分实际应用、同版本重放和已被更新版本覆盖。
public interface ProductIndexStore {

    // 声明或传递contract（索引契约）、document（待写入或读回的搜索文档），保持调用参数与当前业务范围一致。
    WriteOutcome upsert(ProductSearchIndexContract contract, ProductIndexDocument document);

    // 声明或传递contract（索引契约）、productId（商品标识）、targetVersion（事件目标业务版本），保持调用参数与当前业务范围一致。
    WriteOutcome delete(ProductSearchIndexContract contract, String productId, long targetVersion);

    // 固定枚举含义：APPLIED：本次实际写入且读回一致；REPLAYED：同版本同内容重复写入；STALE：ES已有更高版本。
    enum WriteOutcome { APPLIED, REPLAYED, STALE }
}
