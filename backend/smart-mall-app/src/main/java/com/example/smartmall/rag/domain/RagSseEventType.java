package com.example.smartmall.rag.domain;

public enum RagSseEventType {
    ACCEPTED("accepted"),
    STATUS("status"),
    RETRIEVAL("retrieval"),
    TOKEN("token"),
    CITATION("citation"),
    TOOL_CALL("tool_call"),
    TOOL_RESULT("tool_result"),
    DONE("done"),
    ERROR("error");

    private final String wireValue;

    RagSseEventType(String wireValue) {
        this.wireValue = wireValue;
    }

    public String wireValue() {
        return wireValue;
    }

    public boolean terminal() {
        return this == DONE || this == ERROR;
    }
}
