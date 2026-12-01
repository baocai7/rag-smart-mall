// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 的 *，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.*;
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
// 引入 BigDecimal，供当前测试构造依赖、输入或读取结果。
import java.math.BigDecimal;
// 引入时间类型 *，固定测试时钟或计算超时边界。
import java.time.*;
// 引入集合、UUID 与可选值工具，构造测试数据和缺失状态。
import java.util.*;
// 引入 JUnit 的 BeforeEach，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.BeforeEach;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 所有者隔离、修订号 CAS、会话 TTL 和导购轮次状态测试。
class GuideStateServiceTests {
    // 固定合法会话 ULID，用于状态与提案测试。
    static final String NO="01M5N000000000000000000000",REV="00000000-0000-0000-0000-000000000001";
    // 模拟会话与消息仓储，可模拟归属查询、实时授权和状态转换，隔离外部调用。
    final RagConversationRepository sessions=mock(RagConversationRepository.class);
    // 模拟所有者隔离的导购状态缓存，支持修订号 CAS，隔离外部调用。
    final GuideStateStore store=mock(GuideStateStore.class);
    // 准备本次测试会话的归属身份。
    final ConversationOwner owner=new ConversationOwner(7L,null);
    // 固定测试时钟，让到期时间和授权比较边界可重复。
    final Clock clock=Clock.fixed(Instant.parse("2026-10-24T00:00:00Z"),ZoneOffset.UTC);
    // 模拟持久化轮次到导购状态的投影协调器，隔离外部调用。
    final GuideTurnProjectionService projections=mock(GuideTurnProjectionService.class);
    // 模拟当前登录主体提供器，用于模拟缺失身份或执行中换号，隔离外部调用。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 创建导购状态服务，协调归属、修订号、轮次和 TTL，注入当前测试的模拟协作者。
    final GuideStateService service=new GuideStateService(sessions,store,new GuideStateProperties(null,null),clock,projections,principals);
    // 每个用例先准备用户 7 的登录主体与数据库当前授权，单个测试再覆盖要拒绝的环节。
    @BeforeEach void actor(){
        // 设置读取当前登录主体，以便复核身份是否改变时返回指定登录账号、角色与权限声明。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                7, Set.of("CUSTOMER"), Set.of("ai-session:manage-own"))));
        // 设置重新从数据库检查账号当前是否仍有管理本人助手会话的权限时返回真，表示当前检查通过。
        when(sessions.canManageOwnSession(7)).thenReturn(true);
    }
    // 构造已确认的分类、预算、场景、规格与库存条件，供当前测试进行局部变更比较。
    GuideSlots slots(){return new GuideSlots("7",BigDecimal.ONE,BigDecimal.TEN,"commute",Map.of("color","black"),List.of("Excluded"),true);}
    // 准备当前账号拥有且有效的会话、状态及目录证明；参数控制会话剩余寿命。 参数：seconds 表示会话距固定时钟的剩余有效秒数。
    void owned(int seconds){when(sessions.findOwnedActiveSessionForUpdate(NO,owner,LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC)))
            // 让前述模拟依赖返回 代码中逐项列出的完整预期值，供被测流程继续检查。
            .thenReturn(Optional.of(new ChatSession(1,NO,7L,null,"synthetic","ACTIVE",null,LocalDateTime.ofInstant(clock.instant().plusSeconds(seconds),ZoneOffset.UTC),0,null,null)));}
    // 运行参数传入的业务动作，确认抛出 ApiException，后续断言同时检查精确错误码。
    void code(Runnable work,ErrorCode code){assertThatThrownBy(work::run).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(code));}

    // 验证偏好结构进行防御性复制、去重与合法性校验，轮次及配置也受边界限制。
    @Test void schemaIsBoundedAndImmutable(){
        // 准备传给槽位构造器的可变规格映射，随后修改以验证防御性复制。
        Map<String,String> mutable=new HashMap<>(Map.of("color","black"));
        // 准备目录已经确认的分类、预算、规格和库存条件。 移除夹具中的指定内容，验证缺字段拒绝或防御性复制，不操作磁盘文件。
        var slots=new GuideSlots(null,null,null,null,mutable,List.of("x","x"),false);mutable.clear();
        // 检查已确认规格约束应包含键值事实 "color","black"。 检查已确认排除品牌应逐项且按顺序等于 "x"。
        assertThat(slots.specs()).containsEntry("color","black");assertThat(slots.excludeBrands()).containsExactly("x");
        // 验证非法参数不能构造领域类型 GuideSlots，且异常类型为 IllegalArgumentException.class。
        assertThatThrownBy(()->new GuideSlots(null,BigDecimal.TEN,BigDecimal.ONE,null,null,null,false)).isInstanceOf(IllegalArgumentException.class);
        // 验证非法参数不能构造领域类型 GuideSlots，且异常类型为 IllegalArgumentException.class。
        assertThatThrownBy(()->new GuideSlots(null,null,null,null,Map.of("a.b","v"),null,false)).isInstanceOf(IllegalArgumentException.class);
        // 验证非法参数不能构造领域类型 GuideSlots，且异常类型为 IllegalArgumentException.class。
        assertThatThrownBy(()->new GuideSlots(null,null,null,"private\ntext",null,null,false)).isInstanceOf(IllegalArgumentException.class);
        // 验证非法参数不能构造领域类型 GuideSlots，且异常类型为 IllegalArgumentException.class。
        assertThatThrownBy(()->new GuideSlots("9999999999999999999",null,null,null,null,null,false)).isInstanceOf(IllegalArgumentException.class);
        // 验证非法参数不能构造领域类型 GuideStateProperties，且异常类型为 IllegalArgumentException.class。
        assertThatThrownBy(()->new GuideStateProperties(Duration.ofSeconds(1),6)).isInstanceOf(IllegalArgumentException.class);
        // 验证非法参数不能构造绑定修订号、轮次、偏好及初始化状态的快照，且异常类型为 IllegalArgumentException.class。
        assertThatThrownBy(()->new GuideStateSnapshot(REV,6,slots,true)).isInstanceOf(IllegalArgumentException.class);
    }
    // 验证没有身份、编号非法或会话不可见时不访问导购 Redis 状态。
    @Test void deniesMissingOwnerOrSessionBeforeTouchingRedis(){
        // 验证校验当前权限与会话归属后读取导购状态抛出未认证。
        code(()->service.read(NO,null),ErrorCode.UNAUTHORIZED);
        // 验证校验当前权限与会话归属后读取导购状态抛出参数校验失败。
        code(()->service.read("invalid",owner),ErrorCode.VALIDATION_FAILED);
        // 验证校验当前权限与会话归属后读取导购状态抛出资源未找到。 确认所有者隔离的导购状态缓存未发生额外交互，证明此路径没有继续下游处理。
        code(()->service.read(NO,owner),ErrorCode.RESOURCE_NOT_FOUND);verifyNoInteractions(store);
    }
    // 验证替换槽位保持服务端轮次，并按会话剩余寿命裁剪 TTL。
    @Test void explicitSlotReplacementPreservesServerRoundAndCapsTtlAtSessionExpiry(){
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 设置按会话及所有者读取导购偏好快照时返回 显式构造的 GuideStateSnapshot 业务基准。
        owned(5);when(store.read(1,owner)).thenReturn(new GuideStateSnapshot(REV,3,GuideSlots.empty(),true));
        // 按版本替换已确认槽位并保留服务端轮次。
        service.replaceSlots(NO,owner,REV,slots());
        // 核对确实按预期修订号原子保存导购槽位、轮次和有效期，使用断言中给定的所有者、状态和业务参数。
        verify(store).compareAndSet(1,owner,REV,slots(),3,Duration.ofSeconds(5));
    }
    // 验证旧修订号或格式非法的修订号不能写入或重置状态。
    @Test void staleOrMalformedRevisionCannotWriteOrReset(){
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 设置按会话及所有者读取导购偏好快照时返回 显式构造的 GuideStateSnapshot 业务基准。
        owned(3600);when(store.read(1,owner)).thenReturn(new GuideStateSnapshot(REV,2,slots(),true));
        // 验证按版本替换已确认槽位并保留服务端轮次抛出状态冲突。
        code(()->service.replaceSlots(NO,owner,null,slots()),ErrorCode.STATE_CONFLICT);
        // 验证按版本写入空偏好与重置轮次的屏障状态抛出参数校验失败。
        code(()->service.reset(NO,owner,"not-a-revision"),ErrorCode.VALIDATION_FAILED);
        // 确认不会按预期修订号原子保存导购槽位、轮次和有效期；该分支必须在此副作用前停止。
        verify(store,never()).compareAndSet(anyLong(),any(),any(),any(),anyInt(),any());
    }
    // 验证重置写入空偏好和新版本屏障，缓存缺失时不会根据聊天历史恢复旧偏好。
    @Test void resetWritesAnEmptyRevisionFenceAndMissingReadNeverRestoresHistory(){
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 设置按会话及所有者读取导购偏好快照时返回 显式构造的 GuideStateSnapshot 业务基准。
        owned(3600);when(store.read(1,owner)).thenReturn(new GuideStateSnapshot(REV,5,slots(),true));
        // 按版本写入空偏好与重置轮次的屏障状态。 核对确实按预期修订号原子保存导购槽位、轮次和有效期，使用断言中给定的所有者、状态和业务参数。
        service.reset(NO,owner,REV);verify(store).compareAndSet(1,owner,REV,GuideSlots.empty(),0,Duration.ofMinutes(30));
        // 设置按会话及所有者读取导购偏好快照时返回 GuideStateSnapshot.missing()。 检查校验当前权限与会话归属后读取导购状态后的结果应等于 GuideStateSnapshot.missing()。
        when(store.read(1,owner)).thenReturn(GuideStateSnapshot.missing());assertThat(service.read(NO,owner)).isEqualTo(GuideStateSnapshot.missing());
        // 确认不会按所有者读取会话消息与翻页预取记录；该分支必须在此副作用前停止。
        verify(sessions,never()).findOwnedMessages(any(),any(),anyInt(),any());
    }
    // 验证只有服务端能推进轮次，达到上限后拒绝再次修改状态。
    @Test void serverAdvanceIsBoundedAndDoesNotModifyStateAfterTheLimit(){
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 设置按会话及所有者读取导购偏好快照时返回 显式构造的 GuideStateSnapshot 业务基准。
        owned(3600);when(store.read(1,owner)).thenReturn(new GuideStateSnapshot(REV,4,slots(),true));
        // 校验轮次上限后推进服务端导购状态。 核对确实按预期修订号原子保存导购槽位、轮次和有效期，使用断言中给定的所有者、状态和业务参数。
        service.advance(NO,owner,REV,slots());verify(store).compareAndSet(1,owner,REV,slots(),5,Duration.ofMinutes(30));
        // 设置按会话及所有者读取导购偏好快照时返回 显式构造的 GuideStateSnapshot 业务基准。
        when(store.read(1,owner)).thenReturn(new GuideStateSnapshot(REV,5,slots(),true));
        // 验证校验轮次上限后推进服务端导购状态抛出状态冲突。
        code(()->service.advance(NO,owner,REV,slots()),ErrorCode.STATE_CONFLICT);
        // 核对确实按预期修订号原子保存导购槽位、轮次和有效期，且恰好调用 1 次。
        verify(store,times(1)).compareAndSet(anyLong(),any(),any(),any(),anyInt(),any());
    }
    // 验证持久化提交投影失败时读取、替换、重置和推进均在接触状态缓存前停止。
    @Test void pendingProjectionFailureBlocksReadsAndMutationsBeforeStateAccess(){
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。
        owned(3600);
        // 使先协调持久化轮次到缓存的状态投影抛出本场景指定异常，观察错误传播与后续调用边界。
        doThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Synthetic projection failure")).when(projections).reconcile(any(),eq(owner));
        // 验证校验当前权限与会话归属后读取导购状态抛出依赖不可用。
        code(()->service.read(NO,owner),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证按版本替换已确认槽位并保留服务端轮次抛出依赖不可用。
        code(()->service.replaceSlots(NO,owner,REV,slots()),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证按版本写入空偏好与重置轮次的屏障状态抛出依赖不可用。
        code(()->service.reset(NO,owner,REV),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 验证校验轮次上限后推进服务端导购状态抛出依赖不可用。
        code(()->service.advance(NO,owner,REV,slots()),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认所有者隔离的导购状态缓存未发生额外交互，证明此路径没有继续下游处理。
        verifyNoInteractions(store);
    }
}
