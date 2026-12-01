// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagConversationRepository;
// 固定摘要输入编码，保证跨环境哈希一致。
import java.nio.charset.StandardCharsets;
// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import java.security.MessageDigest;
// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import java.security.NoSuchAlgorithmException;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.Clock;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.LocalDateTime;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.ZoneOffset;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Transactional;

/** Converts work abandoned by a crashed or disconnected application instance into a retryable fact. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 把超出任务期限及宽限期仍未完成的助手消息转为可重试的失败事实。
public class RagStreamRecoveryService {

    // 遗留生成被恢复终结时写入的固定失败说明。
    static final String FAILURE_CONTENT = "Assistant stream ended before completion.";
    // 用稳定错误码标识遗留流恢复导致的失败。
    static final String FAILURE_METADATA = "{\"code\":\"RAG_STREAM_RECOVERY_TIMEOUT\"}";

    // 保存会话及消息持久化边界。
    private final RagConversationRepository conversations;
    // 保存流任务超时与资源配置。
    private final RagStreamExecutionProperties streamProperties;
    // 保存遗留流恢复批次和宽限配置。
    private final RagStreamRecoveryProperties recoveryProperties;
    // 保存可注入的时钟。
    private final Clock clock;

    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public RagStreamRecoveryService(RagConversationRepository conversations,
            RagStreamExecutionProperties streamProperties, RagStreamRecoveryProperties recoveryProperties,
            Clock clock) {
        // 装配会话及消息持久化边界。
        this.conversations = conversations;
        // 装配流任务超时与资源配置。
        this.streamProperties = streamProperties;
        // 装配遗留流恢复批次和宽限配置。
        this.recoveryProperties = recoveryProperties;
        // 装配可注入的时钟。
        this.clock = clock;
    }

    // 在数据库事务内执行本方法，使关联消息与事实写入共同提交或回滚。
    @Transactional
    // 以任务超时加宽限期计算截止时间，批量终结遗留助手消息。
    public int recoverBatch() {
        // 统一以 UTC 时间写入数据库事实，避免服务器时区影响。
        LocalDateTime cutoff = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)
                .minus(streamProperties.timeout()).minus(recoveryProperties.gracePeriod());
        // 按批次条件终结超过截止时间的遗留助手消息，不重新生成内容。
        return conversations.failStaleAssistantMessages(cutoff, recoveryProperties.batchSize(),
                FAILURE_CONTENT, sha256(FAILURE_CONTENT), FAILURE_METADATA);
    }

    // 使用确定字符编码计算 SHA-256 摘要，供身份、内容或追踪校验使用。
    private byte[] sha256(String value) {
        try {
            // 对确定编码计算 SHA-256，用于内容身份或幂等一致性检查。
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (NoSuchAlgorithmException exception) {
            // 报告系统依赖或内部事实不完整，阻止输出伪成功结果。
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
