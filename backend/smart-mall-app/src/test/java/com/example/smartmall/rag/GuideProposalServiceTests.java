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
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 替换与增量模式下提案预览、所有权复核和令牌签发的测试。
class GuideProposalServiceTests {
    // 模拟槽位全量映射服务，输出待确认的服务端目录条件，隔离外部调用。
    final GuideSlotMappingService mapping=mock(GuideSlotMappingService.class);
    // 模拟增量槽位服务，仅覆盖明确更新并保留已有条件，隔离外部调用。
    final GuideSlotIncrementalMappingService incremental=mock(GuideSlotIncrementalMappingService.class);
    // 模拟提案事务服务，负责签发和确认时的所有者与版本校验，隔离外部调用。
    final GuideProposalTransactionService transactions=mock(GuideProposalTransactionService.class);
    // 创建导购提案预览服务，编排提取、映射和确认令牌签发，注入当前测试的模拟协作者。
    final GuideProposalService service=new GuideProposalService(mapping,incremental,transactions);
    // 准备本次测试会话的归属身份。
    final ConversationOwner owner=new ConversationOwner(7L,null);
    // 验证非法消息或不属于当前所有者的会话在调用槽位提取前即被拒绝。
    @Test void invalidMessageAndOwnerRejectionCannotCallProvider() {
        // 验证生成待确认提案预览并复核会话所有权必须抛出异常，且异常类型为 ApiException.class。
        assertThatThrownBy(()->service.preview("session",owner,null," ")).isInstanceOf(ApiException.class);
        // 使复核当前会话归属、登录权限和提案修订号抛出本场景指定异常，观察错误传播与后续调用边界。
        doThrow(new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"missing")).when(transactions).check("session",owner,null);
        // 验证生成待确认提案预览并复核会话所有权必须抛出异常，且异常类型为 ApiException.class。 确认槽位全量映射服务未发生额外交互，证明此路径没有继续下游处理。
        assertThatThrownBy(()->service.preview("session",owner,null,"耳机")).isInstanceOf(ApiException.class);verifyNoInteractions(mapping);
    }
    // 验证模型调用前检查归属，签发时再次检查，并仅保存服务端映射后的槽位。
    @Test void checksOwnerBeforeAndAfterModelAndIssuesOnlyServerMappedSlots() {
        // 准备经服务端目录映射后仍待显式确认的槽位结果。
        var mapped=new GuideSlotMappingService.Result("REVIEW_REQUIRED",null,GuideSlots.empty(),true,8L,1);
        // 设置从用户表达产生待确认偏好或明确回退结果时返回 mapped。
        when(mapping.propose("耳机")).thenReturn(mapped);
        // 准备绑定修订号、令牌和目录指纹的待确认提案。
        var proposal=new GuideProposal("00000000-0000-0000-0000-000000000002","00000000-0000-0000-0000-000000000001",GuideSlots.empty(),"a".repeat(64),8,1,null);
        // 设置保存绑定当前修订号和目录证明的待确认提案时返回 显式构造的 Issued 业务基准。
        when(transactions.issue("session",owner,null,mapped)).thenReturn(new GuideProposalStore.Issued(proposal,1000));
        // 准备待用户确认的提案预览与令牌信息。 检查签发给用户确认的提案令牌应等于 proposal.token()。 检查待确认提案的剩余有效毫秒数应等于 1000。
        var preview=service.preview("session",owner,null,"耳机");assertThat(preview.proposalToken()).isEqualTo(proposal.token());assertThat(preview.expiresInMillis()).isEqualTo(1000);
        // 准备跨依赖调用顺序校验器，用于证明检查先于模型或限流扣减。 核对确实复核当前会话归属、登录权限和提案修订号，使用断言中给定的所有者、状态和业务参数。 核对确实从用户表达产生待确认偏好或明确回退结果，使用断言中给定的所有者、状态和业务参数。 核对确实保存绑定当前修订号和目录证明的待确认提案，使用断言中给定的所有者、状态和业务参数。
        var order=inOrder(transactions,mapping);order.verify(transactions).check("session",owner,null);order.verify(mapping).propose("耳机");order.verify(transactions).issue("session",owner,null,mapped);
    }
    // 验证增量模式先读取归属受控的基准状态，并按该修订号签发合并提案。
    @Test void mergeReadsOwnerBoundBaseBeforeModelAndStillUsesCurrentRevisionForIssue() {
        // 准备当前导购状态或用于观察消息转换的共享状态。
        var state=new GuideStateSnapshot("00000000-0000-0000-0000-000000000001",2,GuideSlots.empty(),true);
        // 准备经服务端目录映射后仍待显式确认的槽位结果。
        var mapped=new GuideSlotMappingService.Result("REVIEW_REQUIRED",null,GuideSlots.empty(),true,8L,1);
        // 设置校验所有者和修订号后读取提案合并基准时返回 state。 设置从用户表达产生待确认偏好或明确回退结果时返回 mapped。
        when(transactions.snapshot("session",owner,state.revision())).thenReturn(state);when(incremental.propose("场景通勤",state.guideSlots())).thenReturn(mapped);
        // 准备绑定修订号、令牌和目录指纹的待确认提案。
        var proposal=new GuideProposal("00000000-0000-0000-0000-000000000002",state.revision(),GuideSlots.empty(),"a".repeat(64),8,1,null);
        // 设置保存绑定当前修订号和目录证明的待确认提案时返回 显式构造的 Issued 业务基准。
        when(transactions.issue("session",owner,state.revision(),mapped)).thenReturn(new GuideProposalStore.Issued(proposal,1000));
        // 准备待用户确认的提案预览与令牌信息。 检查替换或增量更新模式应等于 "MERGE"。
        var preview=service.preview("session",owner,state.revision(),"场景通勤","MERGE");assertThat(preview.updateMode()).isEqualTo("MERGE");
        // 准备跨依赖调用顺序校验器，用于证明检查先于模型或限流扣减。 核对确实校验所有者和修订号后读取提案合并基准，使用断言中给定的所有者、状态和业务参数。 核对确实从用户表达产生待确认偏好或明确回退结果，使用断言中给定的所有者、状态和业务参数。 核对确实保存绑定当前修订号和目录证明的待确认提案，使用断言中给定的所有者、状态和业务参数。 确认槽位全量映射服务未发生额外交互，证明此路径没有继续下游处理。
        var order=inOrder(transactions,incremental);order.verify(transactions).snapshot("session",owner,state.revision());order.verify(incremental).propose("场景通勤",state.guideSlots());order.verify(transactions).issue("session",owner,state.revision(),mapped);verifyNoInteractions(mapping);
    }
    // 验证非法更新模式或过期基准修订号在槽位提取前被拒绝。
    @Test void invalidModeAndStaleMergeSnapshotCannotCallExtraction() {
        // 验证生成待确认提案预览并复核会话所有权必须抛出异常，且异常类型为 ApiException.class。
        assertThatThrownBy(()->service.preview("session",owner,null,"耳机","merge")).isInstanceOf(ApiException.class);
        // 使校验所有者和修订号后读取提案合并基准抛出本场景指定异常，观察错误传播与后续调用边界。
        when(transactions.snapshot("session",owner,null)).thenThrow(new ApiException(ErrorCode.STATE_CONFLICT,"stale"));
        // 验证生成待确认提案预览并复核会话所有权必须抛出异常，且异常类型为 ApiException.class。 确认槽位全量映射服务、增量槽位服务未发生额外交互，证明此路径没有继续下游处理。
        assertThatThrownBy(()->service.preview("session",owner,null,"耳机","MERGE")).isInstanceOf(ApiException.class);verifyNoInteractions(mapping,incremental);
    }
    // 验证合并后无变化时仍复核归属，但不签发确认令牌。
    @Test void mergeNoChangeRechecksOwnershipAndNeverIssuesAToken() {
        // 准备当前导购状态或用于观察消息转换的共享状态。 设置校验所有者和修订号后读取提案合并基准时返回 state。
        var state=GuideStateSnapshot.missing();when(transactions.snapshot("session",owner,null)).thenReturn(state);
        // 设置从用户表达产生待确认偏好或明确回退结果时返回 显式构造的 Result 业务基准。
        when(incremental.propose("耳机",state.guideSlots())).thenReturn(new GuideSlotMappingService.Result("SEARCH_FALLBACK","NO_SLOT_CHANGES",null,false,8L,1));
        // 准备待用户确认的提案预览与令牌信息。 检查签发给用户确认的提案令牌应为空。 核对确实复核当前会话归属、登录权限和提案修订号，使用断言中给定的所有者、状态和业务参数。 确认不会保存绑定当前修订号和目录证明的待确认提案；该分支必须在此副作用前停止。
        var preview=service.preview("session",owner,null,"耳机","MERGE");assertThat(preview.proposalToken()).isNull();verify(transactions).check("session",owner,null);verify(transactions,never()).issue(any(),any(),any(),any());
    }
    // 验证模型回退不产生提案，同时在返回前重新确认会话归属。
    @Test void fallbackDoesNotIssueProposalButStillRechecksOwner() {
        // 设置从用户表达产生待确认偏好或明确回退结果时返回 显式构造的 Result 业务基准。
        when(mapping.propose("耳机")).thenReturn(new GuideSlotMappingService.Result("SEARCH_FALLBACK","MODEL_UNAVAILABLE",null,false,null,null));
        // 保存 result：生成待确认提案预览并复核会话所有权，供后续比较真实结果。 检查签发给用户确认的提案令牌应为空。 检查固定的业务原因码应等于 "MODEL_UNAVAILABLE"。
        var result=service.preview("session",owner,null,"耳机");assertThat(result.proposalToken()).isNull();assertThat(result.reason()).isEqualTo("MODEL_UNAVAILABLE");
        // 核对确实复核当前会话归属、登录权限和提案修订号，且恰好调用 2 次。 确认不会保存绑定当前修订号和目录证明的待确认提案；该分支必须在此副作用前停止。
        verify(transactions,times(2)).check("session",owner,null);verify(transactions,never()).issue(any(),any(),any(),any());
    }
}
