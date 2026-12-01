// 声明FAQ 审核与知识索引入队结果所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.api;

// 引入 FaqApprovalResult：FAQ 问答模块提供的类型或工具。
import com.example.smartmall.faq.domain.FaqApprovalResult;

// 通过构造器接收FAQ 审核与知识索引入队结果所需依赖，并保存供后续业务调用。
public record FaqApprovalResponse(
        // 接收FAQ 主记录，供本方法或记录组件使用。
        FaqDetailResponse faq,
        // 接收知识来源 ID，供本方法或记录组件使用。
        String knowledgeSourceId,
        // 接收知识版本 ID，供本方法或记录组件使用。
        String knowledgeVersionId,
        // 接收索引任务 ID，供本方法或记录组件使用。
        String indexJobId,
        // 接收知识索引任务业务编号，供本方法或记录组件使用。
        String indexJobNo) {

    // 将业务层对象映射为接口响应。
    static FaqApprovalResponse from(FaqApprovalResult value) {
        // 构造并返回FAQ 审核与知识索引入队结果对象，字段按下方实参组织。
        return new FaqApprovalResponse(FaqDetailResponse.from(value.detail()),
                // 传入ID 的无符号十进制文本，避免前端数字精度丢失，对应上方调用或结果构造中的参数。
                Long.toUnsignedString(value.knowledgeSourceId()),
                // 传入ID 的无符号十进制文本，避免前端数字精度丢失，对应上方调用或结果构造中的参数。
                Long.toUnsignedString(value.knowledgeVersionId()),
                // 传入ID 的无符号十进制文本，避免前端数字精度丢失、当前待校验值中的知识索引任务业务编号，按上方方法或记录构造器的参数顺序绑定。
                Long.toUnsignedString(value.indexJobId()), value.indexJobNo());
    }
}
