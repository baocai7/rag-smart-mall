// 声明FAQ 问答版本所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.api;

// 引入 FaqVersionSummary：FAQ 问答模块提供的类型或工具。
import com.example.smartmall.faq.domain.FaqVersionSummary;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;

// 通过构造器接收FAQ 问答版本所需依赖，并保存供后续业务调用。
public record FaqVersionResponse(
        // 接收记录 ID，供本方法或记录组件使用。
        String id,
        // 接收递增的内容版本号，供本方法或记录组件使用。
        int versionNo,
        // 接收FAQ 问题正文，供本方法或记录组件使用。
        String question,
        // 接收FAQ 答案正文，供本方法或记录组件使用。
        String answer,
        // 接收状态编码，供本方法或记录组件使用。
        String status,
        // 接收知识版本 ID，供本方法或记录组件使用。
        String knowledgeVersionId,
        // 接收关联知识版本状态，供本方法或记录组件使用。
        String knowledgeVersionStatus,
        // 接收索引任务 ID，供本方法或记录组件使用。
        String indexJobId,
        // 接收知识索引任务业务编号，供本方法或记录组件使用。
        String indexJobNo,
        // 接收最近索引任务状态，供本方法或记录组件使用。
        String indexJobStatus,
        // 接收业务生效起点，供本方法或记录组件使用。
        LocalDateTime effectiveFrom,
        // 接收业务生效终点，供本方法或记录组件使用。
        LocalDateTime effectiveTo,
        // 接收创建人 ID，供本方法或记录组件使用。
        String createdBy,
        // 接收审核人 ID，供本方法或记录组件使用。
        String approvedBy,
        // 接收审核通过时间，供本方法或记录组件使用。
        LocalDateTime approvedAt,
        // 接收记录创建时间，供本方法或记录组件使用。
        LocalDateTime createdAt) {

    // 将业务层对象映射为接口响应。
    static FaqVersionResponse from(FaqVersionSummary value) {
        // 构造并返回FAQ 问答版本对象，字段按下方实参组织。
        return new FaqVersionResponse(Long.toUnsignedString(value.id()), value.versionNo(),
                // 传入当前待校验值中的FAQ 问题正文、当前待校验值中的FAQ 答案正文、当前待校验值中的状态编码，按上方方法或记录构造器的参数顺序绑定。
                value.question(), value.answer(), value.status(),
                // 传入可空 ID 保持为空，有值时转换为无符号十进制文本的结果、当前待校验值中的关联知识版本状态，按上方方法或记录构造器的参数顺序绑定。
                unsigned(value.knowledgeVersionId()), value.knowledgeVersionStatus(),
                // 传入可空 ID 保持为空，有值时转换为无符号十进制文本的结果、当前待校验值中的知识索引任务业务编号、当前待校验值中的最近索引任务状态，按上方方法或记录构造器的参数顺序绑定。
                unsigned(value.indexJobId()), value.indexJobNo(), value.indexJobStatus(),
                // 传入当前待校验值中的业务生效起点、当前待校验值中的业务生效终点、ID 的无符号十进制文本，避免前端数字精度丢失，按上方方法或记录构造器的参数顺序绑定。
                value.effectiveFrom(), value.effectiveTo(), Long.toUnsignedString(value.createdBy()),
                // 传入可空 ID 保持为空，有值时转换为无符号十进制文本的结果、当前待校验值中的审核通过时间、当前待校验值中的记录创建时间，按上方方法或记录构造器的参数顺序绑定。
                unsigned(value.approvedBy()), value.approvedAt(), value.createdAt());
    }

    // 可空 ID 保持为空，有值时转换为无符号十进制文本。
    private static String unsigned(Long value) {
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return value == null ? null : Long.toUnsignedString(value);
    }
}
