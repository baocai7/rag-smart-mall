// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagSseEvent;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.List;

/** Short-lived replay boundary for one RAG stream; it never stores conversation facts. */
// 定义单次流的短期事件回放边界，不承担聊天事实的长期保存。
public interface RagSseReplayStore {

    // 把本次事件加入短期回放；空实现有意不保存。
    void append(RagSseEvent event);

    // 返回指定追踪号中游标之后的有界历史事件。
    List<RagSseEvent> replayAfter(String traceId, String lastEventId);

    // 提供明确不保存事件的实现，供未启用回放的构造路径使用。
    static RagSseReplayStore noop() {
        // 构建明确的空存储实现：不追加事件，回放返回空集合。
        return new RagSseReplayStore() {
            @Override
            // 把本次事件加入短期回放；空实现有意不保存。
            public void append(RagSseEvent event) {
            }

            @Override
            // 按追踪号读取指定游标后的短期事件；空实现返回空集合。
            public List<RagSseEvent> replayAfter(String traceId, String lastEventId) {
                // 返回明确的空结果；此默认实现不声明额外数据。
                return List.of();
            }
        };
    }
}
