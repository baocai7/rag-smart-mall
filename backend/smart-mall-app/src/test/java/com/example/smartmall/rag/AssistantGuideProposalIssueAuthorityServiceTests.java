// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 any，用于模拟依赖行为或核对调用边界。
import static org.mockito.ArgumentMatchers.any;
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

// 引入目录领域类型 GuideCatalogConfirmationService，构造商品约束或模拟目录验证。
import com.example.smartmall.catalog.application.GuideCatalogConfirmationService;
// 引入被测 RAG 协作者或数据模型 GuideProposalTransactionService。
import com.example.smartmall.rag.application.GuideProposalTransactionService;
// 引入被测 RAG 协作者或数据模型 GuideSlotMappingService。
import com.example.smartmall.rag.application.GuideSlotMappingService;
// 引入被测 RAG 协作者或数据模型 GuideStateProperties。
import com.example.smartmall.rag.application.GuideStateProperties;
// 引入被测 RAG 协作者或数据模型 GuideTurnProjectionService。
import com.example.smartmall.rag.application.GuideTurnProjectionService;
// 引入被测 RAG 协作者或数据模型 ChatSession。
import com.example.smartmall.rag.domain.ChatSession;
// 引入被测 RAG 协作者或数据模型 ConversationOwner。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入被测 RAG 协作者或数据模型 GuideProposal。
import com.example.smartmall.rag.domain.GuideProposal;
// 引入被测 RAG 协作者或数据模型 GuideProposalStore。
import com.example.smartmall.rag.domain.GuideProposalStore;
// 引入被测 RAG 协作者或数据模型 GuideSlots。
import com.example.smartmall.rag.domain.GuideSlots;
// 引入被测 RAG 协作者或数据模型 GuideStateSnapshot。
import com.example.smartmall.rag.domain.GuideStateSnapshot;
// 引入被测 RAG 协作者或数据模型 GuideStateStore。
import com.example.smartmall.rag.domain.GuideStateStore;
// 引入被测 RAG 协作者或数据模型 RagConversationRepository。
import com.example.smartmall.rag.domain.RagConversationRepository;
// 引入共享类型 ApiException，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.ApiException;
// 引入共享类型 ErrorCode，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.ErrorCode;
// 引入共享类型 CurrentPrincipal，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入共享类型 CurrentPrincipalProvider，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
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
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入集合或工具类型 Map，构造有界测试输入与结果。
import java.util.Map;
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

