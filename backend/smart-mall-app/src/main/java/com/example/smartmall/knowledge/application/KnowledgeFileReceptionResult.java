// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 文件接收后分配的知识源、内容版本、文件和索引任务回执。
public record KnowledgeFileReceptionResult(
        // 声明或接收 sourceId：知识源标识。
        long sourceId,
        // 声明或接收 versionId：知识版本标识。
        long versionId,
        // 声明或接收 versionNo：知识内容版本序号。
        int versionNo,
        // 声明或接收 fileId：文件标识。
        long fileId,
        // 声明或接收 jobId：索引任务标识。
        long jobId,
        // 声明或接收 jobNo：索引任务业务编号。
        String jobNo,
        // 声明或接收 status：业务状态。
        String status) {
}
