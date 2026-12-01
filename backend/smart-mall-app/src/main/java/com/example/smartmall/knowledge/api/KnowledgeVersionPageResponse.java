// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeVersionPage：封装KnowledgeVersion查询的一页条目、总条数及分页边界。
import com.example.smartmall.knowledge.domain.KnowledgeVersionPage;
// 引入 List：集合、可选值及数据校验。
import java.util.List;

// 对外响应结构：KnowledgeVersionPage；标识以接口约定格式输出。
public record KnowledgeVersionPageResponse(
        // 声明或接收 items：本页返回条目。
        List<KnowledgeVersionResponse> items,
        // 声明或接收 total：总量。
        long total,
        // 声明或接收 page：页码。
        int page,
        // 声明或接收 size：每页条数。
        int size) {

    // 将领域结果转换为对外响应，按接口约定处理标识和诊断。
    public static KnowledgeVersionPageResponse from(KnowledgeVersionPage page) {
        // 返回KnowledgeVersionPageResponse 数据。
        return new KnowledgeVersionPageResponse(
                // 传入页码的本页返回条目，供当前对象映射或边界校验使用。
                page.items().stream().map(KnowledgeVersionResponse::from).toList(),
                // 传入页码的总量，供当前对象映射或边界校验使用。
                page.total(),
                // 传入页码的页码，供当前对象映射或边界校验使用。
                page.page(),
                // 传入页码的每页条数，供当前对象映射或边界校验使用。
                page.size());
    }
}
