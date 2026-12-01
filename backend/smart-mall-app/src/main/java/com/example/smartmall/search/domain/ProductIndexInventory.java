// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

/** Read-only observations. Implementations must never create, delete or change aliases. */
// 只读观察具体商品索引的UUID、别名和当前读代际，不包含创建、删除或切换能力。
public interface ProductIndexInventory {
    // 核验读别名只有一个合法目标且保持既定过滤条件，再解析其索引代际。
    int readGeneration(ProductSearchIndexContract configured);
    // 只读观察索引UUID、别名或发布指向，供后续身份和状态保护使用。
    Observation inspect(ProductSearchIndexContract index);
    // 本次只读获取的索引或文档元数据观察。
    record Observation(boolean present,String indexUuid,boolean hasAliases){
        // 校验索引观察的存在标记与UUID、别名信息一致。
        public Observation{
            // 存在的索引必须带合法UUID；缺失索引既不能带UUID，也不能声称仍有别名。
            if(present&&(indexUuid==null||!indexUuid.matches("[A-Za-z0-9_-]{1,128}"))||!present&&(indexUuid!=null||hasAliases))
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalArgumentException("Invalid product index inventory observation.");
        }
    }
}
