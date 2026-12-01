// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;
// 清理任务及当前worker、随机租约令牌组成的领取凭据，用于隔离过期持有者。
public record ProductCleanupClaim(ProductCleanupTask task,String owner,String token) { }
