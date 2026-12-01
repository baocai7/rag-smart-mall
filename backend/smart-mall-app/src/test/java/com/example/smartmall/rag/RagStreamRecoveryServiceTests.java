// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 Mockito 的 any，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 eq，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.eq;
// 引入 Mockito 的 mock，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 verify，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.when;

// 引入被测 RAG 协作者或数据模型 RagStreamExecutionProperties。
import com.example.smartmall.rag.application.RagStreamExecutionProperties;
// 引入被测 RAG 协作者或数据模型 RagStreamRecoveryProperties。
import com.example.smartmall.rag.application.RagStreamRecoveryProperties;
// 引入被测 RAG 协作者或数据模型 RagStreamRecoveryService。
import com.example.smartmall.rag.application.RagStreamRecoveryService;
// 引入被测 RAG 协作者或数据模型 RagConversationRepository。
import com.example.smartmall.rag.domain.RagConversationRepository;
// 引入 StandardCharsets，供当前测试构造依赖、输入或读取结果。
import java.nio.charset.StandardCharsets;
// 引入 MessageDigest，供当前测试构造依赖、输入或读取结果。
import java.security.MessageDigest;
// 引入时间类型 Clock，固定测试时钟或计算超时边界。
import java.time.Clock;
// 引入时间类型 Duration，固定测试时钟或计算超时边界。
import java.time.Duration;
// 引入时间类型 Instant，固定测试时钟或计算超时边界。
import java.time.Instant;
// 引入时间类型 LocalDateTime，固定测试时钟或计算超时边界。
import java.time.LocalDateTime;
// 引入时间类型 ZoneOffset，固定测试时钟或计算超时边界。
import java.time.ZoneOffset;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 Mockito 的 ArgumentCaptor，用于模拟依赖行为或核对调用边界。
import org.mockito.ArgumentCaptor;

// 过期助手消息恢复任务的时间边界与批量上限测试。
class RagStreamRecoveryServiceTests {

    @Test
    // 验证恢复任务按执行时限加宽限期计算超时边界，并限制每批更新数量及保存内容哈希。
    void recoveryCutoffIsAfterExecutionDeadlineAndUsesBoundedBatch() throws Exception {
        // 模拟会话与消息仓储，可模拟归属查询、实时授权和状态转换，隔离外部调用。
        RagConversationRepository conversations = mock(RagConversationRepository.class);
        // 设置批量终结超过执行时限和宽限期的助手消息时返回 3。
        when(conversations.failStaleAssistantMessages(any(), eq(25), any(), any(), any())).thenReturn(3);
        // 固定测试时钟，让到期时间和授权比较边界可重复。
        Clock clock = Clock.fixed(Instant.parse("2026-10-19T12:00:00Z"), ZoneOffset.UTC);
        // 创建超时恢复服务，按执行时限和宽限期终结过期消息，注入当前测试的模拟协作者。
        var service = new RagStreamRecoveryService(conversations,
                new RagStreamExecutionProperties(Duration.ofSeconds(20), 1, 1),
                new RagStreamRecoveryProperties(true, 25, 1_000, 0, Duration.ofSeconds(10)), clock);

        // 检查按截止时间执行一批过期助手消息恢复后的结果应等于 3。
        assertThat(service.recoverBatch()).isEqualTo(3);

        // 捕获仓储实际收到的超时恢复截止时间。
        ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);
        // 捕获或生成的内容摘要，用于比较实际持久化值。
        ArgumentCaptor<byte[]> hash = ArgumentCaptor.forClass(byte[].class);
        // 核对确实批量终结超过执行时限和宽限期的助手消息，使用断言中给定的所有者、状态和业务参数。
        verify(conversations).failStaleAssistantMessages(cutoff.capture(), eq(25),
                eq("Assistant stream ended before completion."), hash.capture(),
                eq("{\"code\":\"RAG_STREAM_RECOVERY_TIMEOUT\"}"));
        // 检查捕获到的实际业务参数应等于 LocalDateTime.of(2026, 10, 19, 11, 59, 30)。
        assertThat(cutoff.getValue()).isEqualTo(LocalDateTime.of(2026, 10, 19, 11, 59, 30));
        // 检查捕获到的实际业务参数应等于 MessageDigest.getInstance("SHA-256")。
        assertThat(hash.getValue()).isEqualTo(MessageDigest.getInstance("SHA-256")
                .digest("Assistant stream ended before completion.".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    // 验证恢复配置拒绝非法批量、轮询间隔或宽限时间。
    void recoverySettingsRejectUnsafePollingAndGraceBounds() {
        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                new RagStreamRecoveryProperties(true, 0, 999, 0, Duration.ZERO))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class。
                .isInstanceOf(IllegalArgumentException.class);
    }
}
