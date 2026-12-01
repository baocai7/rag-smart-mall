// 声明 com.example.smartmall.support.domain 包，归属领域契约层，描述数据与接口。
package com.example.smartmall.support.domain;

// 引入 LocalDateTime，用于时间表示与可替换时钟。
import java.time.LocalDateTime;

// 承载规范化后的时间、意图、满意度、知识命中、工具失败及分页筛选条件。
public record SupportConversationQuery(LocalDateTime from, LocalDateTime to, String intent,
        // 定义记录字段 satisfaction（满意度），类型为 String。
        String satisfaction, Boolean knowledgeHit, Boolean toolFailed, String status, int page, int size) { }
