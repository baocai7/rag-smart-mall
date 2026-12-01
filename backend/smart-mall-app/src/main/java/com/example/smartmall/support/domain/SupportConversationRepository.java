// 声明 com.example.smartmall.support.domain 包，归属领域契约层，描述数据与接口。
package com.example.smartmall.support.domain;

// 定义当前会话读取权限检查和客服会话分页查询的持久化接口。
public interface SupportConversationRepository {
    // 从当前数据库检查用户有效性及 cs-conversation:read 权限。
    boolean canReadCurrent(long userId);

    // 按规范化筛选条件读取客服会话结构化摘要分页。
    SupportConversationPage findPage(SupportConversationQuery query);
}
