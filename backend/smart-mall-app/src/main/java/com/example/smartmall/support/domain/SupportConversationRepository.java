package com.example.smartmall.support.domain;

public interface SupportConversationRepository {
    SupportConversationPage findPage(SupportConversationQuery query);
}
