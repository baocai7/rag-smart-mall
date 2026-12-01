// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 的 *，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.*;
// 引入目录领域类型 GuideCatalogConfirmationService，构造商品约束或模拟目录验证。
import com.example.smartmall.catalog.application.GuideCatalogConfirmationService;
// 引入被测 RAG 协作者或数据模型 *。
import com.example.smartmall.rag.application.*;
// 引入本测试使用的 RAG 领域快照、证据和导购数据结构。
import com.example.smartmall.rag.domain.*;
// 引入共享类型 *，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.*;
// 引入共享类型 CurrentPrincipal，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入共享类型 CurrentPrincipalProvider，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入时间类型 *，固定测试时钟或计算超时边界。
import java.time.*;
// 引入集合、UUID 与可选值工具，构造测试数据和缺失状态。
import java.util.*;
// 引入 JUnit 的 BeforeEach，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.BeforeEach;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 提案确认事务的修订号、目录指纹和状态投影屏障测试。
class GuideProposalTransactionServiceTests {
    // 固定合法会话 ULID，用于状态与提案测试。
    static final String NO="01M5N000000000000000000000",REV="00000000-0000-0000-0000-000000000001",TOKEN="00000000-0000-0000-0000-000000000002",NEXT="00000000-0000-0000-0000-000000000003",STAMP="a".repeat(64);
    // 模拟会话与消息仓储，可模拟归属查询、实时授权和状态转换，隔离外部调用。
    final RagConversationRepository sessions=mock(RagConversationRepository.class);
    // 模拟所有者隔离的导购状态缓存，支持修订号 CAS，隔离外部调用。
    final GuideStateStore states=mock(GuideStateStore.class);
    // 模拟待确认导购提案存储，保存令牌、目录指纹及应用结果，隔离外部调用。
    final GuideProposalStore proposals=mock(GuideProposalStore.class);
    // 模拟目录证明服务，检查分类、规格与品牌仍与当前目录一致，隔离外部调用。
    final GuideCatalogConfirmationService catalog=mock(GuideCatalogConfirmationService.class);
    // 准备本次测试会话的归属身份。
    final ConversationOwner owner=new ConversationOwner(7L,null);
    // 固定测试时钟，让到期时间和授权比较边界可重复。
    final Clock clock=Clock.fixed(Instant.parse("2026-10-24T00:00:00Z"),ZoneOffset.UTC);
    // 模拟持久化轮次到导购状态的投影协调器，隔离外部调用。
    final GuideTurnProjectionService projections=mock(GuideTurnProjectionService.class);
    // 模拟当前登录主体提供器，用于模拟缺失身份或执行中换号，隔离外部调用。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 创建提案事务服务，负责签发和确认时的所有者与版本校验，注入当前测试的模拟协作者。
    final GuideProposalTransactionService service=new GuideProposalTransactionService(sessions,states,proposals,catalog,new GuideStateProperties(null,null),clock,projections,principals);
    // 每个用例先准备用户 7 的登录主体与数据库当前授权，单个测试再覆盖要拒绝的环节。
    @BeforeEach void actor() {
        // 设置读取当前登录主体，以便复核身份是否改变时返回指定登录账号、角色与权限声明。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        // 设置重新从数据库检查账号当前是否仍有管理本人助手会话的权限时返回真，表示当前检查通过。
        when(sessions.canManageOwnSession(7)).thenReturn(true);
    }
    // 准备目录已经确认的分类、预算、规格和库存条件。
    final GuideSlots slots=new GuideSlots("7",null,null,null,Map.of(),List.of(),false);
    // 准备当前已确认状态，用于与下一版本比较。
    final GuideStateSnapshot current=new GuideStateSnapshot(REV,3,GuideSlots.empty(),true);
    // 构造绑定令牌、修订号、目录指纹及可选 applied 状态的确认提案。 参数：applied 表示提案已经应用的状态快照，首次确认时为空。
    GuideProposal proposal(GuideStateSnapshot applied) { return new GuideProposal(TOKEN,REV,slots,STAMP,8,1,applied); }
    // 准备当前账号拥有且有效的会话、状态及目录证明；参数控制会话剩余寿命。
    void owned() {
        // 设置按当前所有者锁定仍有效的会话时返回 代码中逐项列出的完整预期值。
        when(sessions.findOwnedActiveSessionForUpdate(eq(NO),eq(owner),any())).thenReturn(Optional.of(new ChatSession(1,NO,7L,null,"synthetic","ACTIVE",null,LocalDateTime.ofInstant(clock.instant().plusSeconds(5),ZoneOffset.UTC),0,null,null)));
        // 设置按会话及所有者读取导购偏好快照时返回 current。 设置按会话、所有者及令牌读取待确认提案时返回 proposal(null)。
        when(states.read(1,owner)).thenReturn(current);when(proposals.read(1,owner,TOKEN)).thenReturn(proposal(null));
        // 设置验证当前分类、规格与品牌并生成目录一致性指纹时返回 Optional.of(STAMP)。
        when(catalog.fingerprint("7",Map.of(),List.of())).thenReturn(Optional.of(STAMP));
    }
    // 运行参数传入的业务动作，确认抛出 ApiException，后续断言同时检查精确错误码。
    void code(Runnable work,ErrorCode code) { assertThatThrownBy(work::run).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(code)); }
    // 验证缺少所有者、编号非法或会话不可见时不会读取提案、状态或目录。
    @Test void foreignOrInvalidSessionCannotReadProposalsOrState() {
        // 验证复核当前会话归属、登录权限和提案修订号抛出未认证。 验证复核当前会话归属、登录权限和提案修订号抛出参数校验失败。
        code(()->service.check(NO,null,null),ErrorCode.UNAUTHORIZED);code(()->service.check("bad",owner,null),ErrorCode.VALIDATION_FAILED);
        // 验证复核当前会话归属、登录权限和提案修订号抛出资源未找到。 确认所有者隔离的导购状态缓存、待确认导购提案存储、目录证明服务未发生额外交互，证明此路径没有继续下游处理。
        code(()->service.check(NO,owner,null),ErrorCode.RESOURCE_NOT_FOUND);verifyNoInteractions(states,proposals,catalog);
    }
    // 验证用户必须显式同意，并且确认请求修订号与提案绑定版本完全一致。
    @Test void confirmationMustBeExplicitAndBoundToExactRevision() {
        // 验证在显式同意及版本一致后确认服务端提案抛出参数校验失败。 确认会话与消息仓储未发生额外交互，证明此路径没有继续下游处理。
        code(()->service.confirm(NO,owner,TOKEN,REV,false),ErrorCode.VALIDATION_FAILED);verifyNoInteractions(sessions);
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 验证在显式同意及版本一致后确认服务端提案抛出状态冲突。
        owned();code(()->service.confirm(NO,owner,TOKEN,NEXT,true),ErrorCode.STATE_CONFLICT);
        // 确认不会按提案与当前修订号原子确认槽位并保存重试结果；该分支必须在此副作用前停止。
        verify(proposals,never()).apply(anyLong(),any(),any(),any(),any());
    }
    // 验证确认采用服务端槽位、缓存寿命不超过会话剩余寿命，且不会额外推进轮次。
    @Test void validConfirmationUsesServerSlotsAndSessionCappedTtlWithoutAdvancingRound() {
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 在显式同意及版本一致后确认服务端提案。
        owned();service.confirm(NO,owner,TOKEN,REV,true);
        // 核对确实按提案与当前修订号原子确认槽位并保存重试结果，使用断言中给定的所有者、状态和业务参数。 检查服务端导购轮次应等于 3。
        verify(proposals).apply(1,owner,proposal(null),current,Duration.ofSeconds(5));assertThat(current.guideRound()).isEqualTo(3);
    }
    // 验证目录指纹改变或基准状态失效时在 Redis 写入前返回状态冲突。
    @Test void directoryChangeOrStaleStateRejectsBeforeRedisMutation() {
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 设置验证当前分类、规格与品牌并生成目录一致性指纹时返回 Optional.of("b".repeat(64))。
        owned();when(catalog.fingerprint("7",Map.of(),List.of())).thenReturn(Optional.of("b".repeat(64)));
        // 验证在显式同意及版本一致后确认服务端提案抛出状态冲突。
        code(()->service.confirm(NO,owner,TOKEN,REV,true),ErrorCode.STATE_CONFLICT);
        // 设置按会话及所有者读取导购偏好快照时返回 GuideStateSnapshot.missing()。
        when(states.read(1,owner)).thenReturn(GuideStateSnapshot.missing());
        // 验证在显式同意及版本一致后确认服务端提案抛出状态冲突。 确认不会按提案与当前修订号原子确认槽位并保存重试结果；该分支必须在此副作用前停止。
        code(()->service.confirm(NO,owner,TOKEN,REV,true),ErrorCode.STATE_CONFLICT);verify(proposals,never()).apply(anyLong(),any(),any(),any(),any());
    }
    // 验证确认响应丢失后重试可返回相同结果，但不能恢复被重置的旧状态。
    @Test void lostResponseRetryReturnsSameStateButNeverRestoresAfterReset() {
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 准备确认成功后或用于制造冲突的下一状态快照。 设置按会话、所有者及令牌读取待确认提案时返回 proposal(next)。 设置按会话及所有者读取导购偏好快照时返回 next。
        owned();var next=new GuideStateSnapshot(NEXT,3,slots,true);when(proposals.read(1,owner,TOKEN)).thenReturn(proposal(next));when(states.read(1,owner)).thenReturn(next);
        // 检查在显式同意及版本一致后确认服务端提案后的结果应等于 next。 确认目录证明服务未发生额外交互，证明此路径没有继续下游处理。
        assertThat(service.confirm(NO,owner,TOKEN,REV,true)).isEqualTo(next);verifyNoInteractions(catalog);
        // 设置按会话及所有者读取导购偏好快照时返回 current。 验证在显式同意及版本一致后确认服务端提案抛出状态冲突。
        when(states.read(1,owner)).thenReturn(current);code(()->service.confirm(NO,owner,TOKEN,REV,true),ErrorCode.STATE_CONFLICT);
        // 确认不会按提案与当前修订号原子确认槽位并保存重试结果；该分支必须在此副作用前停止。
        verify(proposals,never()).apply(anyLong(),any(),any(),any(),any());
    }
    // 验证提案领域模型拒绝非法令牌及不一致的已应用状态。
    @Test void proposalAndSnapshotDomainRejectMalformedConfirmationData() {
        // 验证非法参数不能构造绑定确认令牌、修订号、目录指纹与已应用状态的提案，且异常类型为 IllegalArgumentException.class。
        assertThatThrownBy(()->new GuideProposal("bad",REV,slots,STAMP,8,1,null)).isInstanceOf(IllegalArgumentException.class);
        // 验证非法参数不能构造绑定确认令牌、修订号、目录指纹与已应用状态的提案，且异常类型为 IllegalArgumentException.class。
        assertThatThrownBy(()->new GuideProposal(TOKEN,REV,slots,STAMP,8,1,current)).isInstanceOf(IllegalArgumentException.class);
    }
    // 验证持久化轮次投影尚未完成时不能继续读取缓存并确认提案。
    @Test void confirmationCannotBypassAnUnreconciledDurableTurn() {
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 使先协调持久化轮次到缓存的状态投影抛出本场景指定异常，观察错误传播与后续调用边界。
        owned();doThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Synthetic projection failure")).when(projections).reconcile(any(),eq(owner));
        // 验证在显式同意及版本一致后确认服务端提案抛出依赖不可用。
        code(()->service.confirm(NO,owner,TOKEN,REV,true),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认待确认导购提案存储、目录证明服务未发生额外交互，证明此路径没有继续下游处理。 确认不会按会话及所有者读取导购偏好快照；该分支必须在此副作用前停止。
        verifyNoInteractions(proposals,catalog);verify(states,never()).read(anyLong(),any());
    }
    // 验证显式偏好编辑走独立存储入口，无需伪造模型提示词版本。
    @Test void explicitEditsUseTheDistinctStorePathWithoutFabricatingPromptMetadata(){
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 准备经服务端目录映射后仍待显式确认的槽位结果。
        owned();var mapped=new GuideSlotMappingService.Result("REVIEW_REQUIRED",null,slots,true,null,null,"EXPLICIT_SLOT_EDIT");
        // 保存绑定当前修订号和目录证明的待确认提案。 核对确实签发来源为显式编辑且无需模型版本的待确认提案，使用断言中给定的所有者、状态和业务参数。
        service.issue(NO,owner,REV,mapped);verify(proposals).issueExplicit(1,owner,current,slots,STAMP,Duration.ofSeconds(5));
        // 确认不会保存绑定当前修订号和目录证明的待确认提案；该分支必须在此副作用前停止。
        verify(proposals,never()).issue(anyLong(),any(),any(),any(),any(),anyLong(),anyInt(),any());
    }
}
