// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 any，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 anyInt，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.anyInt;
// 引入 Mockito 的 anyLong，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 Mockito 的 eq，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.eq;
// 引入 Mockito 的 mock，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 never，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.never;
// 引入 Mockito 的 times，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.times;
// 引入 Mockito 的 verify，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.when;

// 引入被测 RAG 协作者或数据模型 RagConversationService。
import com.example.smartmall.rag.application.RagConversationService;
// 引入被测 RAG 协作者或数据模型 ChatMessageStatus。
import com.example.smartmall.rag.domain.ChatMessageStatus;
// 引入被测 RAG 协作者或数据模型 ChatSenderType。
import com.example.smartmall.rag.domain.ChatSenderType;
// 引入被测 RAG 协作者或数据模型 ConversationOwner。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入被测 RAG 协作者或数据模型 RagConversationRepository。
import com.example.smartmall.rag.domain.RagConversationRepository;
// 引入被测 RAG 协作者或数据模型 RagMessageView。
import com.example.smartmall.rag.domain.RagMessageView;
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
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入集合或工具类型 Optional，构造有界测试输入与结果。
import java.util.Optional;
// 引入集合或工具类型 Set，构造有界测试输入与结果。
import java.util.Set;
// 引入并发工具 AtomicBoolean，控制异步任务顺序并观察取消结果。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入并发工具 AtomicLong，控制异步任务顺序并观察取消结果。
import java.util.concurrent.atomic.AtomicLong;
// 引入 JUnit 的 BeforeEach，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.BeforeEach;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 QueryTimeoutException，供当前测试构造依赖、输入或读取结果。
import org.springframework.dao.QueryTimeoutException;

