package com.example.smartmall.rag.domain;

import java.util.*;
import java.util.regex.Pattern;

/** Entire-message explicit commands only; never extracts destructive verbs from arbitrary prose. */
public final class GuideSlotEditParser {
    private static final Pattern INTENT=Pattern.compile("清空|删除|移除|取消|仅看有货|只看有货|不限库存|包含缺货");
    private static final Pattern LABEL_RISK=Pattern.compile("不|没|无|别|或|还是|也许|可能|如果|但|然后|再|[?？:：]");
    public enum Type { CLEAR_ALL,CLEAR_CATEGORY,CLEAR_BUDGET,CLEAR_BUDGET_MIN,CLEAR_BUDGET_MAX,CLEAR_SCENARIO,CLEAR_SPECS,REMOVE_SPEC,REMOVE_SPEC_CODE,CLEAR_BRANDS,REMOVE_BRAND,STOCK_ON,STOCK_OFF }
    public record Operation(Type type,String target) { }
    public record Parsed(boolean attempted,String reason,List<Operation> operations){public Parsed{operations=List.copyOf(operations);}}
    public Parsed parse(String message){
        if(message==null || message.isBlank())return new Parsed(false,null,List.of());
        String text=message.strip();if(text.endsWith("。"))text=text.substring(0,text.length()-1).strip();
        boolean attempted=INTENT.matcher(text).find();if(!attempted)return new Parsed(false,null,List.of());
        if(text.length()>2000 || text.chars().anyMatch(Character::isISOControl))return rejected();
        String[] clauses=text.split("[，,；;]",-1);if(clauses.length>10)return rejected();
        var edits=new ArrayList<Operation>();
        for(String clause:clauses){var op=operation(clause.strip());if(op==null)return rejected();edits.add(op);}
        return new Parsed(true,null,edits);
    }
    private Operation operation(String clause){
        var type=switch(clause){
            case "清空全部偏好" -> Type.CLEAR_ALL;
            case "清空分类","取消分类限制" -> Type.CLEAR_CATEGORY;
            case "清空预算","取消预算限制" -> Type.CLEAR_BUDGET;
            case "清空预算下限","取消预算下限" -> Type.CLEAR_BUDGET_MIN;
            case "清空预算上限","取消预算上限" -> Type.CLEAR_BUDGET_MAX;
            case "清空场景","取消场景限制" -> Type.CLEAR_SCENARIO;
            case "清空规格","清空所有规格" -> Type.CLEAR_SPECS;
            case "清空排除品牌","取消所有排除品牌" -> Type.CLEAR_BRANDS;
            case "仅看有货","只看有货","开启仅看有货" -> Type.STOCK_ON;
            case "不限库存","关闭仅看有货","包含缺货商品" -> Type.STOCK_OFF;
            default -> null;
        };
        if(type!=null)return new Operation(type,null);
        for(String prefix:List.of("删除规格代码","移除规格代码","删除规格","移除规格","取消排除品牌","移除排除品牌"))if(clause.startsWith(prefix)){
            boolean spec=prefix.contains("规格");String target=label(clause.substring(prefix.length()).strip(),spec?64:128);
            return target==null?null:new Operation(prefix.endsWith("代码")?Type.REMOVE_SPEC_CODE:spec?Type.REMOVE_SPEC:Type.REMOVE_BRAND,target);
        }
        return null;
    }
    private String label(String value,int max){
        boolean quoted=false;
        for(var pair:List.of(List.of("「","」"),List.of("“","”"),List.of("\"","\"")))if(value.startsWith(pair.get(0)) && value.endsWith(pair.get(1)) && value.length()>=2){
            value=value.substring(1,value.length()-1);quoted=true;break;
        }
        if(value.isBlank() || value.length()>max || !value.equals(value.strip()) || value.chars().anyMatch(Character::isISOControl)
                || value.matches(".*[「」“”\"，,；;。].*") || !quoted && LABEL_RISK.matcher(value).find())return null;
        return value;
    }
    private Parsed rejected(){return new Parsed(true,"SEMANTIC_REVIEW_REQUIRED",List.of());}
}
