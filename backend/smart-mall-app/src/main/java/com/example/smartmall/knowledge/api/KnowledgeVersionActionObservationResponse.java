// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeVersionActionObservation：历史提交回执及另外观测到的当前源版本和内容状态。
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionObservation;
// 引入 OffsetDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.OffsetDateTime;
// 引入 ZoneOffset：UTC 时间、时长和租约截止时间计算。
import java.time.ZoneOffset;

// 声明 @com.fasterxml.jackson.annotation.JsonInclude 注解所约定的框架绑定或校验行为。
@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS)
// 对外响应结构：历史提交回执及另外观测到的当前源版本和内容状态；标识以接口约定格式输出。
public record KnowledgeVersionActionObservationResponse(String observation, Receipt receipt,
        // 声明或接收 observedVersionStatus：当前观测到的版本状态；observedSourceVersion：当前观测到的知识源版本。
        String observedVersionStatus, int observedSourceVersion) {
    // 精确操作的持久回执或对外确认结果。
    public record Receipt(String auditId, OffsetDateTime recordedAt, KnowledgeVersionActionResponse result) {
    }
    // 将领域结果转换为对外响应，按接口约定处理标识和诊断。
    public static KnowledgeVersionActionObservationResponse from(KnowledgeVersionActionObservation value) {
        // 计算并保存 receipt（可持久验证的历史提交回执）：待校验值的可持久验证的历史提交回执。
        var receipt = value.receipt();
        // 返回KnowledgeVersionActionObservationResponse 数据。
        return new KnowledgeVersionActionObservationResponse(value.observation(), receipt == null ? null : new Receipt(
                // 使用 Long 的 toString 处理当前参数，结果用于本段将领域结果转换为对外响应，按接口约定处理标识和诊断。
                Long.toString(receipt.auditId()), receipt.recordedAt().atOffset(ZoneOffset.UTC),
                // 传入KnowledgeVersionActionResponse的分页切片起始下标，供当前对象映射或边界校验使用。
                KnowledgeVersionActionResponse.from(receipt.result())), value.observedVersionStatus(), value.observedSourceVersion());
    }
}
