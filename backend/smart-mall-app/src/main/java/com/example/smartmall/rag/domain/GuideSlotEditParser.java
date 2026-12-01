package com.example.smartmall.rag.domain;

// 引入 *，提供时间、集合、数值或传输等基础类型。
import java.util.*;
// 引入 Pattern，提供时间、集合、数值或传输等基础类型。
import java.util.regex.Pattern;

/** Entire-message explicit commands only; never extracts destructive verbs from arbitrary prose. */
// 只解析整条消息中的明确偏好编辑命令，避免从随意聊天里误提取删除或清空意图。
public final class GuideSlotEditParser {
    // 先检测清空、移除或库存切换等编辑意图关键词。
    private static final Pattern INTENT=Pattern.compile("清空|删除|移除|取消|仅看有货|只看有货|不限库存|包含缺货");
    // 未加引号的目标标签含否定、选择、条件或疑问时要求人工语义复核。
    private static final Pattern LABEL_RISK=Pattern.compile("不|没|无|别|或|还是|也许|可能|如果|但|然后|再|[?？:：]");
    // 枚举允许的清空、删除单项和库存切换动作，不允许任意状态操作。
    public enum Type { CLEAR_ALL,CLEAR_CATEGORY,CLEAR_BUDGET,CLEAR_BUDGET_MIN,CLEAR_BUDGET_MAX,CLEAR_SCENARIO,CLEAR_SPECS,REMOVE_SPEC,REMOVE_SPEC_CODE,CLEAR_BRANDS,REMOVE_BRAND,STOCK_ON,STOCK_OFF }
    // 保存明确动作与可选目标标签，尚不执行状态变更。
    // 字段 type：动作或事件的受控类型。
    // 字段 target：显式编辑动作的目标名称或代码。
    public record Operation(Type type,String target) { }
    // attempted 区分普通聊天与编辑尝试；失败原因和不可变动作列表交给上层处理。
    // 字段 attempted：消息是否尝试进行明确偏好编辑。
    // 字段 reason：受控业务原因代码。
    // 字段 operations：已解析且整体通过验证的动作列表。
    public record Parsed(boolean attempted,String reason,List<Operation> operations){public Parsed{operations=List.copyOf(operations);}}
    // 解析原始消息；只有所有分句都可明确解释时才返回整组编辑动作。
    public Parsed parse(String message){
        // 空消息视为未尝试编辑，返回空动作列表。
        if(message==null || message.isBlank())return new Parsed(false,null,List.of());
        // 去掉首尾空白，并容忍末尾一个中文句号。
        String text=message.strip();if(text.endsWith("。"))text=text.substring(0,text.length()-1).strip();
        // 没有编辑意图就交还普通提取链路，避免误拦正常聊天。
        boolean attempted=INTENT.matcher(text).find();if(!attempted)return new Parsed(false,null,List.of());
        // 过长或含控制字符的编辑尝试直接拒绝。
        if(text.length()>2000 || text.chars().anyMatch(Character::isISOControl))return rejected();
        // 只按中英文逗号、分号分句，最多十个动作，保留空分句供拒绝。
        String[] clauses=text.split("[，,；;]",-1);if(clauses.length>10)return rejected();
        // 收集已经成功识别的动作；任一分句失败则整条命令不生效。
        var edits=new ArrayList<Operation>();
        // 逐句解析；无法明确识别的分句立即触发语义复核，而不是部分执行。
        for(String clause:clauses){var op=operation(clause.strip());if(op==null)return rejected();edits.add(op);}
        // 整条消息完全匹配受支持语法后，返回可供后续执行的动作序列。
        return new Parsed(true,null,edits);
    }
    // 将一条完整分句匹配到固定动作，或解析带目标的删除命令。
    private Operation operation(String clause){
        // 固定短语优先匹配无目标动作，降低模糊语言误操作风险。
        var type=switch(clause){
            // 精确匹配清空所有偏好的整句命令。
            case "清空全部偏好" -> Type.CLEAR_ALL;
            // 精确匹配移除分类限制的命令。
            case "清空分类","取消分类限制" -> Type.CLEAR_CATEGORY;
            // 同时清空预算上下限。
            case "清空预算","取消预算限制" -> Type.CLEAR_BUDGET;
            // 仅移除预算下限，保留上限。
            case "清空预算下限","取消预算下限" -> Type.CLEAR_BUDGET_MIN;
            // 仅移除预算上限，保留下限。
            case "清空预算上限","取消预算上限" -> Type.CLEAR_BUDGET_MAX;
            // 仅移除使用场景偏好。
            case "清空场景","取消场景限制" -> Type.CLEAR_SCENARIO;
            // 清空全部规格约束。
            case "清空规格","清空所有规格" -> Type.CLEAR_SPECS;
            // 清空品牌排除列表。
            case "清空排除品牌","取消所有排除品牌" -> Type.CLEAR_BRANDS;
            // 开启仅查看有库存商品的约束。
            case "仅看有货","只看有货","开启仅看有货" -> Type.STOCK_ON;
            // 关闭库存限制，允许缺货商品参与后续筛选。
            case "不限库存","关闭仅看有货","包含缺货商品" -> Type.STOCK_OFF;
            // 非固定整句命令继续尝试解析指定目标的删除动作。
            default -> null;
        };
        // 无目标命令已匹配，直接返回动作。
        if(type!=null)return new Operation(type,null);
        // 对规格名称、规格代码与排除品牌的受控前缀逐个匹配。
        for(String prefix:List.of("删除规格代码","移除规格代码","删除规格","移除规格","取消排除品牌","移除排除品牌"))if(clause.startsWith(prefix)){
            // 识别规格类目标并设置 64 字符限制，品牌类则使用 128 字符限制。
            boolean spec=prefix.contains("规格");String target=label(clause.substring(prefix.length()).strip(),spec?64:128);
            // 目标标签不合格则拒绝；否则按前缀区分删除代码、名称或品牌。
            return target==null?null:new Operation(prefix.endsWith("代码")?Type.REMOVE_SPEC_CODE:spec?Type.REMOVE_SPEC:Type.REMOVE_BRAND,target);
        }
        // 没有任何受控命令匹配，不能擅自执行编辑。
        return null;
    }
    // 校验删除目标，允许成对引号明确界定含特殊语义词的名称。
    private String label(String value,int max){
        // 记录是否存在受支持的完整引用边界。
        boolean quoted=false;
        // 依次识别中文直角引号、弯引号和英文双引号。
        for(var pair:List.of(List.of("「","」"),List.of("“","”"),List.of("\"","\"")))if(value.startsWith(pair.get(0)) && value.endsWith(pair.get(1)) && value.length()>=2){
            // 去掉外侧引号并记为明确引用，停止继续匹配其他引号。
            value=value.substring(1,value.length()-1);quoted=true;break;
        }
        // 拒绝空、超长、首尾空白、控制字符、残留引号或分句符号；未引用目标还需排除歧义词。
        if(value.isBlank() || value.length()>max || !value.equals(value.strip()) || value.chars().anyMatch(Character::isISOControl)
                || value.matches(".*[「」“”\"，,；;。].*") || !quoted && LABEL_RISK.matcher(value).find())return null;
        // 返回已验证的精确标签，后续再映射到规格或品牌。
        return value;
    }
    // 返回稳定的语义复核原因，并清空动作，避免部分变更。
    private Parsed rejected(){return new Parsed(true,"SEMANTIC_REVIEW_REQUIRED",List.of());}
}
