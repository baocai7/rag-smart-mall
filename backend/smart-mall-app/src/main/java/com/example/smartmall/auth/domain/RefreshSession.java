package com.example.smartmall.auth.domain;

import java.time.LocalDateTime;

public record RefreshSession(
        long id,
        long userId,
        String tokenFamilyId,
        byte[] refreshTokenHash,
        byte[] clientIpHash,
        byte[] userAgentHash,
        String status,
        LocalDateTime expiresAt,
        LocalDateTime revokedAt,
        LocalDateTime createdAt) {

    public RefreshSession {
        refreshTokenHash = refreshTokenHash.clone();
        clientIpHash = clientIpHash == null ? null : clientIpHash.clone();
        userAgentHash = userAgentHash == null ? null : userAgentHash.clone();
    }

    @Override
    public byte[] refreshTokenHash() {
        return refreshTokenHash.clone();
    }

    @Override
    public byte[] clientIpHash() {
        return clientIpHash == null ? null : clientIpHash.clone();
    }

    @Override
    public byte[] userAgentHash() {
        return userAgentHash == null ? null : userAgentHash.clone();
    }
}
