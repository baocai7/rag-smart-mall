// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;
/** Irreversible operation for an exact known index incarnation, never a wildcard or alias. */
// 对明确物理索引和预期UUID执行删除的端口，受保护的索引身份或别名变化必须拒绝删除。
public interface ProductIndexRemoval {
    // 对精确物理索引及UUID进行最后身份防护，删除后重新观察确认缺失。
    Result remove(ProductSearchIndexContract index,String expectedUuid);
    // 固定枚举含义：DELETE_CONFIRMED：本次删除获确认且后续观察缺失；ABSENT_CONFIRMED：原授权目标已确定不存在。
    enum Result{DELETE_CONFIRMED,ABSENT_CONFIRMED}
    // 目标索引身份或别名受保护时抛出的固定异常。
    final class Protected extends RuntimeException{
        // 固定Java异常序列化版本，避免编译器为类结构推导不稳定版本号。
        private static final long serialVersionUID=1L;
        // 以固定INDEX_IDENTITY_OR_ALIAS_CHANGED错误拒绝受保护索引；调用方据此进入重新审阅状态。
        public Protected(){super("INDEX_IDENTITY_OR_ALIAS_CHANGED");}
    }
}
