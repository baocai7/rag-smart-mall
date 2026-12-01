// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入商品目录能力，映射用户标签并复核当前商品事实。
import com.example.smartmall.catalog.application.*;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.*;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.*;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;

/** Pure command application plus current-catalog reads; returns a prospective state, never applies it. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 解析明确的清除、移除和库存开关指令，只生成待确认偏好，不直接写入会话状态。
public class GuideExplicitSlotEditService {
    // 使用确定性明确编辑解析器识别清除、移除或库存开关，不调用模型猜测指令。
    private final GuideSlotEditParser parser=new GuideSlotEditParser();
    // 保存当前商品目录映射与复核服务。
    private final GuideCatalogMappingService catalog;
    // 保存完整偏好的目录指纹复核器。
    private final GuideCatalogConfirmationService confirmation;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideExplicitSlotEditService(GuideCatalogMappingService catalog,GuideCatalogConfirmationService confirmation){this.catalog=catalog;this.confirmation=confirmation;}
    /** Null means no explicit-edit intent; caller may use the existing model-backed additive extraction. */
    // 解析当前消息并返回待确认偏好；无法可靠映射时返回明确的普通搜索降级原因。
    public GuideSlotMappingService.Result propose(String message,GuideSlots base){
        // 读取已解析的输入或明确编辑指令，作为本轮后续校验和返回的依据。
        var parsed=parser.parse(message);if(!parsed.attempted())return null;
        // 返回明确的普通搜索降级原因，并保留本轮来源信息。
        if(parsed.reason()!=null)return fallback(parsed.reason());
        // 以已确认偏好为编辑基线，分别保留分类、场景、预算上下限和库存开关，后续只应用明确动作。
        String category=base.categoryId(),scenario=base.scenario();var min=base.budgetMin();var max=base.budgetMax();boolean stock=base.onlyInStock();
        // 复制当前规格映射和品牌列表供局部编辑，并记录本条命令已触及的目标以检测冲突。
        var specs=new LinkedHashMap<>(base.specs());var brands=new ArrayList<>(base.excludeBrands());var touched=new HashSet<String>();
        try{
            // 返回明确的普通搜索降级原因，并保留本轮来源信息。
            if(parsed.operations().size()>1 && parsed.operations().stream().anyMatch(o->o.type()==GuideSlotEditParser.Type.CLEAR_ALL))return fallback("CONFLICTING_EXPLICIT_EDITS");
            // 按用户本轮明确编辑的顺序逐项应用；字段和整组触碰记录用于拦截冲突。
            for(var operation:parsed.operations())switch(operation.type()){
                // 明确清空全部偏好，分类、场景、预算、规格、品牌和库存约束一并复位。
                case CLEAR_ALL -> {category=null;scenario=null;min=null;max=null;stock=false;specs.clear();brands.clear();}
                // 清除分类偏好，并登记字段触碰以拒绝同轮冲突。
                case CLEAR_CATEGORY -> {touch(touched,"category");category=null;}
                // 清除场景偏好，并登记本轮修改。
                case CLEAR_SCENARIO -> {touch(touched,"scenario");scenario=null;}
                // 同时清空预算上下界，防止残留旧预算。
                case CLEAR_BUDGET -> {touch(touched,"min");touch(touched,"max");min=null;max=null;}
                // 仅清空预算下界，保留上界。
                case CLEAR_BUDGET_MIN -> {touch(touched,"min");min=null;}
                // 仅清空预算上界，保留下界。
                case CLEAR_BUDGET_MAX -> {touch(touched,"max");max=null;}
                // 清空全部规格，并拒绝与同轮单项规格操作混用。
                case CLEAR_SPECS -> {touchGroup(touched,"spec:");specs.clear();}
                // 清空全部排除品牌，并拒绝与同轮单品牌操作混用。
                case CLEAR_BRANDS -> {touchGroup(touched,"brand:");brands.clear();}
                // 启用仅有货约束，并检查同轮重复修改。
                case STOCK_ON -> {touch(touched,"stock");stock=true;}
                // 关闭仅有货约束，并检查同轮重复修改。
                case STOCK_OFF -> {touch(touched,"stock");stock=false;}
                // 登记成员编辑以检测同轮冲突，再移除该项已确认偏好。
                case REMOVE_BRAND -> {touchMember(touched,"brand:",operation.target());brands.remove(operation.target());}
                // 先校验规格编码格式，再移除该编码对应偏好。
                case REMOVE_SPEC_CODE -> {
                    // 返回明确的普通搜索降级原因，并保留本轮来源信息。
                    if(!operation.target().matches("[A-Za-z0-9_-]{1,64}"))return fallback("UNKNOWN_SPEC");
                    // 登记成员编辑以检测同轮冲突，再移除该项已确认偏好。
                    touchMember(touched,"spec:",operation.target());specs.remove(operation.target());
                }
                // 将用户说的规格名解析为当前分类下的编码，再移除对应偏好。
                case REMOVE_SPEC -> {
                    // 在原分类中解析规格名称，只允许唯一确定的当前目录编码。
                    var reference=catalog.resolveSpecificationReference(base.categoryId(),operation.target());
                    // 返回明确的普通搜索降级原因，并保留本轮来源信息。
                    if(reference.reason()!=null)return fallback(reference.reason());String code=reference.code();
                    // 登记成员编辑以检测同轮冲突，再移除该项已确认偏好。
                    touchMember(touched,"spec:",code);specs.remove(code);
                }
            }
            // 构造完整偏好并复用其分类、预算、规格和品牌约束校验。
            var merged=new GuideSlots(category,min,max,scenario,specs,brands,stock);
            // 返回明确的普通搜索降级原因，并保留本轮来源信息。
            if(merged.equals(base))return fallback("NO_SLOT_CHANGES");
            // 复核分类、规格和排除品牌在当前目录中仍然有效；返回明确的普通搜索降级原因，并保留本轮来源信息。
            if(confirmation.fingerprint(category,specs,brands).isEmpty())return fallback("MERGED_CATALOG_REVIEW_REQUIRED");
            // 形成待用户确认的完整偏好，记录模型或明确编辑的真实来源。
            return new GuideSlotMappingService.Result("REVIEW_REQUIRED",null,merged,true,null,null,"EXPLICIT_SLOT_EDIT");
        // 返回明确的普通搜索降级原因，并保留本轮来源信息。
        }catch(ConflictingEdit ex){return fallback("CONFLICTING_EXPLICIT_EDITS");}
        // 返回明确的普通搜索降级原因，并保留本轮来源信息。
        catch(RuntimeException ex){return fallback("CATALOG_UNAVAILABLE");}
    }
    // 记录已编辑字段，同轮重复操作同一字段时抛出冲突。
    private void touch(Set<String> touched,String field){if(!touched.add(field))throw new ConflictingEdit();}
    // 检查整组清除与成员编辑是否冲突，再记录该成员。
    private void touchMember(Set<String> touched,String group,String value){if(touched.contains(group+"*"))throw new ConflictingEdit();touch(touched,group+value);}
    // 检查该组是否已有成员编辑，避免整组清除覆盖同轮其他指令。
    private void touchGroup(Set<String> touched,String group){if(touched.stream().anyMatch(s->s.startsWith(group)))throw new ConflictingEdit();touch(touched,group+"*");}
    // 返回明确编辑来源的搜索降级结果，不附带任何模型提示词版本。
    private GuideSlotMappingService.Result fallback(String reason){return new GuideSlotMappingService.Result("SEARCH_FALLBACK",reason,null,false,null,null,"EXPLICIT_SLOT_EDIT");}
    // 用内部异常终止同一字段或组内相互冲突的编辑。
    private static class ConflictingEdit extends RuntimeException { }
}
