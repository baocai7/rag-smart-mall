// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;
// 引入UUID，提供集合、白名单、标识或基础数据工具。
import java.util.UUID;
// 管理员清理申请，明确绑定请求幂等键、源任务、物理索引、UUID和候选指纹，并要求DELETE_INDEX确认词。
public record ProductCleanupCommand(UUID requestId,long sourceJobId,String physicalIndex,String indexUuid,String candidateFingerprint,String confirmation){
    // 把清理申请严格绑定到幂等键、来源任务、精确索引名、UUID与预览指纹。
    public ProductCleanupCommand{
        // 请求ID必须存在、来源任务ID为正，物理索引必须属于规范商品代际命名结构。
        if(requestId==null||sourceJobId<=0||physicalIndex==null||physicalIndex.length()>255||!physicalIndex.matches("[a-z0-9][a-z0-9_-]*_product_v[1-9][0-9]*")
                // UUID和64位候选指纹必须合法，并显式提供DELETE_INDEX确认词。
                ||indexUuid==null||!indexUuid.matches("[A-Za-z0-9_-]{1,128}")||candidateFingerprint==null||!candidateFingerprint.matches("[a-f0-9]{64}")||!"DELETE_INDEX".equals(confirmation))throw new IllegalArgumentException("Invalid confirmed product index deletion.");
    }
}
