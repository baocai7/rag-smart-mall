// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import com.example.smartmall.rag.api.ChatStreamRequest;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.*;
// 引入商品候选或普通搜索能力，复核已确认偏好对应的结果。
import com.example.smartmall.search.application.*;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.*;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.*;
// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.CancellationException;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Propagation;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Transactional;

/** Converts ordinary search facts into a bounded public/historical fallback; failure is never an empty success. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 将已确认偏好交给普通搜索，明确区分未执行、依赖不可用与搜索成功。
public class GuideSearchFallbackService {
    // 保存普通商品搜索服务。
    private final GuideOrdinarySearchService search;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideSearchFallbackService(GuideOrdinarySearchService search){this.search=search;}
    // 禁止在已有数据库事务中执行本方法，避免模型或搜索调用占用事务锁。
    @Transactional(propagation=Propagation.NEVER)
    // 用已确认槽位执行普通搜索，并返回带执行状态与窗口口径的历史快照。
    public GuidePlanSnapshot.OrdinarySearch execute(ChatStreamRequest request,GuideStateSnapshot state,Runnable checkCurrent){
        // 重新检查本轮仍具有当前状态与归属，防止返回过时结果。
        checkCurrent.run();
        // 导购普通搜索不接受显式商品范围或额外自由约束，返回未执行状态。
        if(request.productId()!=null || request.constraints()!=null)return result("NOT_EXECUTED","UNSUPPORTED_REQUEST_SCOPE");
        // 普通搜索只接受去空白后一至二百字符的当前查询。
        if(request.message()==null || request.message().isBlank() || request.message().strip().length()>200)
            // 无效查询明确标记未执行，不将其当作成功搜索零结果。
            return result("NOT_EXECUTED","UNSUPPORTED_QUERY_LENGTH");
        try{
            // 读取本轮已确认或待复核的购物偏好，作为本轮后续校验和返回的依据。
            var slots=state.guideSlots();
            // 使用当前已确认偏好执行普通商品搜索，返回复验后的 BM25 窗口结果，不是会话仓储查询。
            var found=search.search(new GuideCandidateRequest(request.message().strip(),slots.categoryId(),slots.budgetMin(),slots.budgetMax(),slots.scenario(),
                    slots.specs(),slots.excludeBrands(),slots.onlyInStock()));
            // 重新检查本轮仍具有当前状态与归属，防止返回过时结果。
            checkCurrent.run();
            // 按既有顺序转换本轮展示的商品卡快照，保留本轮输入中已校验的事实。
            var products=found.products().stream().map(c->{var p=c.product();return new GuidePlanSnapshot.Product(new GuidePlanSnapshot.Card(p.id(),p.title(),p.brand(),p.cover(),p.categoryId(),p.categoryName(),p.subtitle(),p.defaultSkuId()),c.matchingPrice());}).toList();
            // 保存真实搜索状态、窗口候选数、过滤和满载事实及展示商品。
            return new GuidePlanSnapshot.OrdinarySearch("EXECUTED",found.candidateCount()==0?"NO_CANDIDATES_IN_WINDOW":"RESULTS",found.candidateCount(),
                    "REVALIDATED_BM25_TOP_100_WINDOW",found.filtered(),found.windowFull(),products,found.durationMs());
        // 保留取消语义向上传播，让调用方执行统一清理。
        }catch(CancellationException ex){throw ex;}
        // 将当前版本或生成权已变化的情况作为状态冲突处理。
        catch(ApiException ex){if(ex.errorCode()==ErrorCode.STATE_CONFLICT)throw ex;return result("UNAVAILABLE","DEPENDENCY_UNAVAILABLE");}
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        catch(RuntimeException ex){return result("UNAVAILABLE","DEPENDENCY_UNAVAILABLE");}
    }
    // 构建未执行或不可用的普通搜索结果，避免把失败解释成零候选成功。
    private static GuidePlanSnapshot.OrdinarySearch result(String state,String reason){return new GuidePlanSnapshot.OrdinarySearch(state,reason,0,"REVALIDATED_BM25_TOP_100_WINDOW",false,false,List.of(),0);}
}
