package com.example.smartmall.rag.domain;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.time.LocalDateTime;

/** SQL-committed admission, not evidence that an assistant answer has completed. */
public record GuideTurnCommit(long id, long sessionId, String requestId, String requestHash,
        String baseRevision, GuideStateSnapshot snapshot, String userMessageNo, String assistantMessageNo,
        ProjectionStatus projectionStatus, LocalDateTime expiresAt) {
    public enum ProjectionStatus { PENDING, APPLIED, SUPERSEDED }

    public static byte[] ownerHash(ConversationOwner owner) {
        if (owner == null) throw new IllegalArgumentException("Conversation ownership is required.");
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update((byte) (owner.isGuest() ? 'g' : 'u'));
            return digest.digest(owner.isGuest() ? owner.guestKeyHash()
                    : ByteBuffer.allocate(Long.BYTES).putLong(owner.userId()).array());
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required.");
        }
    }
}
