package com.example.smartmall.shared.model;

public interface AssistantEntryGate {
    void check(boolean guide);

    /** For legacy explicit constructors only; production wiring injects the persisted gate. */
    static AssistantEntryGate allowAll(){return guide->{};}
}
