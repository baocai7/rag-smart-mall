package com.example.smartmall.rag.application;

import java.util.Optional;

public interface GuideSlotPromptProvider {
    String TEMPLATE_CODE="GUIDE_SLOT_EXTRACTION";
    Optional<Prompt> active();
    record Prompt(long id,int version,String content) {
        public Prompt {
            if (id<=0 || version<=0 || content==null || content.isBlank() || content.length()>12000) {
                throw new IllegalArgumentException("Invalid guide extraction prompt.");
            }
        }
    }
}
