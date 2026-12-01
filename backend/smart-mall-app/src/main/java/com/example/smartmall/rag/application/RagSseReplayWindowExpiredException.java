// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

/** The requested event is no longer present in the bounded Redis replay window. */
// 区分请求的事件游标已移出有界回放窗口这一冲突情况。
public class RagSseReplayWindowExpiredException extends RuntimeException {
    // 固定该异常类的序列化版本，保持 Java 异常序列化身份稳定。
    private static final long serialVersionUID = 1L;
}
