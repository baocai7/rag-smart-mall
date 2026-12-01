// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeVersionActionResult：版本变更后的生效状态、知识源新乐观锁版本及被替换版本。
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionResult;

// 对外响应结构：KnowledgeVersionAction；标识以接口约定格式输出。
public record KnowledgeVersionActionResponse(String versionId, String sourceId, String status,
        // 声明或接收 sourceVersion：知识源乐观锁版本；replacedVersionId：被替换的旧生效版本标识。
        int sourceVersion, String replacedVersionId) {
    // 将领域结果转换为对外响应，按接口约定处理标识和诊断。
    public static KnowledgeVersionActionResponse from(KnowledgeVersionActionResult result) {
        // 返回将标识转换为无符号十进制文本。
        return new KnowledgeVersionActionResponse(Long.toUnsignedString(result.versionId()),
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段将领域结果转换为对外响应，按接口约定处理标识和诊断。
                Long.toUnsignedString(result.sourceId()), result.status(), result.sourceVersion(),
                // 传入本次处理结果的被替换的旧生效版本标识，供当前对象映射或边界校验使用。
                result.replacedVersionId() == null ? null : Long.toUnsignedString(result.replacedVersionId()));
    }
}
