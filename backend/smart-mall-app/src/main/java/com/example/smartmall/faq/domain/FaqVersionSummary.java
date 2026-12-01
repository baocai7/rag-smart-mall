// 声明FAQ 问答版本所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.domain;

// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;

// 通过构造器接收FAQ 问答版本所需依赖，并保存供后续业务调用。
public record FaqVersionSummary(
        // 接收记录 ID，供本方法或记录组件使用。
        long id,
        // 接收递增的内容版本号，供本方法或记录组件使用。
        int versionNo,
        // 接收FAQ 问题正文，供本方法或记录组件使用。
        String question,
        // 接收FAQ 答案正文，供本方法或记录组件使用。
        String answer,
        // 接收状态编码，供本方法或记录组件使用。
        String status,
        // 接收知识版本 ID，供本方法或记录组件使用。
        Long knowledgeVersionId,
        // 接收关联知识版本状态，供本方法或记录组件使用。
        String knowledgeVersionStatus,
        // 接收索引任务 ID，供本方法或记录组件使用。
        Long indexJobId,
        // 接收知识索引任务业务编号，供本方法或记录组件使用。
        String indexJobNo,
        // 接收最近索引任务状态，供本方法或记录组件使用。
        String indexJobStatus,
        // 接收业务生效起点，供本方法或记录组件使用。
        LocalDateTime effectiveFrom,
        // 接收业务生效终点，供本方法或记录组件使用。
        LocalDateTime effectiveTo,
        // 接收创建人 ID，供本方法或记录组件使用。
        long createdBy,
        // 接收审核人 ID，供本方法或记录组件使用。
        Long approvedBy,
        // 接收审核通过时间，供本方法或记录组件使用。
        LocalDateTime approvedAt,
        // 接收记录创建时间，供本方法或记录组件使用。
        LocalDateTime createdAt) {
}
