package com.example.smartmall.rag.domain;

// 引入 Arrays，提供时间、集合、数值或传输等基础类型。
import java.util.Arrays;

/** Ownership proof for a chat session; a session is owned by either a user or a guest key. */
// 会话所有权凭据：登录用户 ID 与访客密钥 SHA-256 二选一，并保护字节数组不被外部修改。
// 字段 userId：关联登录用户标识，访客场景可为空。
public record ConversationOwner(Long userId, byte[] guestKeyHash) {

    // 校验所有者标识互斥性和格式，再复制访客摘要。
    public ConversationOwner {
        // 必须恰好提供一种身份，不能同时缺失或同时提供。
        if ((userId == null) == (guestKeyHash == null)) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("Exactly one conversation owner is required.");
        }
        // 登录用户 ID 必须是正整数。
        if (userId != null && userId <= 0) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("userId must be positive.");
        }
        // 访客凭据存储 SHA-256 摘要，长度固定为 32 字节。
        if (guestKeyHash != null && guestKeyHash.length != 32) {
            // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
            throw new IllegalArgumentException("guestKeyHash must be a SHA-256 digest.");
        }
        // 复制外部传入的字节数组，避免所有权凭据事后被篡改。
        guestKeyHash = guestKeyHash == null ? null : guestKeyHash.clone();
    }

    // 通过访客摘要是否存在判断身份类别。
    public boolean isGuest() {
        // 只有访客分支携带访客摘要。
        return guestKeyHash != null;
    }

    // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
    @Override
    // 覆盖 record 默认访问器，避免直接暴露内部可变数组。
    public byte[] guestKeyHash() {
        // 所有摘要读取都走防御性复制。
        return guestKeyHashCopy();
    }

    // 返回可供哈希或仓储调用使用的独立摘要副本。
    public byte[] guestKeyHashCopy() {
        // 登录用户返回 null；访客返回新数组。
        return guestKeyHash == null ? null : guestKeyHash.clone();
    }

    // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
    @Override
    // 按用户 ID 与摘要字节内容比较所有权身份。
    public boolean equals(Object other) {
        // 其他类型不能视为相同会话所有者。
        if (!(other instanceof ConversationOwner owner)) {
            // 类型不匹配时直接判为不同所有者。
            return false;
        }
        // 用户 ID 用值相等，数组用内容相等，避免默认数组引用比较。
        return java.util.Objects.equals(userId, owner.userId)
                && Arrays.equals(guestKeyHash, owner.guestKeyHash);
    }

    // 实现接口约定或覆盖默认行为，保持调用方依赖的契约。
    @Override
    // 为集合键提供与自定义 equals 一致的散列值。
    public int hashCode() {
        // 组合用户 ID 与访客摘要内容哈希，保持相等对象哈希一致。
        return 31 * java.util.Objects.hashCode(userId) + Arrays.hashCode(guestKeyHash);
    }
}
