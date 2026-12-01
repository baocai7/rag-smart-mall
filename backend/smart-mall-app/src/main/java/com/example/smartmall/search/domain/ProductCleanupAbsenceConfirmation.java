// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;
/** Observation-only confirmation about the originally authorized UUID, never new deletion permission. */
// 对原授权索引UUID已不存在的明确确认，绑定当前观察指纹；此输入不授予新的删除权限。
public record ProductCleanupAbsenceConfirmation(String physicalIndex,String indexUuid,String observedIndexUuid,String observationFingerprint,String confirmation){
    // 构造时校验物理索引名、原UUID、可空新UUID、观察指纹和缺失确认词。
    public ProductCleanupAbsenceConfirmation{
        // 物理名必须是规范商品代际索引，原UUID必须存在且符合允许字符集。
        if(physicalIndex==null||physicalIndex.length()>255||!physicalIndex.matches("[a-z0-9][a-z0-9_-]*_product_v[1-9][0-9]*")||indexUuid==null||!indexUuid.matches("[A-Za-z0-9_-]{1,128}")
                // 观察到的UUID可为空但有值时须合法；指纹必须是64位小写摘要，确认词必须为CONFIRM_ORIGINAL_ABSENT。
                ||observedIndexUuid!=null&&!observedIndexUuid.matches("[A-Za-z0-9_-]{1,128}")||observationFingerprint==null||!observationFingerprint.matches("[a-f0-9]{64}")||!"CONFIRM_ORIGINAL_ABSENT".equals(confirmation))throw new IllegalArgumentException("Invalid original-UUID absence confirmation.");
    }
}
