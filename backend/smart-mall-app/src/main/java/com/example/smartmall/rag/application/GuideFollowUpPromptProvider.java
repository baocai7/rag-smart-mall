package com.example.smartmall.rag.application;

import java.util.Optional;

public interface GuideFollowUpPromptProvider {
    String TEMPLATE_CODE="GUIDE_FOLLOW_UP";
    Optional<GuideSlotPromptProvider.Prompt> active();
}
