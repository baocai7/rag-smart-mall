// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入商品目录能力，映射用户标签并复核当前商品事实。
import com.example.smartmall.catalog.application.GuideCatalogMappingService;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.GuideSlots;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Propagation;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Transactional;

/** Model proposal -> conservative review gate -> current catalog preview; no state/message/search writes. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 把模型原文提案经过语义风险门禁和当前目录映射，形成待确认偏好。
public class GuideSlotMappingService {
    // 保存当前消息偏好提取器。
    private final GuideSlotExtractionService extraction;
    // 保存偏好语义风险门禁。
    private final GuideSlotSafetyPolicy safety;
    // 保存当前商品目录映射与复核服务。
    private final GuideCatalogMappingService catalog;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideSlotMappingService(GuideSlotExtractionService extraction, GuideSlotSafetyPolicy safety, GuideCatalogMappingService catalog) {
        // 装配当前消息偏好提取器、偏好语义风险门禁、当前商品目录映射与复核服务。
        this.extraction = extraction; this.safety = safety; this.catalog = catalog;
    }

    // 禁止在已有数据库事务中执行本方法，避免模型或搜索调用占用事务锁。
    @Transactional(propagation = Propagation.NEVER)
    // 解析当前消息并返回待确认偏好；无法可靠映射时返回明确的普通搜索降级原因。
    public Result propose(String message) {
        // 读取模型原文提案及实际模板来源，作为本轮后续校验和返回的依据。
        var extracted = extraction.extract(message);
        // 返回明确的普通搜索降级原因，并保留本轮来源信息。
        if (!"PROPOSED".equals(extracted.outcome())) return fallback(extracted.reason(), extracted);
        // 读取待确认或已读取的偏好提案，作为本轮后续校验和返回的依据。
        var proposal = extracted.proposal();
        // 返回明确的普通搜索降级原因，并保留本轮来源信息。
        if (safety.requiresClarification(message.strip(), proposal)) return fallback("SEMANTIC_REVIEW_REQUIRED", extracted);
        // 声明目录解析后的偏好映射结果，由随后受保护的调用赋值。
        GuideCatalogMappingService.Result mapped;
        try {
            // 根据当前是否提供有效值选择目录解析后的偏好映射结果，保留缺省或降级语义。
            mapped = catalog.resolve(proposal.category() == null ? null : proposal.category().value(),
                    proposal.specs().stream().map(s -> new GuideCatalogMappingService.Spec(s.name(), s.value())).toList(),
                    proposal.excludeBrands().stream().map(b -> b.value()).toList());
        // 返回明确的普通搜索降级原因，并保留本轮来源信息。
        } catch (RuntimeException ex) { return fallback("CATALOG_UNAVAILABLE", extracted); }
        // 返回明确的普通搜索降级原因，并保留本轮来源信息。
        if (!"MAPPED".equals(mapped.outcome())) return fallback(mapped.reason(), extracted);
        // 读取带原文引用的预算上下界，作为本轮后续校验和返回的依据。
        var budget = proposal.budget();
        // 构造完整偏好并复用其分类、预算、规格和品牌约束校验。
        var slots = new GuideSlots(mapped.categoryId(), budget == null ? null : budget.min(), budget == null ? null : budget.max(),
                proposal.scenario() == null ? null : proposal.scenario().value(), mapped.specs(), mapped.excludeBrands(), false);
        // Even successful exact mapping cannot establish semantic completeness or resolve all negation.
        // 目录精确映射成功也仍需用户显式确认，不能据此断言语义完全正确。
        return new Result("REVIEW_REQUIRED", null, slots, true, extracted.promptVersionId(), extracted.promptVersion());
    }

    // 构建带原因的降级结果，并保留可用的提示词版本来源。
    private Result fallback(String reason, GuideSlotExtractionService.Result extracted) {
        // 返回明确降级状态、原因和可用的实际模板版本。
        return new Result("SEARCH_FALLBACK", reason, null, false, extracted.promptVersionId(), extracted.promptVersion());
    }
    // 封装本次流程的结果、原因和实际使用的提示词来源。
    public record Result(String outcome, String reason, GuideSlots proposedSlots, boolean requiresConfirmation,
            Long promptVersionId, Integer promptVersion,String proposalSource) {
        // 兼容原有模型提取结果构造，默认来源明确记录为模型提取。
        public Result(String outcome,String reason,GuideSlots proposedSlots,boolean requiresConfirmation,Long promptVersionId,Integer promptVersion){
            // 补齐本重载缺省的依赖或可选字段，复用完整构造器。
            this(outcome,reason,proposedSlots,requiresConfirmation,promptVersionId,promptVersion,"MODEL_SLOT_EXTRACTION");
        }
        // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
        public Result{
            // 只允许模型提取与明确编辑两种来源；明确编辑不得伪造模型版本，成功模型提案必须有正版本。
            if(!java.util.Set.of("MODEL_SLOT_EXTRACTION","EXPLICIT_SLOT_EDIT").contains(proposalSource)
                    || "EXPLICIT_SLOT_EDIT".equals(proposalSource) && (promptVersionId!=null || promptVersion!=null)
                    || "REVIEW_REQUIRED".equals(outcome) && "MODEL_SLOT_EXTRACTION".equals(proposalSource) && (promptVersionId==null || promptVersionId<=0 || promptVersion==null || promptVersion<=0))throw new IllegalArgumentException("Invalid proposal provenance.");
        }
    }
}