// 导购提案签发的实时身份与数据库权限边界测试。
class AssistantGuideProposalIssueAuthorityServiceTests {
    // 固定合法的会话 ULID，供归属查询和非法编号对照使用。
    static final String SESSION_NO = "01K80000000000000000000001";
    // 固定当前导购状态修订号，用于阻止旧请求覆盖新状态。
    static final String REV = "00000000-0000-0000-0000-000000000001";
    // 固定待确认提案令牌，只能用于其绑定版本。
    static final String TOKEN = "00000000-0000-0000-0000-000000000002";
    // 固定目录指纹，用于发现确认前的商品目录变化。
    static final String STAMP = "a".repeat(64);
    // 固定仅带 32 字节凭证摘要的游客身份。
    static final ConversationOwner GUEST = new ConversationOwner(null, new byte[32]);
    // 固定用户 7 的登录身份，不携带游客摘要。
    static final ConversationOwner USER = new ConversationOwner(7L, null);
    // 固定固定 UTC 时钟，避免会话到期和权限检查依赖运行时间。
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-02T08:00:00Z"), ZoneOffset.UTC);
    // 固定由固定时钟得到的数据库比较时间。
    static final LocalDateTime NOW = LocalDateTime.ofInstant(CLOCK.instant(), ZoneOffset.UTC);
    // 固定归用户 7 所有且仍有效的合成会话。
    static final ChatSession SESSION = new ChatSession(
            1, SESSION_NO, 7L, null, "synthetic", "ACTIVE", null, NOW.plusDays(1), 0, null, null);
    // 准备本轮明确要保存的服务端偏好槽位。
    static final GuideSlots SLOTS = new GuideSlots("7", null, null, null, Map.of(), List.of(), true);
    // 准备当前已确认导购状态，作为修订号及轮次的比较基准。
    static final GuideStateSnapshot CURRENT = new GuideStateSnapshot(REV, 0, GuideSlots.empty(), true);
    // 准备已完成目录映射且仍需用户确认的槽位结果。
    static final GuideSlotMappingService.Result MAPPED = new GuideSlotMappingService.Result(
            "REVIEW_REQUIRED", null, SLOTS, true, null, null, "EXPLICIT_SLOT_EDIT");
    // 准备绑定当前版本和目录指纹的待确认提案。
    static final GuideProposal PROPOSAL = new GuideProposal(TOKEN, REV, SLOTS, STAMP, null, null, null, "EXPLICIT_SLOT_EDIT");
    // 准备携带确认令牌和剩余有效期的已签发提案。
    static final GuideProposalStore.Issued ISSUED = new GuideProposalStore.Issued(PROPOSAL, 5_000);
    // 模拟会话与消息仓储，可模拟归属查询、实时授权和状态转换，隔离外部调用。
    final RagConversationRepository sessions = mock(RagConversationRepository.class);
    // 模拟所有者隔离的导购状态缓存，支持修订号 CAS，隔离外部调用。
    final GuideStateStore states = mock(GuideStateStore.class);
    // 模拟待确认导购提案存储，保存令牌、目录指纹及应用结果，隔离外部调用。
    final GuideProposalStore proposals = mock(GuideProposalStore.class);
    // 模拟目录证明服务，检查分类、规格与品牌仍与当前目录一致，隔离外部调用。
    final GuideCatalogConfirmationService catalog = mock(GuideCatalogConfirmationService.class);
    // 模拟持久化轮次到导购状态的投影协调器，隔离外部调用。
    final GuideTurnProjectionService projections = mock(GuideTurnProjectionService.class);
    // 模拟当前登录主体提供器，用于模拟缺失身份或执行中换号，隔离外部调用。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 创建提案事务服务，负责签发和确认时的所有者与版本校验，注入当前测试的模拟协作者。
    final GuideProposalTransactionService service = new GuideProposalTransactionService(
            sessions, states, proposals, catalog, new GuideStateProperties(null, null), CLOCK, projections, principals);

    // 每个用例先准备用户 7 的登录主体与数据库当前授权，单个测试再覆盖要拒绝的环节。
    @BeforeEach void actor() {
        // 设置读取当前登录主体，以便复核身份是否改变时返回指定登录账号、角色与权限声明。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        // 设置重新从数据库检查账号当前是否仍有管理本人助手会话的权限时返回真，表示当前检查通过。
        when(sessions.canManageOwnSession(7)).thenReturn(true);
        // 准备模拟行为：按当前所有者锁定仍有效的会话，不访问真实外部服务。
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                // 返回仍有效的会话实体，后续必须继续核验当前授权。
                .thenReturn(Optional.of(SESSION));
        // 设置按会话及所有者读取导购偏好快照时返回 CURRENT。
        when(states.read(1L, USER)).thenReturn(CURRENT);
        // 设置验证当前分类、规格与品牌并生成目录一致性指纹时返回 Optional.of(STAMP)。
        when(catalog.fingerprint("7", Map.of(), List.of())).thenReturn(Optional.of(STAMP));
        // 准备模拟行为：签发来源为显式编辑且无需模型版本的待确认提案，不访问真实外部服务。
        when(proposals.issueExplicit(eq(1L), eq(USER), eq(CURRENT), eq(SLOTS), eq(STAMP), any(Duration.class)))
                // 让前述模拟依赖返回 ISSUED，供被测流程继续检查。
                .thenReturn(ISSUED);
    }

