package com.example.smartmall.rag.api;

// 引入 RagMessageCitation，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.domain.RagMessageCitation;

// 把领域引用转换为公开消息引用响应，保留来源定位与摘录。
public record RagMessageCitationResponse(
        // 答案引用的展示序号。
        int ordinal,
        // 用于展示引用的来源标题。
        String sourceTitle,
        // 对应知识来源版本号。
        Integer sourceVersion,
        // 来源页码，非分页来源可为空。
        Integer pageNo,
        // 支撑回答的来源原文摘录。
        String quote,
        // 关联商品标识，未限定商品时允许为空。
        String productId) {

    // 将领域引用映射为公开字段，商品 ID 转字符串以免前端精度丢失。
    public static RagMessageCitationResponse from(RagMessageCitation citation) {
        // 保留引用序号、来源标题及后续定位字段。
        return new RagMessageCitationResponse(citation.ordinal(), citation.sourceTitle(),
                // 复制知识版本、页码和精确引文，支撑来源回溯。
                citation.sourceVersion(), citation.pageNo(), citation.quote(),
                // 未关联商品时保留 null，否则把 long 商品 ID 转成字符串。
                citation.productId() == null ? null : Long.toUnsignedString(citation.productId()));
    }
}
