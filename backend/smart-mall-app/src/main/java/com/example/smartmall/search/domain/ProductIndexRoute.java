// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 商品索引当前活跃代际、向量维度、可选在建代际/任务及路由修订号。
public record ProductIndexRoute(int activeGeneration,int embeddingDimensions,
        // 声明或传递buildingGeneration（在建代际）、buildingJobId（在建任务标识）、revision（路由修订号），保持调用参数与当前业务范围一致。
        Integer buildingGeneration,Long buildingJobId,long revision) {
    // 固定活跃代际、维度和修订号；在建代际与任务必须成对出现。
    public ProductIndexRoute {
        // 活跃代际和向量维度为正数，路由修订号非负。
        if(activeGeneration<1 || embeddingDimensions<1 || revision<0
                // 不允许只保存了在建代际或只保存了在建任务，两者必须同时存在或同时为空。
                || (buildingGeneration==null)!=(buildingJobId==null)
                // 新建代际必须大于活跃代际，且关联任务ID必须有效。
                || (buildingGeneration!=null && (buildingGeneration<=activeGeneration || buildingJobId<=0))) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Invalid product index route.");
        }
    }
}