    // 验证缺少登录主体时，导购提案签发在访问业务数据前返回未认证。
    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        // 设置读取当前登录主体，以便复核身份是否改变时返回空值，模拟身份、会话或活动提示词缺失。
        when(principals.current()).thenReturn(Optional.empty());
        // 验证导购提案签发抛出未认证。
        expect(() -> issue(), ErrorCode.UNAUTHORIZED);
        // 确认不会先协调持久化轮次到缓存的状态投影；该分支必须在此副作用前停止。
        verify(projections, never()).reconcile(any(), any());
        // 确认不会签发来源为显式编辑且无需模型版本的待确认提案；该分支必须在此副作用前停止。
        verify(proposals, never()).issueExplicit(anyLong(), any(), any(), any(), any(), any());
    }

    // 验证会话中残留的授权声明不能代替数据库实时授权；已撤权账号不能执行导购提案签发。
    @Test void forgedSessionGrantCannotReplaceFreshDatabaseGrant() {
        // 设置重新从数据库检查账号当前是否仍有管理本人助手会话的权限时返回假，表示当前授权或匹配失败。
        when(sessions.canManageOwnSession(7)).thenReturn(false);
        // 验证导购提案签发抛出禁止访问。
        expect(() -> issue(), ErrorCode.ACCESS_DENIED);
        // 确认不会按当前所有者锁定仍有效的会话；该分支必须在此副作用前停止。
        verify(sessions, never()).findOwnedActiveSessionForUpdate(any(), any(ConversationOwner.class), any());
        // 确认不会先协调持久化轮次到缓存的状态投影；该分支必须在此副作用前停止。
        verify(projections, never()).reconcile(any(), any());
        // 确认不会签发来源为显式编辑且无需模型版本的待确认提案；该分支必须在此副作用前停止。
        verify(proposals, never()).issueExplicit(anyLong(), any(), any(), any(), any(), any());
    }

    // 验证请求所有者与当前登录账号不一致时，在导购提案签发前拒绝访问。
    @Test void actorMismatchIsDeniedBeforeWrite() {
        // 验证保存绑定当前修订号和目录证明的待确认提案抛出指定业务错误。
        expect(() -> service.issue(SESSION_NO, new ConversationOwner(8L, null), REV, MAPPED),
                ErrorCode.ACCESS_DENIED);
        // 确认不会先协调持久化轮次到缓存的状态投影；该分支必须在此副作用前停止。
        verify(projections, never()).reconcile(any(), any());
        // 确认不会签发来源为显式编辑且无需模型版本的待确认提案；该分支必须在此副作用前停止。
        verify(proposals, never()).issueExplicit(anyLong(), any(), any(), any(), any(), any());
    }

    // 验证当前主体及数据库授权始终有效时，导购提案签发成功，并完成预期的多次授权复核。
    @Test void stillGrantedIssueSucceeds() {
        // 检查保存绑定当前修订号和目录证明的待确认提案后的结果应与同一预期实例一致。
        assertThat(service.issue(SESSION_NO, USER, REV, MAPPED)).isSameAs(ISSUED);
        // 核对确实重新从数据库检查账号当前是否仍有管理本人助手会话的权限，且恰好调用 3 次。
        verify(sessions, times(3)).canManageOwnSession(7);
        // 核对确实先协调持久化轮次到缓存的状态投影，使用断言中给定的所有者、状态和业务参数。
        verify(projections).reconcile(SESSION, USER);
        // 核对确实签发来源为显式编辑且无需模型版本的待确认提案，使用断言中给定的所有者、状态和业务参数。
        verify(proposals).issueExplicit(eq(1L), eq(USER), eq(CURRENT), eq(SLOTS), eq(STAMP), any(Duration.class));
    }

    // 验证游客凭证对应的导购提案签发不依赖当前登录客户的权限记录。
    @Test void guestIssueDoesNotRequireCurrentCustomerGrant() {
        // 准备仅归游客摘要所有且仍有效的会话。
        var guestSession = new ChatSession(
                1, SESSION_NO, null, null, "synthetic", "ACTIVE", null, NOW.plusDays(1), 0, null, null);
        // 准备模拟行为：按当前所有者锁定仍有效的会话，不访问真实外部服务。
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(GUEST), eq(NOW)))
                // 让前述模拟依赖返回 Optional.of(guestSession)，供被测流程继续检查。
                .thenReturn(Optional.of(guestSession));
        // 设置按会话及所有者读取导购偏好快照时返回 CURRENT。
        when(states.read(1L, GUEST)).thenReturn(CURRENT);
        // 准备模拟行为：签发来源为显式编辑且无需模型版本的待确认提案，不访问真实外部服务。
        when(proposals.issueExplicit(eq(1L), eq(GUEST), eq(CURRENT), eq(SLOTS), eq(STAMP), any(Duration.class)))
                // 让前述模拟依赖返回 ISSUED，供被测流程继续检查。
                .thenReturn(ISSUED);
        // 检查保存绑定当前修订号和目录证明的待确认提案后的结果应与同一预期实例一致。
        assertThat(service.issue(SESSION_NO, GUEST, REV, MAPPED)).isSameAs(ISSUED);
        // 确认不会重新从数据库检查账号当前是否仍有管理本人助手会话的权限；该分支必须在此副作用前停止。
        verify(sessions, never()).canManageOwnSession(anyLong());
    }

    // 模拟导购提案签发期间数据库权限被撤销，验证后续复核会拒绝返回成功结果。
    @Test void issueThenCurrentGrantRevocationIsDenied() {
        // 准备入口检查后是否已经执行到需要撤权的位置。
        var after = new AtomicBoolean();
        // 在重新从数据库检查账号当前是否仍有管理本人助手会话的权限时执行回调，精确安排状态变化、异步输出或返回结果。
        when(sessions.canManageOwnSession(7)).thenAnswer(invocation -> !after.get());
        // 在按当前所有者锁定仍有效的会话时执行回调，精确安排状态变化、异步输出或返回结果。
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW))).thenAnswer(invocation -> {
            // 把“已执行到依赖调用”的标记设为真，使下一次数据库权限检查返回已撤权。
            after.set(true);
            // 仍返回有效会话，证明二次权限复核不能被一次成功归属查询替代。
            return Optional.of(SESSION);
        });
        // 验证导购提案签发抛出禁止访问。
        expect(() -> issue(), ErrorCode.ACCESS_DENIED);
        // 确认不会先协调持久化轮次到缓存的状态投影；该分支必须在此副作用前停止。
        verify(projections, never()).reconcile(any(), any());
        // 确认不会签发来源为显式编辑且无需模型版本的待确认提案；该分支必须在此副作用前停止。
        verify(proposals, never()).issueExplicit(anyLong(), any(), any(), any(), any(), any());
    }

    // 模拟导购提案签发期间当前登录账号改变，验证后续复核阻止跨身份继续操作。
    @Test void issueThenIdentityChangeIsDenied() {
        // 准备可在模拟回调中切换的当前账号编号。
        var id = new AtomicLong(7);
        // 在读取当前登录主体，以便复核身份是否改变时执行回调，精确安排状态变化、异步输出或返回结果。
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                id.get(), Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        // 设置重新从数据库检查账号当前是否仍有管理本人助手会话的权限时返回真，表示当前检查通过。
        when(sessions.canManageOwnSession(anyLong())).thenReturn(true);
        // 在按当前所有者锁定仍有效的会话时执行回调，精确安排状态变化、异步输出或返回结果。
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW))).thenAnswer(invocation -> {
            // 在查到会话后把当前账号由 7 改为 8，验证后续身份复核能发现换号。
            id.set(8);
            // 仍返回有效会话，证明二次权限复核不能被一次成功归属查询替代。
            return Optional.of(SESSION);
        });
        // 验证导购提案签发抛出禁止访问。
        expect(() -> issue(), ErrorCode.ACCESS_DENIED);
        // 确认不会先协调持久化轮次到缓存的状态投影；该分支必须在此副作用前停止。
        verify(projections, never()).reconcile(any(), any());
        // 确认不会签发来源为显式编辑且无需模型版本的待确认提案；该分支必须在此副作用前停止。
        verify(proposals, never()).issueExplicit(anyLong(), any(), any(), any(), any(), any());
    }

    // 验证导购提案签发期间即使资源查询无结果，权限已撤销时也优先返回拒绝访问。
    @Test void missingSessionThenRevocationIsDeniedNotNotFound() {
        // 准备模拟行为：按当前所有者锁定仍有效的会话，不访问真实外部服务。
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                // 返回未匹配到会话、身份或版本的空结果，覆盖资源缺失分支。
                .thenReturn(Optional.empty());
        // 设置重新从数据库检查账号当前是否仍有管理本人助手会话的权限时第一次通过、随后拒绝，模拟操作途中撤权。
        when(sessions.canManageOwnSession(7)).thenReturn(true, false);
        // 验证导购提案签发抛出禁止访问。
        expect(() -> issue(), ErrorCode.ACCESS_DENIED);
        // 确认不会先协调持久化轮次到缓存的状态投影；该分支必须在此副作用前停止。
        verify(projections, never()).reconcile(any(), any());
        // 确认不会签发来源为显式编辑且无需模型版本的待确认提案；该分支必须在此副作用前停止。
        verify(proposals, never()).issueExplicit(anyLong(), any(), any(), any(), any(), any());
    }

    // 验证数据库授权始终有效但资源不存在时，导购提案签发返回未找到而非权限错误。
    @Test void stillGrantedMissingSessionIsNotFound() {
        // 准备模拟行为：按当前所有者锁定仍有效的会话，不访问真实外部服务。
        when(sessions.findOwnedActiveSessionForUpdate(eq(SESSION_NO), eq(USER), eq(NOW)))
                // 返回未匹配到会话、身份或版本的空结果，覆盖资源缺失分支。
                .thenReturn(Optional.empty());
        // 验证导购提案签发抛出资源未找到。
        expect(() -> issue(), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认不会先协调持久化轮次到缓存的状态投影；该分支必须在此副作用前停止。
        verify(projections, never()).reconcile(any(), any());
        // 确认不会签发来源为显式编辑且无需模型版本的待确认提案；该分支必须在此副作用前停止。
        verify(proposals, never()).issueExplicit(anyLong(), any(), any(), any(), any(), any());
    }

    // 验证非法编号、内容或边界参数在导购提案签发的业务读写前被拒绝，且不触发后续依赖。
    @Test void invalidSessionIsRejectedBeforeWrite() {
        // 验证保存绑定当前修订号和目录证明的待确认提案抛出参数校验失败。
        expect(() -> service.issue("NOT-AN-ID", USER, REV, MAPPED), ErrorCode.VALIDATION_FAILED);
        // 确认不会重新从数据库检查账号当前是否仍有管理本人助手会话的权限；该分支必须在此副作用前停止。
        verify(sessions, never()).canManageOwnSession(anyLong());
        // 确认不会先协调持久化轮次到缓存的状态投影；该分支必须在此副作用前停止。
        verify(projections, never()).reconcile(any(), any());
        // 确认不会签发来源为显式编辑且无需模型版本的待确认提案；该分支必须在此副作用前停止。
        verify(proposals, never()).issueExplicit(anyLong(), any(), any(), any(), any(), any());
    }

    // 验证实时授权数据库超时转换为依赖不可用，不能继续执行导购提案签发。
    @Test void authorizationDatabaseFailureIsUnavailable() {
        // 使重新从数据库检查账号当前是否仍有管理本人助手会话的权限抛出本场景指定异常，观察错误传播与后续调用边界。
        when(sessions.canManageOwnSession(7)).thenThrow(new QueryTimeoutException("synthetic"));
        // 验证导购提案签发抛出依赖不可用。
        expect(() -> issue(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认不会先协调持久化轮次到缓存的状态投影；该分支必须在此副作用前停止。
        verify(projections, never()).reconcile(any(), any());
        // 确认不会签发来源为显式编辑且无需模型版本的待确认提案；该分支必须在此副作用前停止。
        verify(proposals, never()).issueExplicit(anyLong(), any(), any(), any(), any(), any());
    }

    // 以默认会话、用户 7 和本用例合法参数执行导购提案签发，供失败路径复用。
    void issue() {
        // 保存绑定当前修订号和目录证明的待确认提案。
        service.issue(SESSION_NO, USER, REV, MAPPED);
    }

    // 运行传入 action，并同时校验抛出的类型和业务错误码 code；复用各权限拒绝断言。 参数：action 表示需要触发并校验异常的业务动作；code 表示预期的业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 运行参数传入的业务动作，确认抛出 ApiException，后续断言同时检查精确错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 检查接口业务错误码应等于 code。
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