// 会话消息列表读取的实时身份与数据库权限边界测试。
class AssistantSessionMessagesAuthorityServiceTests {
    // 固定合法的会话 ULID，供归属查询和非法编号对照使用。
    static final String SESSION_NO = "01K80000000000000000000001";
    // 固定仅带 32 字节凭证摘要的游客身份。
    static final ConversationOwner GUEST = new ConversationOwner(null, new byte[32]);
    // 固定用户 7 的登录身份，不携带游客摘要。
    static final ConversationOwner USER = new ConversationOwner(7L, null);
    // 固定由固定时钟得到的数据库比较时间。
    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 2, 7, 0);
    // 固定包含用户明确偏好的原始消息样例。
    static final RagMessageView MESSAGE = new RagMessageView("01K80000000000000000000002", 0,
            ChatSenderType.ASSISTANT, "answer", ChatMessageStatus.COMPLETED, NOW, List.of(), null);
    // 模拟会话与消息仓储，可模拟归属查询、实时授权和状态转换，隔离外部调用。
    final RagConversationRepository repository = mock(RagConversationRepository.class);
    // 模拟追踪及消息编号生成器，测试可固定输出合法 ULID，隔离外部调用。
    final TraceIdGenerator traces = mock(TraceIdGenerator.class);
    // 模拟当前登录主体提供器，用于模拟缺失身份或执行中换号，隔离外部调用。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 创建会话业务服务，负责所有者校验、消息及反馈读写，注入当前测试的模拟协作者。
    final RagConversationService service = new RagConversationService(
            repository, traces, new ObjectMapper(),
            // 严格解析模型槽位 JSON 并核对当前消息原文。
            Clock.fixed(Instant.parse("2026-11-02T07:00:00Z"), ZoneOffset.UTC), principals);

    // 每个用例先准备用户 7 的登录主体与数据库当前授权，单个测试再覆盖要拒绝的环节。
    @BeforeEach void actor() {
        // 设置读取当前登录主体，以便复核身份是否改变时返回指定登录账号、角色与权限声明。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        // 设置重新从数据库检查账号当前是否仍有管理本人助手会话的权限时返回真，表示当前检查通过。
        when(repository.canManageOwnSession(7)).thenReturn(true);
        // 设置按所有者读取会话消息与翻页预取记录时返回 List.of(MESSAGE)。
        when(repository.findOwnedMessages(eq(SESSION_NO), eq(USER), eq(51), any())).thenReturn(List.of(MESSAGE));
    }

    // 验证缺少登录主体时，会话消息列表读取在访问业务数据前返回未认证。
    @Test void missingPrincipalIsUnauthorizedBeforeRead() {
        // 设置读取当前登录主体，以便复核身份是否改变时返回空值，模拟身份、会话或活动提示词缺失。
        when(principals.current()).thenReturn(Optional.empty());
        // 验证会话消息列表读取抛出未认证。
        expect(() -> messages(), ErrorCode.UNAUTHORIZED);
        // 确认不会按所有者读取会话消息与翻页预取记录；该分支必须在此副作用前停止。
        verify(repository, never()).findOwnedMessages(any(), any(), anyInt(), any());
    }

    // 验证会话中残留的授权声明不能代替数据库实时授权；已撤权账号不能执行会话消息列表读取。
    @Test void forgedSessionGrantCannotReplaceFreshDatabaseGrant() {
        // 设置重新从数据库检查账号当前是否仍有管理本人助手会话的权限时返回假，表示当前授权或匹配失败。
        when(repository.canManageOwnSession(7)).thenReturn(false);
        // 验证会话消息列表读取抛出禁止访问。
        expect(() -> messages(), ErrorCode.ACCESS_DENIED);
        // 确认不会按所有者读取会话消息与翻页预取记录；该分支必须在此副作用前停止。
        verify(repository, never()).findOwnedMessages(any(), any(), anyInt(), any());
    }

    // 验证请求所有者与当前登录账号不一致时，在会话消息列表读取前拒绝访问。
    @Test void actorMismatchIsDeniedBeforeRead() {
        // 验证会话消息列表读取抛出指定业务错误。
        expect(() -> service.listMessages(SESSION_NO, new ConversationOwner(8L, null), 50),
                ErrorCode.ACCESS_DENIED);
        // 确认不会按所有者读取会话消息与翻页预取记录；该分支必须在此副作用前停止。
        verify(repository, never()).findOwnedMessages(any(), any(), anyInt(), any());
    }

    // 验证当前主体及数据库授权始终有效时，会话消息列表读取成功，并完成预期的多次授权复核。
    @Test void stillGrantedMessagesSucceed() {
        // 检查service.listMessages(SESSION_NO, USER, 50)应逐项且按顺序等于 MESSAGE。
        assertThat(service.listMessages(SESSION_NO, USER, 50)).containsExactly(MESSAGE);
        // 核对确实重新从数据库检查账号当前是否仍有管理本人助手会话的权限，且恰好调用 2 次。
        verify(repository, times(2)).canManageOwnSession(7);
        // 核对确实按所有者读取会话消息与翻页预取记录，使用断言中给定的所有者、状态和业务参数。
        verify(repository).findOwnedMessages(eq(SESSION_NO), eq(USER), eq(51), any());
    }

    // 验证游客凭证对应的会话消息列表读取不依赖当前登录客户的权限记录。
    @Test void guestMessagesDoNotRequireCurrentCustomerGrant() {
        // 设置按所有者读取会话消息与翻页预取记录时返回 List.of()。
        when(repository.findOwnedMessages(eq(SESSION_NO), eq(GUEST), eq(51), any())).thenReturn(List.of());
        // 检查service.listMessages(SESSION_NO, GUEST, 50)应为空集合。
        assertThat(service.listMessages(SESSION_NO, GUEST, 50)).isEmpty();
        // 核对确实按所有者读取会话消息与翻页预取记录，使用断言中给定的所有者、状态和业务参数。
        verify(repository).findOwnedMessages(eq(SESSION_NO), eq(GUEST), eq(51), any());
        // 确认不会重新从数据库检查账号当前是否仍有管理本人助手会话的权限；该分支必须在此副作用前停止。
        verify(repository, never()).canManageOwnSession(anyLong());
    }

    // 模拟会话消息列表读取期间数据库权限被撤销，验证后续复核会拒绝返回成功结果。
    @Test void messagesThenCurrentGrantRevocationIsDenied() {
        // 准备入口检查后是否已经执行到需要撤权的位置。
        var after = new AtomicBoolean();
        // 在重新从数据库检查账号当前是否仍有管理本人助手会话的权限时执行回调，精确安排状态变化、异步输出或返回结果。
        when(repository.canManageOwnSession(7)).thenAnswer(invocation -> !after.get());
        // 在按所有者读取会话消息与翻页预取记录时执行回调，精确安排状态变化、异步输出或返回结果。
        when(repository.findOwnedMessages(eq(SESSION_NO), eq(USER), eq(51), any())).thenAnswer(invocation -> {
            // 把“已执行到依赖调用”的标记设为真，使下一次数据库权限检查返回已撤权。
            after.set(true);
            // 返回合成的 List.of(MESSAGE) 列表，复核失败时这些数据不得暴露给调用方。
            return List.of(MESSAGE);
        });
        // 验证会话消息列表读取抛出禁止访问。
        expect(() -> messages(), ErrorCode.ACCESS_DENIED);
        // 核对确实按所有者读取会话消息与翻页预取记录，使用断言中给定的所有者、状态和业务参数。
        verify(repository).findOwnedMessages(eq(SESSION_NO), eq(USER), eq(51), any());
    }

    // 模拟会话消息列表读取期间当前登录账号改变，验证后续复核阻止跨身份继续操作。
    @Test void messagesThenIdentityChangeIsDenied() {
        // 准备可在模拟回调中切换的当前账号编号。
        var id = new AtomicLong(7);
        // 在读取当前登录主体，以便复核身份是否改变时执行回调，精确安排状态变化、异步输出或返回结果。
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        // 设置重新从数据库检查账号当前是否仍有管理本人助手会话的权限时返回真，表示当前检查通过。
        when(repository.canManageOwnSession(anyLong())).thenReturn(true);
        // 在按所有者读取会话消息与翻页预取记录时执行回调，精确安排状态变化、异步输出或返回结果。
        when(repository.findOwnedMessages(eq(SESSION_NO), eq(USER), eq(51), any())).thenAnswer(invocation -> {
            // 在查到会话后把当前账号由 7 改为 8，验证后续身份复核能发现换号。
            id.set(8);
            // 返回合成的 List.of(MESSAGE) 列表，复核失败时这些数据不得暴露给调用方。
            return List.of(MESSAGE);
        });
        // 验证会话消息列表读取抛出禁止访问。
        expect(() -> messages(), ErrorCode.ACCESS_DENIED);
    }

    // 验证非法编号、内容或边界参数在会话消息列表读取的业务读写前被拒绝，且不触发后续依赖。
    @Test void invalidLimitIsRejectedBeforeRead() {
        // 验证会话消息列表读取抛出参数校验失败。
        expect(() -> service.listMessages(SESSION_NO, USER, 0), ErrorCode.VALIDATION_FAILED);
        // 验证会话消息列表读取抛出参数校验失败。
        expect(() -> service.listMessages(SESSION_NO, USER, 101), ErrorCode.VALIDATION_FAILED);
        // 确认不会重新从数据库检查账号当前是否仍有管理本人助手会话的权限；该分支必须在此副作用前停止。
        verify(repository, never()).canManageOwnSession(anyLong());
        // 确认不会按所有者读取会话消息与翻页预取记录；该分支必须在此副作用前停止。
        verify(repository, never()).findOwnedMessages(any(), any(), anyInt(), any());
    }

    // 验证非法编号、内容或边界参数在会话消息列表读取的业务读写前被拒绝，且不触发后续依赖。
    @Test void invalidSessionIdIsRejectedBeforeRead() {
        // 验证会话消息列表读取抛出参数校验失败。
        expect(() -> service.listMessages("NOT-AN-ID", USER, 50), ErrorCode.VALIDATION_FAILED);
        // 确认不会重新从数据库检查账号当前是否仍有管理本人助手会话的权限；该分支必须在此副作用前停止。
        verify(repository, never()).canManageOwnSession(anyLong());
        // 确认不会按所有者读取会话消息与翻页预取记录；该分支必须在此副作用前停止。
        verify(repository, never()).findOwnedMessages(any(), any(), anyInt(), any());
    }

    // 验证实时授权数据库超时转换为依赖不可用，不能继续执行会话消息列表读取。
    @Test void authorizationDatabaseFailureIsUnavailable() {
        // 使重新从数据库检查账号当前是否仍有管理本人助手会话的权限抛出本场景指定异常，观察错误传播与后续调用边界。
        when(repository.canManageOwnSession(7)).thenThrow(new QueryTimeoutException("synthetic"));
        // 验证会话消息列表读取抛出依赖不可用。
        expect(() -> messages(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认不会按所有者读取会话消息与翻页预取记录；该分支必须在此副作用前停止。
        verify(repository, never()).findOwnedMessages(any(), any(), anyInt(), any());
    }

    // 以默认会话、用户 7 和本用例合法参数执行会话消息列表读取，供失败路径复用。
    void messages() {
        service.listMessages(SESSION_NO, USER, 50);
    }

    // 运行传入 action，并同时校验抛出的类型和业务错误码 code；复用各权限拒绝断言。 参数：action 表示需要触发并校验异常的业务动作；code 表示预期的业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 运行参数传入的业务动作，确认抛出 ApiException，后续断言同时检查精确错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 检查接口业务错误码应等于 code。
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
