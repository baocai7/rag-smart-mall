package com.example.smartmall.rag.domain;

// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 Objects，提供时间、集合、数值或传输等基础类型。
import java.util.Objects;
// 引入 Consumer，提供时间、集合、数值或传输等基础类型。
import java.util.function.Consumer;

/** Provider-neutral boundary for bounded chat completion and streaming generation. */
// 统一聊天模型同步补全与流式输出契约，并在边界校验输入和输出规模。
public interface ChatClient {

    // 同步接收完整聊天请求，返回文本、结束原因和 Token 用量。
    ChatCompletion complete(ChatRequest request);

    // 流式生成时将各文本片段交给 sink；调用方据此组装 SSE 输出。
    void stream(ChatRequest request, Consumer<ChatDelta> sink);

    // 请求包含消息列表、输出 Token 上限和采样温度。
    // 字段 messages：发送给聊天模型的有序消息列表。
    // 字段 maxTokens：模型输出 Token 上限。
    // 字段 temperature：模型采样温度。
    record ChatRequest(List<Message> messages, int maxTokens, double temperature) {
        // 在构造时限制请求大小，避免无效或失控模型调用。
        public ChatRequest {
            // 每次请求必须携带一至 32 条消息。
            if (messages == null || messages.isEmpty() || messages.size() > 32) {
                // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
                throw new IllegalArgumentException("messages must contain 1 to 32 values.");
            }
            // 防御性复制消息列表，避免请求发出前被外部修改。
            messages = List.copyOf(messages);
            // 禁止列表中的空消息，保证后续序列化结构完整。
            if (messages.stream().anyMatch(Objects::isNull)) {
                // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
                throw new IllegalArgumentException("messages must not contain null values.");
            }
            // 输出 Token 预算限定为一至 8192。
            if (maxTokens < 1 || maxTokens > 8_192) {
                // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
                throw new IllegalArgumentException("maxTokens must be between 1 and 8192.");
            }
            // 温度必须为有限数值，且位于供应商常用的零至二区间。
            if (!Double.isFinite(temperature) || temperature < 0 || temperature > 2) {
                // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
                throw new IllegalArgumentException("temperature must be between 0 and 2.");
            }
        }
    }

    // 单条模型消息由角色和正文组成，不携带业务数据库身份。
    // 字段 role：模型消息角色。
    // 字段 content：消息或提示词正文，供对应业务读取。
    record Message(String role, String content) {
        // 验证单条消息角色及正文长度后归一化空白。
        public Message {
            // 角色只允许 system、user、assistant，正文必须非空且不超过两万字符。
            if (role == null || !List.of("system", "user", "assistant").contains(role)
                    || content == null || content.isBlank() || content.length() > 20_000) {
                // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
                throw new IllegalArgumentException("Chat message role/content is invalid.");
            }
            // 规范化角色首尾空白，保持传输值稳定。
            role = role.trim();
            // 去掉正文两端 Unicode 空白，保留正文内部内容。
            content = content.strip();
        }
    }

    // 同步完成结果携带全文、结束原因和供应商统计用量。
    // 字段 text：当前完整回复或增量正文。
    // 字段 finishReason：供应商返回的结束原因。
    // 字段 usage：本次模型调用的 Token 统计。
    record ChatCompletion(String text, String finishReason, Usage usage) {
        // 对完整输出做长度约束，并为缺省结束原因与用量提供安全默认值。
        public ChatCompletion {
            // 完整回复允许空串但不可为 null，长度最多五万字符。
            if (text == null || text.length() > 50_000) {
                // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
                throw new IllegalArgumentException("Chat completion text is invalid.");
            }
            // 未给结束原因时保存空串，避免下游读取空引用。
            finishReason = finishReason == null ? "" : finishReason;
            // 未提供用量时使用零计数对象，统一调用方处理方式。
            usage = usage == null ? Usage.empty() : usage;
        }
    }

    // 单个流式片段包含增量文本、是否结束、结束原因与用量。
    // 字段 text：当前完整回复或增量正文。
    // 字段 done：此增量是否标记生成结束。
    // 字段 finishReason：供应商返回的结束原因。
    // 字段 usage：本次模型调用的 Token 统计。
    record ChatDelta(String text, boolean done, String finishReason, Usage usage) {
        // 对每个流式片段施加独立大小限制。
        public ChatDelta {
            // 单片段不可为 null，最多一万字符，防止单次流数据过大。
            if (text == null || text.length() > 10_000) {
                // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
                throw new IllegalArgumentException("Chat delta text is invalid.");
            }
            // 未给结束原因时保存空串，避免下游读取空引用。
            finishReason = finishReason == null ? "" : finishReason;
            // 未提供用量时使用零计数对象，统一调用方处理方式。
            usage = usage == null ? Usage.empty() : usage;
        }
    }

    // 保存输入、输出及总 Token 数，仅作为模型统计值传递。
    // 字段 promptTokens：输入提示词 Token 数。
    // 字段 completionTokens：模型输出 Token 数。
    // 字段 totalTokens：供应商报告的总 Token 数。
    record Usage(int promptTokens, int completionTokens, int totalTokens) {
        // 确保用量统计为有限范围内的非负整数。
        public Usage {
            // 防止负用量或超过千万的异常统计进入审计。
            if (promptTokens < 0 || completionTokens < 0 || totalTokens < 0
                    || promptTokens > 10_000_000 || completionTokens > 10_000_000
                    || totalTokens > 10_000_000) {
                // 拒绝不满足上方领域约束的数据，防止非法状态进入后续业务。
                throw new IllegalArgumentException("Chat usage is invalid.");
            }
        }

        // 为未提供 usage 的供应商结果创建零用量对象。
        public static Usage empty() {
            // 三类 Token 计数均初始化为零。
            return new Usage(0, 0, 0);
        }
    }
}
