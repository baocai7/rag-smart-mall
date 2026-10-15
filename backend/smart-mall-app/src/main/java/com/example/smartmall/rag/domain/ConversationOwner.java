package com.example.smartmall.rag.domain;

import java.util.Arrays;

/** Ownership proof for a chat session; a session is owned by either a user or a guest key. */
public record ConversationOwner(Long userId, byte[] guestKeyHash) {

    public ConversationOwner {
        if ((userId == null) == (guestKeyHash == null)) {
            throw new IllegalArgumentException("Exactly one conversation owner is required.");
        }
        if (userId != null && userId <= 0) {
            throw new IllegalArgumentException("userId must be positive.");
        }
        if (guestKeyHash != null && guestKeyHash.length != 32) {
            throw new IllegalArgumentException("guestKeyHash must be a SHA-256 digest.");
        }
        guestKeyHash = guestKeyHash == null ? null : guestKeyHash.clone();
    }

    public boolean isGuest() {
        return guestKeyHash != null;
    }

    @Override
    public byte[] guestKeyHash() {
        return guestKeyHashCopy();
    }

    public byte[] guestKeyHashCopy() {
        return guestKeyHash == null ? null : guestKeyHash.clone();
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof ConversationOwner owner)) {
            return false;
        }
        return java.util.Objects.equals(userId, owner.userId)
                && Arrays.equals(guestKeyHash, owner.guestKeyHash);
    }

    @Override
    public int hashCode() {
        return 31 * java.util.Objects.hashCode(userId) + Arrays.hashCode(guestKeyHash);
    }
}
