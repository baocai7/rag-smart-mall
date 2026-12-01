// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeSourceSummary：知识源基础信息、乐观锁版本和内容版本统计。
import com.example.smartmall.knowledge.domain.KnowledgeSourceSummary;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;

// 对外响应结构：KnowledgeSource；标识以接口约定格式输出。
public record KnowledgeSourceResponse(
        // 声明或接收 id：记录标识。
        String id,
        // 声明或接收 sourceCode：知识源业务编码。
        String sourceCode,
        // 声明或接收 productId：关联商品标识。
        String productId,
        // 声明或接收 sourceType：知识源类型。
        String sourceType,
        // 声明或接收 title：知识标题。
        String title,
        // 声明或接收 description：知识源说明。
        String description,
        // 声明或接收 status：业务状态。
        String status,
        // 声明或接收 version：版本信息。
        int version,
        // 声明或接收 versionCount：知识源历史版本数量。
        long versionCount,
        // 声明或接收 activeVersionNo：当前生效内容版本号。
        Integer activeVersionNo,
        // 声明或接收 updatedAt：最近更新时间。
        LocalDateTime updatedAt) {

    // 将领域结果转换为对外响应，按接口约定处理标识和诊断。
    public static KnowledgeSourceResponse from(KnowledgeSourceSummary source) {
        // 返回KnowledgeSourceResponse 数据。
        return new KnowledgeSourceResponse(
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段将领域结果转换为对外响应，按接口约定处理标识和诊断。
                Long.toUnsignedString(source.id()),
                // 传入来源数据的知识源业务编码，供当前对象映射或边界校验使用。
                source.sourceCode(),
                // 传入来源数据的关联商品标识，供当前对象映射或边界校验使用。
                source.productId() == null ? null : Long.toUnsignedString(source.productId()),
                // 传入来源数据的知识源类型，供当前对象映射或边界校验使用。
                source.sourceType(),
                // 传入来源数据的知识标题，供当前对象映射或边界校验使用。
                source.title(),
                // 传入来源数据的知识源说明，供当前对象映射或边界校验使用。
                source.description(),
                // 传入来源数据的业务状态，供当前对象映射或边界校验使用。
                source.status(),
                // 传入来源数据的版本信息，供当前对象映射或边界校验使用。
                source.version(),
                // 传入来源数据的知识源历史版本数量，供当前对象映射或边界校验使用。
                source.versionCount(),
                // 传入来源数据的当前生效内容版本号，供当前对象映射或边界校验使用。
                source.activeVersionNo(),
                // 传入来源数据的最近更新时间，供当前对象映射或边界校验使用。
                source.updatedAt());
    }
}
