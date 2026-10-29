package com.example.smartmall.support.domain;

public interface SupportConversationRepository {
    boolean canReadCurrent(long userId);

    SupportConversationPage findPage(SupportConversationQuery query);
}
