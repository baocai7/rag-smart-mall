// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 any，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 eq，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.eq;
// 引入 Mockito 的 never，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.never;
// 引入 Mockito 的 verify，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.when;

// 引入被测 RAG 协作者或数据模型 RagConversationService。
import com.example.smartmall.rag.application.RagConversationService;
// 引入被测 RAG 协作者或数据模型 ChatMessage。
import com.example.smartmall.rag.domain.ChatMessage;
// 引入被测 RAG 协作者或数据模型 ChatMessageStatus。
import com.example.smartmall.rag.domain.ChatMessageStatus;
// 引入被测 RAG 协作者或数据模型 ChatSenderType。
import com.example.smartmall.rag.domain.ChatSenderType;
// 引入被测 RAG 协作者或数据模型 ChatSession。
import com.example.smartmall.rag.domain.ChatSession;
// 引入被测 RAG 协作者或数据模型 ConversationOwner。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入被测 RAG 协作者或数据模型 RagConversationRepository。
import com.example.smartmall.rag.domain.RagConversationRepository;
// 引入被测 RAG 协作者或数据模型 RagFeedbackReason。
import com.example.smartmall.rag.domain.RagFeedbackReason;
// 引入被测 RAG 协作者或数据模型 RagMessageFeedback。
import com.example.smartmall.rag.domain.RagMessageFeedback;
// 引入被测 RAG 协作者或数据模型 RagMessageView。
import com.example.smartmall.rag.domain.RagMessageView;
// 引入被测 RAG 协作者或数据模型 RagOwnedAssistantStream。
import com.example.smartmall.rag.domain.RagOwnedAssistantStream;
// 引入共享类型 ApiException，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.ApiException;
// 引入共享类型 ErrorCode，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.ErrorCode;
// 引入共享类型 CurrentPrincipal，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入共享类型 CurrentPrincipalProvider，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入共享类型 TraceIdGenerator，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 JSON 类型 ObjectMapper，验证序列化和严格解析契约。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入时间类型 Clock，固定测试时钟或计算超时边界。
import java.time.Clock;
// 引入时间类型 Instant，固定测试时钟或计算超时边界。
import java.time.Instant;
// 引入时间类型 LocalDateTime，固定测试时钟或计算超时边界。
import java.time.LocalDateTime;
// 引入时间类型 ZoneOffset，固定测试时钟或计算超时边界。
import java.time.ZoneOffset;
// 引入集合或工具类型 Optional，构造有界测试输入与结果。
import java.util.Optional;
// 引入集合或工具类型 Set，构造有界测试输入与结果。
import java.util.Set;
// 引入并发工具 AtomicInteger，控制异步任务顺序并观察取消结果。
import java.util.concurrent.atomic.AtomicInteger;
// 引入 JUnit 的 BeforeEach，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.BeforeEach;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 JUnit 的 ExtendWith，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.extension.ExtendWith;
// 引入 Mockito 的 Mock，用于模拟依赖行为或核对调用边界。
import org.mockito.Mock;
// 引入 Mockito 的 MockitoExtension，用于模拟依赖行为或核对调用边界。
import org.mockito.junit.jupiter.MockitoExtension;

// 启用 Mockito 的 JUnit 扩展，初始化模拟对象并检查桩配置。
@ExtendWith(MockitoExtension.class)
// 会话、消息、反馈与历史流的所有者隔离及参数校验测试。
class RagConversationServiceTests {

