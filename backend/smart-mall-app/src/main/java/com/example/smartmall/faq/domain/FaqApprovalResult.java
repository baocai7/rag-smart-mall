// 声明FAQ 审核与知识索引入队结果所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.domain;

// 通过构造器接收FAQ 审核与知识索引入队结果所需依赖，并保存供后续业务调用。
public record FaqApprovalResult(
        // 接收详细地址，供本方法或记录组件使用。
        FaqDetail detail,
        // 接收知识来源 ID，供本方法或记录组件使用。
        long knowledgeSourceId,
        // 接收知识版本 ID，供本方法或记录组件使用。
        long knowledgeVersionId,
        // 接收索引任务 ID，供本方法或记录组件使用。
        long indexJobId,
        // 接收知识索引任务业务编号，供本方法或记录组件使用。
        String indexJobNo) {
}
