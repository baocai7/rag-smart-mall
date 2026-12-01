// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入商品目录能力，映射用户标签并复核当前商品事实。
import com.example.smartmall.catalog.application.GuideCatalogConfirmationService;
// 引入商品目录能力，映射用户标签并复核当前商品事实。
import com.example.smartmall.catalog.application.GuideProductCard;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.*;
// 引入商品候选或普通搜索能力，复核已确认偏好对应的结果。
import com.example.smartmall.search.application.GuideCandidateRequest;
// 引入商品候选或普通搜索能力，复核已确认偏好对应的结果。
import com.example.smartmall.search.application.GuideCandidateService;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.*;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.*;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Propagation;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Transactional;

/** Confirmed slots and the revalidated candidate window determine the next bounded action. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 根据已确认偏好、目录复核结果和候选窗口规模决定追问、展示或普通搜索。
public class GuideTurnPlanningService {
    // 保存返回已复核当前目录与匹配 SKU 的候选搜索服务。
    private final GuideCandidateService candidates;
    // 保存当前商品目录映射与复核服务。
    private final GuideCatalogConfirmationService catalog;
    // 保存本服务的受限运行配置。
    private final GuideStateProperties properties;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideTurnPlanningService(GuideCandidateService candidates,GuideCatalogConfirmationService catalog,GuideStateProperties properties) {
        // 装配返回已复核当前目录与匹配 SKU 的候选搜索服务、当前商品目录映射与复核服务、本服务的受限运行配置。
        this.candidates=candidates;this.catalog=catalog;this.properties=properties;
    }
    // 禁止在已有数据库事务中执行本方法，避免模型或搜索调用占用事务锁。
    @Transactional(propagation=Propagation.NEVER)
    // 复核当前导购状态与目录，再根据候选窗口和缺失偏好选择下一步。
    public Plan plan(String message,GuideStateSnapshot state) {
        // 规划只接受已初始化且已接纳至少一轮的导购状态，避免对未准入请求执行查询。
        if (state==null || !state.initialized() || state.guideRound()<1) throw new IllegalArgumentException("An admitted guide state is required.");
        // 读取已确认偏好，并建立尚缺分类、预算或场景的追问主题列表。
        var slots=state.guideSlots();var missing=new ArrayList<GuideQuestionTopic>();
        // 缺少分类时将分类列为许可追问主题。
        if(slots.categoryId()==null) missing.add(GuideQuestionTopic.CATEGORY);
        // 预算上下界都未确认时允许追问预算。
        if(slots.budgetMin()==null && slots.budgetMax()==null) missing.add(GuideQuestionTopic.BUDGET);
        // 缺少使用场景时允许追问场景。
        if(slots.scenario()==null) missing.add(GuideQuestionTopic.SCENARIO);
        // 没有分类时不执行候选检索，直接追问或按轮次上限降级。
        if(slots.categoryId()==null) return askOrStop(state,missing,0,false,false,false,"MISSING_CATEGORY");
        try {
            // 复核分类、规格和排除品牌在当前目录中仍然有效。
            if(catalog.fingerprint(slots.categoryId(),slots.specs(),slots.excludeBrands()).isEmpty())
                // 将当前校验、权限或依赖失败转换为统一接口错误；将当前版本或生成权已变化的情况作为状态冲突处理。
                throw new ApiException(ErrorCode.STATE_CONFLICT,"Guide catalog changed; review the current preferences.");
        // 将当前校验、权限或依赖失败转换为统一接口错误；把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        } catch(ApiException ex){throw ex;} catch(RuntimeException ex){throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Guide catalog is temporarily unavailable.");}
        // 普通商品检索查询限制为一至二百字符。
        if(message==null || message.isBlank() || message.strip().length()>200)
            // 过长或空查询不访问搜索依赖，明确返回搜索降级原因。
            return stop(0,false,false,false,"UNSUPPORTED_QUERY_LENGTH");
        // 把已确认分类、预算、场景、规格、品牌与库存条件交给候选服务。
        var result=candidates.find(new GuideCandidateRequest(message.strip(),slots.categoryId(),slots.budgetMin(),slots.budgetMax(),
                slots.scenario(),slots.specs(),slots.excludeBrands(),slots.onlyInStock()));
        // 当前复核窗口无候选时允许询问约束，保留索引与窗口事实。
        if(result.candidateCount()==0) return askOrStop(state,List.of(GuideQuestionTopic.CONSTRAINTS),0,true,result.indexStale(),result.windowFull(),"NO_CANDIDATES_IN_WINDOW");
        // 存在候选但偏好不完整时，继续询问缺失字段。
        if(!missing.isEmpty()) return askOrStop(state,missing,result.candidateCount(),true,result.indexStale(),result.windowFull(),"MISSING_PREFERENCES");
        // 候选超过二十或窗口已满时，提示缩小预算或规格范围。
        if(result.candidateCount()>20 || result.windowFull()) return askOrStop(state,List.of(GuideQuestionTopic.BUDGET,GuideQuestionTopic.SPECS),
                result.candidateCount(),true,result.indexStale(),result.windowFull(),"NEEDS_NARROWING");
        // 偏好足够且窗口较小时，按既有排序最多展示三张商品卡。
        return new Plan("CANDIDATES","SUFFICIENT_WINDOW",result.candidateCount(),true,result.indexStale(),result.windowFull(),List.of(),
                List.copyOf(result.candidates().subList(0,Math.min(3,result.candidates().size()))));
    }
    // 未达到轮次上限时返回许可追问主题，达到上限则降级普通搜索。
    private Plan askOrStop(GuideStateSnapshot state,List<GuideQuestionTopic> topics,int count,boolean queried,boolean stale,boolean full,String reason) {
        // 达到最大导购轮次后停止追加追问，改用普通搜索。
        if(state.guideRound()>=properties.maxRounds()) return stop(count,queried,stale,full,"ROUND_LIMIT");
        // 复制为不可变列表，防止返回后被外部修改已校验的快照。
        return new Plan("CLARIFY",reason,count,queried,stale,full,List.copyOf(topics),List.of());
    }
    // 返回普通搜索降级计划，并保留候选窗口是否查询、满载和索引过期的事实。
    private Plan stop(int count,boolean queried,boolean stale,boolean full,String reason) {
        // 保留检索窗口统计并输出明确的普通搜索计划。
        return new Plan("SEARCH_FALLBACK",reason,count,queried,stale,full,List.of(),List.of());
    }
    // 封装导购结果类型、窗口统计、许可追问主题与展示商品。
    public record Plan(String outcome,String reason,int candidateCount,boolean queryPerformed,boolean indexStale,boolean windowFull,
            List<GuideQuestionTopic> allowedTopics,List<GuideProductCard> products) { }
}
