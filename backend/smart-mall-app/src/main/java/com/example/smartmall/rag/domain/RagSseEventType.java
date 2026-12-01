package com.example.smartmall.rag.domain;

// 将服务端枚举映射为前端 SSE 协议事件名，并集中识别终止事件。
public enum RagSseEventType {
    // 表示请求已接纳，必须是流的首个事件。
    ACCEPTED("accepted"),
    // 报告检索、工具或生成等执行阶段。
    STATUS("status"),
    // 返回检索完成信息，供后续工具和生成阶段衔接。
    RETRIEVAL("retrieval"),
    // 向客户端发送模型增量文本。
    TOKEN("token"),
    // 发送最终答案所依据的来源引用。
    CITATION("citation"),
    // 记录实时工具调用开始及调用标识。
    TOOL_CALL("tool_call"),
    // 返回与工具调用标识匹配的执行结果。
    TOOL_RESULT("tool_result"),
    // 标记成功或降级完成，并结束事件流。
    DONE("done"),
    // 标记错误终态，并结束事件流。
    ERROR("error");

    // 保存 SSE 线上协议使用的小写事件名称。
    private final String wireValue;

    // 枚举初始化时绑定稳定协议值。
    RagSseEventType(String wireValue) {
        // 固定当前类型对应的传输事件名。
        this.wireValue = wireValue;
    }

    // 序列化时获取客户端识别的事件名称。
    public String wireValue() {
        // 返回线上协议值，不直接使用 Java 枚举名称。
        return wireValue;
    }

    // 判断本事件是否应禁止流继续追加。
    public boolean terminal() {
        // 只有 done 和 error 属于终态事件。
        return this == DONE || this == ERROR;
    }
}
