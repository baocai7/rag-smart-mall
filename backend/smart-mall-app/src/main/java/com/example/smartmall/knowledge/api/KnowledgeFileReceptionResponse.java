// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeFileReceptionResult：文件接收后分配的知识源、内容版本、文件和索引任务回执。
import com.example.smartmall.knowledge.application.KnowledgeFileReceptionResult;

// 对外响应结构：KnowledgeFileReception；标识以接口约定格式输出。
public record KnowledgeFileReceptionResponse(
        // 声明或接收 sourceId：知识源标识。
        String sourceId,
        // 声明或接收 versionId：知识版本标识。
        String versionId,
        // 声明或接收 versionNo：知识内容版本序号。
        int versionNo,
        // 声明或接收 fileId：文件标识。
        String fileId,
        // 声明或接收 jobId：索引任务标识。
        String jobId,
        // 声明或接收 jobNo：索引任务业务编号。
        String jobNo,
        // 声明或接收 status：业务状态。
        String status) {

    // 将领域结果转换为对外响应，按接口约定处理标识和诊断。
    public static KnowledgeFileReceptionResponse from(KnowledgeFileReceptionResult result) {
        // 返回KnowledgeFileReceptionResponse 数据。
        return new KnowledgeFileReceptionResponse(
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段将领域结果转换为对外响应，按接口约定处理标识和诊断。
                Long.toUnsignedString(result.sourceId()),
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段将领域结果转换为对外响应，按接口约定处理标识和诊断。
                Long.toUnsignedString(result.versionId()),
                // 传入本次处理结果的知识内容版本序号，供当前对象映射或边界校验使用。
                result.versionNo(),
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段将领域结果转换为对外响应，按接口约定处理标识和诊断。
                Long.toUnsignedString(result.fileId()),
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段将领域结果转换为对外响应，按接口约定处理标识和诊断。
                Long.toUnsignedString(result.jobId()),
                // 传入本次处理结果的索引任务业务编号，供当前对象映射或边界校验使用。
                result.jobNo(),
                // 传入本次处理结果的业务状态，供当前对象映射或边界校验使用。
                result.status());
    }
}
