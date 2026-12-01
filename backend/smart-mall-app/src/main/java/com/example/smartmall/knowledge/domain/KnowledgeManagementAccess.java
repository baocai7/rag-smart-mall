// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

/** Current SQL authority for B06/B07 management, independent of B08 publication. */
// KnowledgeManagementAccess的领域数据与业务约束。
public interface KnowledgeManagementAccess {
    // 按数据库实时有效用户、角色与权限读取知识管理角色。
    String currentManagerRole(long actorId);
}
