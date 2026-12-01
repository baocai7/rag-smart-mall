// 声明FAQ 问答与审核流程所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.domain;

// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;

// 定义FAQ 问答与审核流程端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface FaqRepository {

    // 按数据库中当前用户、角色及权限关系核实管理权限。
    boolean mayManage(long actorId);

    // 按筛选条件查询总数和当前页数据。
    FaqPage findPage(Long productId, String status, int page, int size);

    // 查询 FAQ 主记录及其问答、知识版本和索引任务详情。
    FaqDetail findDetail(long faqId);

    // 检查关联商品仍存在且未被删除。
    boolean productExists(long productId);

    // 创建FAQ 问答与审核流程记录。
    FaqDetail create(long faqId, String faqCode, Long productId, String title,
            // 接收FAQ 问答版本 ID、FAQ 问题正文、FAQ 答案正文，供本方法或记录组件使用。
            long faqVersionId, String question, String answer,
            // 接收业务生效起点、业务生效终点，供本方法或记录组件使用。
            LocalDateTime effectiveFrom, LocalDateTime effectiveTo,
            // 接收操作者 ID、审计采用的操作者角色、请求链路标识、当前 UTC 时间，供本方法或记录组件使用。
            long actorId, String actorRole, String traceId, LocalDateTime now);

    // 校验 FAQ 预期版本并新增问答草稿版本。
    FaqDetail createDraftVersion(long faqId, int expectedFaqVersion, long faqVersionId,
            // 接收FAQ 问题正文、FAQ 答案正文、业务生效起点，供本方法或记录组件使用。
            String question, String answer, LocalDateTime effectiveFrom,
            // 接收业务生效终点、操作者 ID、审计采用的操作者角色，供本方法或记录组件使用。
            LocalDateTime effectiveTo, long actorId, String actorRole,
            // 接收请求链路标识、当前 UTC 时间，供本方法或记录组件使用。
            String traceId, LocalDateTime now);

    // 仅允许更新仍为草稿且未审核关联知识的 FAQ 版本。
    FaqDetail updateDraft(long faqId, long faqVersionId, int expectedFaqVersion,
            // 接收FAQ 问题正文、FAQ 答案正文、业务生效起点，供本方法或记录组件使用。
            String question, String answer, LocalDateTime effectiveFrom,
            // 接收业务生效终点、操作者 ID、审计采用的操作者角色，供本方法或记录组件使用。
            LocalDateTime effectiveTo, long actorId, String actorRole,
            // 接收请求链路标识、当前 UTC 时间，供本方法或记录组件使用。
            String traceId, LocalDateTime now);

    // 将合法 FAQ 草稿提交审核，并递增主记录版本。
    FaqDetail submit(long faqId, long faqVersionId, int expectedFaqVersion,
            // 接收操作者 ID、审计采用的操作者角色、请求链路标识、当前 UTC 时间，供本方法或记录组件使用。
            long actorId, String actorRole, String traceId, LocalDateTime now);

    // 锁定待审 FAQ、限制提交人与审核人分离，关联知识版本并写入索引任务。
    FaqApprovalResult approveAndEnqueue(long faqId, long faqVersionId,
            // 接收调用方预期的 FAQ 主记录版本、知识来源 ID、知识版本 ID，供本方法或记录组件使用。
            int expectedFaqVersion, long knowledgeSourceId, long knowledgeVersionId,
            // 接收索引任务 ID、知识索引任务业务编号、知识索引任务的幂等摘要，供本方法或记录组件使用。
            long indexJobId, String indexJobNo, byte[] idempotencyKey,
            // 接收组合后的问题与答案知识正文、正文的 SHA-256 摘要，供本方法或记录组件使用。
            String inlineContent, byte[] contentHash,
            // 接收操作者 ID、审计采用的操作者角色、请求链路标识、当前 UTC 时间，供本方法或记录组件使用。
            long actorId, String actorRole, String traceId, LocalDateTime now);
}
