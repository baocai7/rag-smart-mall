// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;
// 恢复清理任务时重新确认同一个物理索引、UUID及最新候选指纹，不能沿用旧预览授权。
public record ProductCleanupResumeCommand(String physicalIndex,String indexUuid,String candidateFingerprint,String confirmation){
    // 重新授权仍要求精确物理索引、合法原UUID、最新64位候选指纹及DELETE_INDEX确认词。
    public ProductCleanupResumeCommand{if(physicalIndex==null||physicalIndex.length()>255||!physicalIndex.matches("[a-z0-9][a-z0-9_-]*_product_v[1-9][0-9]*")||indexUuid==null||!indexUuid.matches("[A-Za-z0-9_-]{1,128}")||candidateFingerprint==null||!candidateFingerprint.matches("[a-f0-9]{64}")||!"DELETE_INDEX".equals(confirmation))throw new IllegalArgumentException("Invalid cleanup reauthorization.");}
}
