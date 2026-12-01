// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 的 *，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.*;
// 引入目录领域类型 *，构造商品约束或模拟目录验证。
import com.example.smartmall.catalog.application.*;
// 引入被测 RAG 协作者或数据模型 *。
import com.example.smartmall.rag.application.*;
// 引入被测 RAG 协作者或数据模型 ChatStreamRequest。
import com.example.smartmall.rag.api.ChatStreamRequest;
// 引入本测试使用的 RAG 领域快照、证据和导购数据结构。
import com.example.smartmall.rag.domain.*;
// 引入 *，供当前测试构造依赖、输入或读取结果。
import com.example.smartmall.search.application.*;
// 引入共享类型 *，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.*;
// 引入 BigDecimal，供当前测试构造依赖、输入或读取结果。
import java.math.BigDecimal;
// 引入集合、UUID 与可选值工具，构造测试数据和缺失状态。
import java.util.*;
// 引入并发工具 CancellationException，控制异步任务顺序并观察取消结果。
import java.util.concurrent.CancellationException;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 Mockito 的 ArgumentCaptor，用于模拟依赖行为或核对调用边界。
import org.mockito.ArgumentCaptor;

// 携带已确认硬条件执行普通搜索回退的测试。
class GuideSearchFallbackServiceTests {
    // 模拟普通商品搜索入口，返回明确的窗口统计及商品卡片，隔离外部调用。 创建普通搜索回退服务，完整转发已确认硬条件，注入当前测试的模拟协作者。
    final GuideOrdinarySearchService search=mock(GuideOrdinarySearchService.class);final GuideSearchFallbackService service=new GuideSearchFallbackService(search);
    // 准备目录已经确认的分类、预算、规格和库存条件。
    final GuideSlots slots=new GuideSlots("7",BigDecimal.TEN,new BigDecimal("120"),"commute",Map.of("color","black"),List.of("Excluded"),true);
    // 准备当前导购状态或用于观察消息转换的共享状态。
    final GuideStateSnapshot state=new GuideStateSnapshot(UUID.randomUUID().toString(),5,slots,true);
    // 按文本、商品限定与客户端约束构造请求，不替用户补充未确认条件。 参数：text 表示当前查询或用户明确表达的原文；product 表示知识检索必须绑定的商品编号；constraints 表示客户端传入的约束文本，用于验证不支持输入被明确拒绝。
    ChatStreamRequest request(String text,String product,String constraints){return new ChatStreamRequest("synthetic",text,product,constraints,null);}
    // 验证普通搜索完整接收已确认条件与查询原文，返回商品卡片但不虚构推荐理由。
    @Test void allConfirmedConditionsAndExactQueryReachSearchWhileCardsRemainSeparateFromRecommendations(){
        // 准备合成商品卡片，作为搜索或证据解释输入。
        var card=new GuideProductCard(new PublicProductCard("9","Synthetic","Allowed","","7","Category","","91"),new BigDecimal("100"));
        // 设置模拟依赖时返回 显式构造的 Result 业务基准。
        when(search.search(any())).thenReturn(new GuideOrdinarySearchService.Result(List.of(card),1,true,false,4));
        // 保存 result：携带已确认硬条件执行普通搜索回退，供后续比较真实结果。 检查结果可用性状态应等于 "EXECUTED"。 检查固定的业务原因码应等于 "RESULTS"。
        var result=service.execute(request(" headphones ",null,null),state,()->{});assertThat(result.state()).isEqualTo("EXECUTED");assertThat(result.reason()).isEqualTo("RESULTS");
        // 检查保持业务顺序的商品卡片中的可追溯的商品推荐理由应为空。 检查保持业务顺序的商品卡片中的当前匹配 SKU 的精确金额应等于 精确十进制金额 "100.00"。
        assertThat(result.products().getFirst().recommendation()).isNull();assertThat(result.products().getFirst().matchingPrice()).isEqualTo(new BigDecimal("100.00"));
        // 捕获完整目录条件或候选查询请求的参数容器。 核对该协作者收到预期参数，并匹配测试指定的调用次数与参数。
        var input=ArgumentCaptor.forClass(GuideCandidateRequest.class);verify(search).search(input.capture());
        // 检查捕获到的实际业务参数应等于 显式构造的 GuideCandidateRequest 业务基准。
        assertThat(input.getValue()).isEqualTo(new GuideCandidateRequest("headphones","7",BigDecimal.TEN,new BigDecimal("120"),"commute",Map.of("color","black"),List.of("Excluded"),true));
    }
    // 验证搜索成功但无候选与搜索依赖不可用返回不同状态及原因。
    @Test void successfulZeroResultsDifferFromDependencyFailure(){
        // 设置模拟依赖时返回 显式构造的 Result 业务基准。
        when(search.search(any())).thenReturn(new GuideOrdinarySearchService.Result(List.of(),0,false,false,1));
        // 检查固定的业务原因码应等于 "NO_CANDIDATES_IN_WINDOW"。
        assertThat(service.execute(request("headphones",null,null),state,()->{}).reason()).isEqualTo("NO_CANDIDATES_IN_WINDOW");
        // 使模拟依赖抛出本场景指定异常，观察错误传播与后续调用边界。
        when(search.search(any())).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"synthetic private endpoint"));
        // 保存 failed：携带已确认硬条件执行普通搜索回退，供后续比较真实结果。 检查结果可用性状态应等于 "UNAVAILABLE"。 检查固定的业务原因码应等于 "DEPENDENCY_UNAVAILABLE"。
        var failed=service.execute(request("headphones",null,null),state,()->{});assertThat(failed.state()).isEqualTo("UNAVAILABLE");assertThat(failed.reason()).isEqualTo("DEPENDENCY_UNAVAILABLE");
    }
    // 验证普通搜索不支持的商品限定、客户端条件或超长输入直接拒绝执行，不能静默丢弃。
    @Test void unsupportedScopeAndLengthDoNotSilentlyDropOrTruncateInputs(){
        // 对列表中的每个样例重复本用例校验：普通搜索不支持的商品限定、客户端条件或超长输入直接拒绝执行，不能静默丢弃。
        for(var req:List.of(request("headphones","9",null),request("headphones",null,"client unconfirmed constraints"),request("x".repeat(201),null,null))){
            // 检查结果可用性状态应等于 "NOT_EXECUTED"。
            assertThat(service.execute(req,state,()->{}).state()).isEqualTo("NOT_EXECUTED");
        // 确认普通商品搜索入口未发生额外交互，证明此路径没有继续下游处理。
        }verifyNoInteractions(search);
    }
    // 验证当前目录发生变化时保留状态冲突，不能伪装为成功或瞬时依赖失败。
    @Test void currentCatalogConflictIsNotLabeledAsSuccessfulOrTransientSearch(){
        // 使模拟依赖抛出本场景指定异常，观察错误传播与后续调用边界。
        when(search.search(any())).thenThrow(new ApiException(ErrorCode.STATE_CONFLICT,"changed"));
        // 验证携带已确认硬条件执行普通搜索回退必须抛出异常，且等于 ErrorCode.STATE_CONFLICT。
        assertThatThrownBy(()->service.execute(request("headphones",null,null),state,()->{})).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
    }
    // 验证重置或取消信号在搜索前及返回前都能阻止继续使用旧结果。
    @Test void resetOrCancellationStopsBeforeSearchOrBeforeReturningResults(){
        // 验证携带已确认硬条件执行普通搜索回退必须抛出异常，且异常类型为 CancellationException.class。 确认普通商品搜索入口未发生额外交互，证明此路径没有继续下游处理。
        assertThatThrownBy(()->service.execute(request("headphones",null,null),state,()->{throw new CancellationException();})).isInstanceOf(CancellationException.class);verifyNoInteractions(search);
        // 设置模拟依赖时返回 显式构造的 Result 业务基准。 准备记录取消检查次数，在指定检查位置注入取消。
        when(search.search(any())).thenReturn(new GuideOrdinarySearchService.Result(List.of(),0,false,false,1));var checks=new java.util.concurrent.atomic.AtomicInteger();
        // 验证携带已确认硬条件执行普通搜索回退必须抛出异常，且异常类型为 CancellationException.class。
        assertThatThrownBy(()->service.execute(request("headphones",null,null),state,()->{if(checks.incrementAndGet()==2)throw new CancellationException();})).isInstanceOf(CancellationException.class);
    }
}
