// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入商品目录能力，映射用户标签并复核当前商品事实。
import com.example.smartmall.catalog.application.*;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.*;
// 使用精确十进制金额表示预算，避免浮点误差。
import java.math.BigDecimal;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.*;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Propagation;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Transactional;

/** Server merges quoted current-message additions/updates, then revalidates the entire prospective state. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 优先处理明确编辑，否则合并本轮提取的增量，并复核合并后的完整目录约束。
public class GuideSlotIncrementalMappingService {
    // 保存当前消息偏好提取器。
    private final GuideSlotExtractionService extraction;
    // 保存偏好语义风险门禁。
    private final GuideSlotSafetyPolicy safety;
    // 保存当前商品目录映射与复核服务。
    private final GuideCatalogMappingService catalog;
    // 保存完整偏好的目录指纹复核器。
    private final GuideCatalogConfirmationService confirmation;
    // 保存明确偏好编辑解析器。
    private final GuideExplicitSlotEditService edits;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideSlotIncrementalMappingService(GuideSlotExtractionService extraction,GuideSlotSafetyPolicy safety,
            GuideCatalogMappingService catalog,GuideCatalogConfirmationService confirmation,GuideExplicitSlotEditService edits){
        // 装配当前消息偏好提取器、偏好语义风险门禁、当前商品目录映射与复核服务、完整偏好的目录指纹复核器、明确偏好编辑解析器。
        this.extraction=extraction;this.safety=safety;this.catalog=catalog;this.confirmation=confirmation;this.edits=edits;
    }
    // 禁止在已有数据库事务中执行本方法，避免模型或搜索调用占用事务锁。
    @Transactional(propagation=Propagation.NEVER)
    // 解析当前消息并返回待确认偏好；无法可靠映射时返回明确的普通搜索降级原因。
    public GuideSlotMappingService.Result propose(String message,GuideSlots confirmed){
        // 要求必需输入或依赖存在，避免在业务途中出现空指针。
        Objects.requireNonNull(confirmed,"Confirmed slots are required.");
        // 优先处理明确编辑指令；命中时不再调用模型做增量提取。
        var edited=edits.propose(message,confirmed);if(edited!=null)return edited;
        // 读取模型原文提案及实际模板来源，作为本轮后续校验和返回的依据。
        var extracted=extraction.extract(message);
        // 返回明确的普通搜索降级原因，并保留本轮来源信息。
        if(!"PROPOSED".equals(extracted.outcome()))return fallback(extracted.reason(),extracted);
        // 读取本轮消息明确提出的偏好增量，作为本轮后续校验和返回的依据。
        var delta=extracted.proposal();
        // 返回明确的普通搜索降级原因，并保留本轮来源信息。
        if(safety.requiresIncrementalClarification(message.strip(),delta))return fallback("SEMANTIC_REVIEW_REQUIRED",extracted);
        try{
            // 根据当前是否提供有效值选择目录解析后的偏好映射结果，保留缺省或降级语义。
            var mapped=catalog.resolveIncrement(confirmed.categoryId(),delta.category()==null?null:delta.category().value(),
                    delta.specs().stream().map(s->new GuideCatalogMappingService.Spec(s.name(),s.value())).toList(),
                    delta.excludeBrands().stream().map(GuideSlotProposal.Term::value).toList());
            // 返回明确的普通搜索降级原因，并保留本轮来源信息。
            if(!"MAPPED".equals(mapped.outcome()))return fallback(mapped.reason(),extracted);
            // 建立保持插入顺序的规格编码到取值的有序映射，稳定后续序列化和展示顺序。
            var specs=new LinkedHashMap<>(confirmed.specs());specs.putAll(mapped.specs());
            // 建立用于去重的需要排除的品牌集合，拒绝重复或冲突输入。
            var brands=new LinkedHashSet<>(confirmed.excludeBrands());brands.addAll(mapped.excludeBrands());
            // 读取带原文引用的预算上下界，作为本轮后续校验和返回的依据。
            var budget=delta.budget();
            // 声明继承原偏好并应用增量后的完整偏好，由随后受保护的调用赋值。
            GuideSlots merged;
            try{
                // 构造完整偏好并复用其分类、预算、规格和品牌约束校验。
                merged=new GuideSlots(mapped.categoryId(),budget==null || budget.min()==null?confirmed.budgetMin():budget.min(),
                        budget==null || budget.max()==null?confirmed.budgetMax():budget.max(),
                        delta.scenario()==null?confirmed.scenario():delta.scenario().value(),specs,List.copyOf(brands),confirmed.onlyInStock());
            // 返回明确的普通搜索降级原因，并保留本轮来源信息。
            }catch(IllegalArgumentException ex){return fallback("MERGED_SLOTS_INVALID",extracted);}
            // Category changes never silently erase old specifications; the entire inherited set must still be valid.
            // 复核分类、规格和排除品牌在当前目录中仍然有效；返回明确的普通搜索降级原因，并保留本轮来源信息。
            if(confirmation.fingerprint(merged.categoryId(),merged.specs(),merged.excludeBrands()).isEmpty())return fallback("MERGED_CATALOG_REVIEW_REQUIRED",extracted);
            // 返回明确的普通搜索降级原因，并保留本轮来源信息。
            if(same(confirmed,merged))return fallback("NO_SLOT_CHANGES",extracted);
            // 形成待用户确认的完整偏好，记录模型或明确编辑的真实来源。
            return new GuideSlotMappingService.Result("REVIEW_REQUIRED",null,merged,true,extracted.promptVersionId(),extracted.promptVersion());
        // 返回明确的普通搜索降级原因，并保留本轮来源信息。
        }catch(RuntimeException ex){return fallback("CATALOG_UNAVAILABLE",extracted);}
    }
    // 比较全部偏好是否有实际变化，金额使用数值比较而非小数位比较。
    private boolean same(GuideSlots a,GuideSlots b){return Objects.equals(a.categoryId(),b.categoryId()) && money(a.budgetMin(),b.budgetMin()) && money(a.budgetMax(),b.budgetMax())
            && Objects.equals(a.scenario(),b.scenario()) && a.specs().equals(b.specs()) && a.excludeBrands().equals(b.excludeBrands()) && a.onlyInStock()==b.onlyInStock();}
    // 按数值比较可空金额，避免 100 与 100.00 被当作两种预算。
    private boolean money(BigDecimal a,BigDecimal b){return a==null?b==null:b!=null && a.compareTo(b)==0;}
    // 构建带原因的降级结果，并保留可用的提示词版本来源。
    private GuideSlotMappingService.Result fallback(String reason,GuideSlotExtractionService.Result extracted){return new GuideSlotMappingService.Result("SEARCH_FALLBACK",reason,null,false,extracted.promptVersionId(),extracted.promptVersion());}
}
