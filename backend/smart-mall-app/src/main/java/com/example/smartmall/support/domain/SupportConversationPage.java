// 声明 com.example.smartmall.support.domain 包，归属领域契约层，描述数据与接口。
package com.example.smartmall.support.domain;

// 引入 LocalDateTime，用于时间表示与可替换时钟。
import java.time.LocalDateTime;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;

// 保存客服会话队列的分页元数据和结构化摘要，不包含原始聊天正文。
public record SupportConversationPage(List<Item> items, long total, int page, int size) {
    // 声明 Item record 类型，字段与方法由下方结构定义。
    public record Item(String sessionNo, String status, boolean aiPaused, LocalDateTime lastMessageAt,
            // 定义记录字段 intent（intent），类型为 String。
            String intent, String traceStatus, String satisfaction, Boolean knowledgeHit, Boolean toolFailed) { }
}
