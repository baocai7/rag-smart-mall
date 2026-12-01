// 声明刷新会话所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;

// 通过构造器接收刷新会话所需依赖，并保存供后续业务调用。
public record RefreshSession(
        // 接收记录 ID，供本方法或记录组件使用。
        long id,
        // 接收用户 ID，供本方法或记录组件使用。
        long userId,
        // 接收刷新令牌族标识，供本方法或记录组件使用。
        String tokenFamilyId,
        // 接收刷新令牌摘要，供本方法或记录组件使用。
        byte[] refreshTokenHash,
        // 接收客户端地址摘要，供本方法或记录组件使用。
        byte[] clientIpHash,
        // 接收User-Agent 摘要，供本方法或记录组件使用。
        byte[] userAgentHash,
        // 接收状态编码，供本方法或记录组件使用。
        String status,
        // 接收失效时间，供本方法或记录组件使用。
        LocalDateTime expiresAt,
        // 接收会话撤销时间，供本方法或记录组件使用。
        LocalDateTime revokedAt,
        // 接收记录创建时间，供本方法或记录组件使用。
        LocalDateTime createdAt) {

    // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
    public RefreshSession {
        // 更新刷新令牌摘要为字节数组副本，隔离调用方对内部敏感数据的修改。
        refreshTokenHash = refreshTokenHash.clone();
        // 更新客户端地址摘要为字节数组副本，隔离调用方对内部敏感数据的修改。
        clientIpHash = clientIpHash == null ? null : clientIpHash.clone();
        // 更新User-Agent 摘要为字节数组副本，隔离调用方对内部敏感数据的修改。
        userAgentHash = userAgentHash == null ? null : userAgentHash.clone();
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // refreshTokenHash。
    public byte[] refreshTokenHash() {
        // 返回字节数组副本，避免调用方改写内部敏感数据。
        return refreshTokenHash.clone();
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // clientIpHash。
    public byte[] clientIpHash() {
        // 返回字节数组副本，避免调用方改写内部敏感数据。
        return clientIpHash == null ? null : clientIpHash.clone();
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // userAgentHash。
    public byte[] userAgentHash() {
        // 返回字节数组副本，避免调用方改写内部敏感数据。
        return userAgentHash == null ? null : userAgentHash.clone();
    }
}
