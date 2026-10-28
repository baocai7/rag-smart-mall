package com.example.smartmall.shared.model;

/** Independent chat/guide entry gates; the guest gate applies to both kinds. */
public record AssistantEntryFlags(boolean aiChat,boolean aiGuide,boolean guestAiChat) { }