    // 固定合法的会话 ULID，供归属查询和非法编号对照使用。
    private static final String SESSION_NO = "01K80000000000000000000001";
    // 固定合法消息 ULID，用于消息与反馈归属查询。
    private static final String MESSAGE_NO = "01K80000000000000000000002";
    // 固定同一生成流的追踪 ULID。
    private static final String TRACE_ID = "01K80000000000000000000003";
    // 固定由固定时钟得到的数据库比较时间。
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 14, 12, 0);

    // 由 Mockito 注入独立模拟对象，隔离真实外部依赖。
    @Mock
    // 保留会话与消息仓储，可模拟归属查询、实时授权和状态转换，由初始化方法重新创建。
    private RagConversationRepository repository;
    // 由 Mockito 注入独立模拟对象，隔离真实外部依赖。
    @Mock
    // 保留追踪及消息编号生成器，测试可固定输出合法 ULID，由初始化方法重新创建。
    private TraceIdGenerator idGenerator;
    // 由 Mockito 注入独立模拟对象，隔离真实外部依赖。
    @Mock
    // 保留当前登录主体提供器，用于模拟缺失身份或执行中换号，由初始化方法重新创建。
    private CurrentPrincipalProvider principals;

    // 保留会话业务服务，负责所有者校验、消息及反馈读写，由初始化方法重新创建。
    private RagConversationService service;

    @BeforeEach
    // 重新创建模拟仓储与被测服务，并固定时间或身份，让各测试相互独立。
    void setUp() {
        // 设置读取当前登录主体，以便复核身份是否改变时返回 Optional.of(。
        org.mockito.Mockito.lenient().when(principals.current()).thenReturn(Optional.of(
                new CurrentPrincipal(7, Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        // 设置重新从数据库检查账号当前是否仍有管理本人助手会话的权限时返回真，表示当前检查通过。
        org.mockito.Mockito.lenient().when(repository.canManageOwnSession(7)).thenReturn(true);
        // 重新安排当前测试变量，构造下一组输入或比对基准。
        service = new RagConversationService(repository, idGenerator, new ObjectMapper(),
                // 严格解析模型槽位 JSON 并核对当前消息原文。
                Clock.fixed(Instant.parse("2026-10-14T12:00:00Z"), ZoneOffset.UTC), principals);
    }

    @Test
    // 验证游客会话使用默认标题和三十天有效期，并保存归属信息。
    void createsGuestSessionWithThirtyDayExpiryAndDefaultTitle() {
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = guestOwner();
        // 设置模拟依赖时返回 SESSION_NO。
        when(idGenerator.next()).thenReturn(SESSION_NO);
        // 准备仓储创建完成后应原样返回的实体。
        ChatSession created = session(41L, owner);
        // 准备模拟行为：创建绑定所有者、标题和到期时间的会话，不访问真实外部服务。
        when(repository.createSession(any(Long.class), eq(SESSION_NO), eq(owner), eq(null),
                eq("New session"), eq(NOW), eq(NOW.plusDays(30)))).thenReturn(created);

        // 保存 result：创建绑定所有者、标题和到期时间的会话，供后续比较真实结果。
        ChatSession result = service.createSession(owner, null, "  ");

        // 检查result应与同一预期实例一致。
        assertThat(result).isSameAs(created);
        // 核对确实创建绑定所有者、标题和到期时间的会话，使用断言中给定的所有者、状态和业务参数。
        verify(repository).createSession(any(Long.class), eq(SESSION_NO), eq(owner), eq(null),
                eq("New session"), eq(NOW), eq(NOW.plusDays(30)));
    }

    @Test
    // 验证缺失所有者或同时携带用户与游客标识的歧义身份不能创建会话。
    void rejectsMissingOrAmbiguousOwner() {
        // 验证创建绑定所有者、标题和到期时间的会话必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.createSession(null, null, null))
                // 要求前述实际结果异常类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((ApiException) error).errorCode())
                // 要求前述实际结果等于 ErrorCode.VALIDATION_FAILED。
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
        // 验证创建绑定所有者、标题和到期时间的会话必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.createSession(
                new ConversationOwner(7L, new byte[32]), null, null))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class。
                .isInstanceOf(IllegalArgumentException.class);
        // 确认不会创建绑定所有者、标题和到期时间的会话；该分支必须在此副作用前停止。
        verify(repository, never()).createSession(any(Long.class), any(), any(), any(), any(), any(), any());
    }

    @Test
    // 验证商品编号、标题、消息、追踪编号、JSON 元数据及 token 数在写入前完成校验。
    void validatesProductTitleContentTraceMetadataAndTokenCount() {
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = guestOwner();
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.createSession(owner, "0", null));
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.createSession(owner, "1", "x".repeat(256)));
        // 设置模拟依赖时返回 SESSION_NO。
        when(idGenerator.next()).thenReturn(SESSION_NO);
        // 准备模拟行为：创建绑定所有者、标题和到期时间的会话，不访问真实外部服务。
        when(repository.createSession(any(Long.class), any(), any(), eq(1L), any(), any(), any()))
                // 让前述模拟依赖返回 session(42L, owner)，供被测流程继续检查。
                .thenReturn(session(42L, owner));
        // 创建绑定所有者、标题和到期时间的会话。
        service.createSession(owner, "1", "valid");
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.appendMessage(SESSION_NO, owner, ChatSenderType.USER, " ", null,
                TRACE_ID, 0, null));
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.appendMessage(SESSION_NO, owner, ChatSenderType.USER, "hello", null,
                "bad-trace", 0, null));
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.appendMessage(SESSION_NO, owner, ChatSenderType.USER, "hello", null,
                TRACE_ID, -1, null));
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.appendMessage(SESSION_NO, owner, ChatSenderType.USER, "hello", null,
                TRACE_ID, 0, "[]"));
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.appendMessage("42", owner, ChatSenderType.USER, "hello", null,
                TRACE_ID, 0, null));
    }

    @Test
    // 验证登录用户消息保存发送者编号、去除首尾空白并采用默认完成状态。
    void appendsUserMessageWithOwnerAndDefaultsStatus() {
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = new ConversationOwner(7L, null);
        // 准备固定时间内仍有效的合成聊天会话。
        ChatSession session = session(43L, owner);
        // 准备本用例要求返回的完整业务基准。
        ChatMessage expected = new ChatMessage(11L, MESSAGE_NO, 43L, 0, ChatSenderType.USER, 7L,
                "hello", ChatMessageStatus.COMPLETED, TRACE_ID, 3, "{\"source\":\"test\"}", NOW);
        // 设置模拟依赖时返回 MESSAGE_NO。
        when(idGenerator.next()).thenReturn(MESSAGE_NO);
        // 设置按当前所有者锁定仍有效的会话时返回 Optional.of(session)。
        when(repository.findOwnedActiveSessionForUpdate(SESSION_NO, owner, NOW)).thenReturn(Optional.of(session));
        // 准备模拟行为：向归属校验通过的会话追加消息，不访问真实外部服务。
        when(repository.appendMessage(any(Long.class), eq(MESSAGE_NO), eq(session), eq(ChatSenderType.USER),
                eq(7L), eq("hello"), any(byte[].class), eq(ChatMessageStatus.COMPLETED), eq(TRACE_ID), eq(3),
                eq("{\"source\":\"test\"}"), eq(NOW))).thenReturn(expected);

        // 保存 result：向归属校验通过的会话追加消息，供后续比较真实结果。
        ChatMessage result = service.appendMessage(SESSION_NO, owner, ChatSenderType.USER, " hello ", null,
                TRACE_ID, 3, "{\"source\":\"test\"}");

        // 检查result应与同一预期实例一致。
        assertThat(result).isSameAs(expected);
        // 核对确实向归属校验通过的会话追加消息，使用断言中给定的所有者、状态和业务参数。
        verify(repository).appendMessage(any(Long.class), eq(MESSAGE_NO), eq(session), eq(ChatSenderType.USER),
                eq(7L), eq("hello"), any(byte[].class), eq(ChatMessageStatus.COMPLETED), eq(TRACE_ID), eq(3),
                eq("{\"source\":\"test\"}"), eq(NOW));
    }

    @Test
    // 验证游客消息依然绑定所属会话，但不写入登录发送者编号。
    void appendsGuestMessageWithoutSenderUserId() {
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = guestOwner();
        // 准备固定时间内仍有效的合成聊天会话。
        ChatSession session = session(44L, owner);
        // 设置模拟依赖时返回 MESSAGE_NO。
        when(idGenerator.next()).thenReturn(MESSAGE_NO);
        // 设置按当前所有者锁定仍有效的会话时返回 Optional.of(session)。
        when(repository.findOwnedActiveSessionForUpdate(SESSION_NO, owner, NOW)).thenReturn(Optional.of(session));
        // 准备模拟行为：向归属校验通过的会话追加消息，不访问真实外部服务。
        when(repository.appendMessage(any(Long.class), eq(MESSAGE_NO), eq(session), eq(ChatSenderType.USER),
                eq(null), eq("hello"), any(byte[].class), eq(ChatMessageStatus.COMPLETED), eq(null), eq(0),
                eq(null), eq(NOW))).thenReturn(new ChatMessage(12L, MESSAGE_NO, 44L, 0, ChatSenderType.USER,
                        null, "hello", ChatMessageStatus.COMPLETED, null, 0, null, NOW));

        // 保存 result：向归属校验通过的会话追加消息，供后续比较真实结果。
        ChatMessage result = service.appendMessage(SESSION_NO, owner, ChatSenderType.USER, "hello", null, null, 0, null);

        // 检查发送者用户编号应为空。
        assertThat(result.senderUserId()).isNull();
        // 核对确实向归属校验通过的会话追加消息，使用断言中给定的所有者、状态和业务参数。
        verify(repository).appendMessage(any(Long.class), eq(MESSAGE_NO), eq(session), eq(ChatSenderType.USER),
                eq(null), eq("hello"), any(byte[].class), eq(ChatMessageStatus.COMPLETED), eq(null), eq(0), eq(null),
                eq(NOW));
    }

    @Test
    // 验证不存在或不属于当前所有者的会话统一返回未找到，且不追加消息。
    void hidesMissingOrWrongOwnerSessionAsNotFound() {
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = guestOwner();
        // 设置按当前所有者锁定仍有效的会话时返回空值，模拟身份、会话或活动提示词缺失。
        when(repository.findOwnedActiveSessionForUpdate(SESSION_NO, owner, NOW)).thenReturn(Optional.empty());

        // 验证向归属校验通过的会话追加消息必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.appendMessage(SESSION_NO, owner, ChatSenderType.USER, "hello", null, null, 0, null))
                // 要求前述实际结果异常类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((ApiException) error).errorCode())
                // 要求前述实际结果等于 ErrorCode.RESOURCE_NOT_FOUND。
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        // 确认不会向归属校验通过的会话追加消息；该分支必须在此副作用前停止。
        verify(repository, never()).appendMessage(any(Long.class), any(), any(), any(), any(), any(), any(), any(),
                any(), any(Integer.class), any(), any());
    }

    @Test
    // 验证游客摘要在构造和读取时均防御性复制，外部修改数组不能改变所有者。
    void ownerHashAccessorCannotMutateOwner() {
        // 准备捕获或生成的内容摘要，用于比较实际持久化值。
        byte[] hash = new byte[32];
        // 修改外部摘要数组，验证所有者内部通过复制保持原身份不变。
        hash[0] = 1;
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = new ConversationOwner(null, hash);
        // 准备从所有者读出的游客摘要副本，修改它不应改变原身份。
        byte[] exposed = owner.guestKeyHash();
        // 修改外部摘要数组，验证所有者内部通过复制保持原身份不变。
        exposed[0] = 9;

        // 检查仅供游客归属校验的凭证摘要应等于 (byte) 1。
        assertThat(owner.guestKeyHash()[0]).isEqualTo((byte) 1);
        // 修改外部摘要数组，验证所有者内部通过复制保持原身份不变。
        hash[0] = 8;
        // 检查仅供游客归属校验的凭证摘要应等于 (byte) 1。
        assertThat(owner.guestKeyHash()[0]).isEqualTo((byte) 1);
    }

    @Test
    // 验证会话列表按所有者隔离，并限制查询数量范围。
    void listsOwnedSessionsWithBoundedLimit() {
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = new ConversationOwner(7L, null);
        // 准备固定时间内仍有效的合成聊天会话。
        ChatSession session = session(46L, owner);
        // 设置查询当前所有者的会话列表时返回 java.util.List.of(session)。
        when(repository.findOwnedActiveSessions(owner, 20)).thenReturn(java.util.List.of(session));

        // 检查service.listSessions(owner, 20)应逐项且按顺序等于 session。
        assertThat(service.listSessions(owner, 20)).containsExactly(session);
        // 核对确实查询当前所有者的会话列表，使用断言中给定的所有者、状态和业务参数。
        verify(repository).findOwnedActiveSessions(owner, 20);
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.listSessions(owner, 0));
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.listSessions(owner, 51));
    }

    @Test
    // 验证会话删除使用归属受控的软删除，未匹配到可见会话时返回未找到。
    void softDeletesOwnedSessionAndHidesWrongOwner() {
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = new ConversationOwner(7L, null);
        // 设置软删除属于当前所有者的会话时返回真，表示当前检查通过。
        when(repository.softDeleteOwnedSession(SESSION_NO, owner, NOW)).thenReturn(true);

        service.deleteSession(SESSION_NO, owner);

        // 核对确实软删除属于当前所有者的会话，使用断言中给定的所有者、状态和业务参数。
        verify(repository).softDeleteOwnedSession(SESSION_NO, owner, NOW);
        // 设置软删除属于当前所有者的会话时返回假，表示当前授权或匹配失败。
        when(repository.softDeleteOwnedSession(SESSION_NO, owner, NOW)).thenReturn(false);
        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.deleteSession(SESSION_NO, owner))
                // 要求前述实际结果异常类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((ApiException) error).errorCode())
                // 要求前述实际结果等于 ErrorCode.RESOURCE_NOT_FOUND。
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    // 验证登录用户凭游客证明只能认领仍有效的游客会话，失效匹配不算成功。
    void claimsOnlyAnActiveGuestSessionForAnAuthenticatedUser() {
        // 准备持有游客摘要证明的原会话所有者。
        ConversationOwner guest = guestOwner();
        // 准备用于操作本人会话的登录用户。
        ConversationOwner user = new ConversationOwner(7L, null);
        // 设置模拟依赖时返回 TRACE_ID。
        when(idGenerator.next()).thenReturn(TRACE_ID);
        // 设置凭游客证明把有效会话认领到登录账号时返回真，表示当前检查通过。
        when(repository.claimGuestSession(SESSION_NO, guest, 7L, TRACE_ID, NOW)).thenReturn(true);

        service.claimSession(SESSION_NO, guest, user);

        // 核对确实凭游客证明把有效会话认领到登录账号，使用断言中给定的所有者、状态和业务参数。
        verify(repository).claimGuestSession(SESSION_NO, guest, 7L, TRACE_ID, NOW);
        // 设置凭游客证明把有效会话认领到登录账号时返回假，表示当前授权或匹配失败。
        when(repository.claimGuestSession(SESSION_NO, guest, 7L, TRACE_ID, NOW)).thenReturn(false);
        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.claimSession(SESSION_NO, guest, user))
                // 要求前述实际结果异常类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((ApiException) error).errorCode())
                // 要求前述实际结果等于 ErrorCode.RESOURCE_NOT_FOUND。
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    // 验证认领同时需要游客凭证及登录用户身份，缺一不可。
    void rejectsClaimWithoutBothGuestProofAndJwtOwner() {
        // 准备持有游客摘要证明的原会话所有者。
        ConversationOwner guest = guestOwner();
        // 验证当前代码中的非法输入或失败调用必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.claimSession(SESSION_NO, guest, guest))
                // 要求前述实际结果异常类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((ApiException) error).errorCode())
                // 要求前述实际结果等于 ErrorCode.UNAUTHORIZED。
                .isEqualTo(ErrorCode.UNAUTHORIZED);
        // 验证非法参数不能构造仅包含账号编号或游客摘要之一的所有者；后续核对具体拒绝类型。
        assertThatThrownBy(() -> service.claimSession(SESSION_NO, null, new ConversationOwner(7L, null)))
                // 要求前述实际结果异常类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((ApiException) error).errorCode())
                // 要求前述实际结果等于 ErrorCode.UNAUTHORIZED。
                .isEqualTo(ErrorCode.UNAUTHORIZED);
        // 确认不会凭游客证明把有效会话认领到登录账号；该分支必须在此副作用前停止。
        verify(repository, never()).claimGuestSession(any(), any(), any(Long.class), any(), any());
    }

    @Test
    // 验证登录用户反馈对消息编号、原因枚举和备注去空白并规范化后保存。
    void savesAuthenticatedFeedbackWithNormalizedValues() {
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = new ConversationOwner(7L, null);
        // 准备本用例要求返回的完整业务基准。
        RagMessageFeedback expected = new RagMessageFeedback(91L, MESSAGE_NO, 92L, 7L, 1,
                RagFeedbackReason.NOT_RELEVANT, "too broad", NOW);
        // 准备模拟行为：保存属于当前所有者的助手消息反馈，不访问真实外部服务。
        when(repository.saveOwnedFeedback(MESSAGE_NO, owner, 1, RagFeedbackReason.NOT_RELEVANT,
                "too broad", NOW)).thenReturn(expected);

        // 记录 result 对应的实际业务结果，供后续检查状态、内容与副作用。
        RagMessageFeedback result = service.saveFeedback("  " + MESSAGE_NO.toLowerCase() + "  ", owner,
                1, " not_relevant ", "  too broad  ");

        // 检查result应与同一预期实例一致。
        assertThat(result).isSameAs(expected);
        // 核对确实保存属于当前所有者的助手消息反馈，使用断言中给定的所有者、状态和业务参数。
        verify(repository).saveOwnedFeedback(MESSAGE_NO, owner, 1, RagFeedbackReason.NOT_RELEVANT,
                "too broad", NOW);
    }

    @Test
    // 验证游客反馈通过相同的归属受控仓储保存，用户编号为空。
    void savesGuestFeedbackThroughTheSameOwnerScopedRepository() {
        // 准备持有游客摘要证明的原会话所有者。
        ConversationOwner guest = guestOwner();
        // 准备本用例要求返回的完整业务基准。
        var expected = new RagMessageFeedback(91L, MESSAGE_NO, 92L, null, -1,
                RagFeedbackReason.FACTUAL_ERROR, "incorrect", NOW);
        // 准备模拟行为：保存属于当前所有者的助手消息反馈，不访问真实外部服务。
        when(repository.saveOwnedFeedback(MESSAGE_NO, guest, -1, RagFeedbackReason.FACTUAL_ERROR,
                "incorrect", NOW)).thenReturn(expected);
        // 检查service.saveFeedback(MESSAGE_NO, guest, -1, "FACTUAL_ERROR", " incorrect ")；接下来的断言核对精确值、顺序或可用性。
        assertThat(service.saveFeedback(MESSAGE_NO, guest, -1, "FACTUAL_ERROR", " incorrect "))
                // 要求前述实际结果与同一预期实例一致。
                .isSameAs(expected);
    }

    @Test
    // 验证非法评分、消息编号、原因或含敏感键的备注在访问仓储前被拒绝。
    void rejectsInvalidFeedbackBeforeRepository() {
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.saveFeedback(MESSAGE_NO, new ConversationOwner(7L, null), 0, null, null));
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.saveFeedback("not-a-message", new ConversationOwner(7L, null), 1, null, null));
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.saveFeedback(MESSAGE_NO, new ConversationOwner(7L, null), 1,
                "not-supported", null));
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.saveFeedback(MESSAGE_NO, new ConversationOwner(7L, null), 1,
                null, "contains api_key material"));
        // 确认不会保存属于当前所有者的助手消息反馈；该分支必须在此副作用前停止。
        verify(repository, never()).saveOwnedFeedback(any(), any(), any(Integer.class), any(), any(), any());
    }

    @Test
    // 验证消息列表多取一条用于翻页判断，并校验数量上限和规范化会话编号。
    void listsOwnedMessagesWithOneLookaheadAndValidatesLimit() {
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = new ConversationOwner(7L, null);
        // 准备用于比较发送者、状态或历史投影的合成消息。
        RagMessageView message = new RagMessageView(MESSAGE_NO, 0, ChatSenderType.ASSISTANT, "answer",
                ChatMessageStatus.COMPLETED, NOW, java.util.List.of(),null);
        // 设置按所有者读取会话消息与翻页预取记录时返回 java.util.List.of(message)。
        when(repository.findOwnedMessages(SESSION_NO, owner, 21, NOW)).thenReturn(java.util.List.of(message));

        // 检查service.listMessages(" " + SESSION_NO.toLowerCase() + " ", owner, 20)；接下来的断言核对精确值、顺序或可用性。
        assertThat(service.listMessages("  " + SESSION_NO.toLowerCase() + " ", owner, 20))
                // 要求前述实际结果逐项且按顺序等于 message。
                .containsExactly(message);
        // 核对确实按所有者读取会话消息与翻页预取记录，使用断言中给定的所有者、状态和业务参数。
        verify(repository).findOwnedMessages(SESSION_NO, owner, 21, NOW);
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.listMessages(SESSION_NO, owner, 0));
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.listMessages(SESSION_NO, owner, 101));
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.listMessages("bad", owner, 20));
    }

    @Test
    // 验证只按合法追踪编号查询当前所有者的助手流，非法或不可见流不能返回。
    void resolvesOnlyAnOwnedAssistantStreamByValidatedTraceId() {
        // 准备本次测试会话的归属身份。
        ConversationOwner owner = new ConversationOwner(7L, null);
        // 准备本用例要求返回的完整业务基准。
        RagOwnedAssistantStream expected = new RagOwnedAssistantStream(TRACE_ID, SESSION_NO, MESSAGE_NO,
                ChatMessageStatus.STREAMING);
        // 设置按所有者和追踪编号读取助手流归属时返回 Optional.of(expected)。
        when(repository.findOwnedAssistantStream(TRACE_ID, owner, NOW)).thenReturn(Optional.of(expected));

        // 检查按所有者和追踪编号读取助手流归属后的结果应与同一预期实例一致。
        assertThat(service.findOwnedAssistantStream(TRACE_ID.toLowerCase(), owner)).isSameAs(expected);
        // 核对确实按所有者和追踪编号读取助手流归属，使用断言中给定的所有者、状态和业务参数。
        verify(repository).findOwnedAssistantStream(TRACE_ID, owner, NOW);

        // 设置按所有者和追踪编号读取助手流归属时返回空值，模拟身份、会话或活动提示词缺失。
        when(repository.findOwnedAssistantStream(TRACE_ID, owner, NOW)).thenReturn(Optional.empty());
        // 验证按所有者和追踪编号读取助手流归属必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.findOwnedAssistantStream(TRACE_ID, owner))
                // 要求前述实际结果异常类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((ApiException) error).errorCode())
                // 要求前述实际结果等于 ErrorCode.RESOURCE_NOT_FOUND。
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
        // 验证该非法业务输入在写入前返回参数校验错误。
        assertValidation(() -> service.findOwnedAssistantStream("bad-trace", owner));
    }

    // 验证游客凭证对应的当前会话操作不依赖当前登录客户的权限记录。
    private ConversationOwner guestOwner() {
        // 准备捕获或生成的内容摘要，用于比较实际持久化值。
        byte[] hash = new byte[32];
        // 修改外部摘要数组，验证所有者内部通过复制保持原身份不变。
        hash[0] = 7;
        // 返回仅包含账号编号或游客摘要之一的所有者，字段由本辅助方法参数和固定测试基准提供。
        return new ConversationOwner(null, hash);
    }

    // 按编号与所有者构造有效聊天会话，并保持测试固定时间。 参数：id 表示合成编号或当前要模拟的账号标识；owner 表示会话归属身份，只允许账号与游客摘要之一。
    private ChatSession session(long id, ConversationOwner owner) {
        // 返回归属明确且有效期固定的合成会话，字段由本辅助方法参数和固定测试基准提供。
        return new ChatSession(id, SESSION_NO, owner.userId(), null, "New session", "ACTIVE", NOW, NOW.plusDays(30),
                0, NOW, NOW);
    }

    // 运行传入动作并确认业务校验失败，防止非法输入进入仓储。
    private void assertValidation(org.assertj.core.api.ThrowableAssert.ThrowingCallable executable) {
        // 验证当前代码中的非法输入或失败调用必须抛出异常，且异常类型为 ApiException.class。
        assertThatThrownBy(executable).isInstanceOf(ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((ApiException) error).errorCode())
                // 要求前述实际结果等于 ErrorCode.VALIDATION_FAILED。
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
    }
}
