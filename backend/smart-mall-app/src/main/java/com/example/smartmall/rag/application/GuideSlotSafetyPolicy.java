// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.GuideSlotProposal;
// 使用受限正则表达式识别字段格式或语义风险。
import java.util.regex.Pattern;
// 将组件注册到 Spring 容器以便依赖注入。
import org.springframework.stereotype.Component;

/** Conservative review blockers, not a natural-language entailment classifier. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Component
// 对否定、备选和范围词采取保守拦截，仅放行限定形式的明确增量赋值。
public class GuideSlotSafetyPolicy {
    // 保守识别否定、备选、比较与范围词，交由澄清处理。
    private static final Pattern RISK = Pattern.compile(
            "不|没|无|非|别|勿|排除|避开|除外|除了|但|而是|改成|改为|或者|还是|取消|除非|仅|只要|至少|至多|以下|以上|以内|以外|低于|高于|超过|不到|最多|最少|[<>≤≥]|(?i:\\b(?:not|no|without|except|but|or|under|over|below|above|at\\s+least|at\\s+most)\\b)");

    // 先验证明确排除品牌的限定句式，再检测其余消息中的风险词。
    public boolean requiresClarification(String message, GuideSlotProposal proposal) {
        // 以原始用户消息为风险检查文本，后续仅剔除已被引用的明确排除品牌。
        String remaining = message;
        // 逐个检查排除品牌是否有足够明确的排除句式。
        for (var excluded : proposal.excludeBrands()) {
            // A quoted mention alone does not establish an exclusion. Accept only this narrow explicit form.
            // 只有完整匹配不要、排除、不选或避开品牌的原文才视为明确排除。
            if (!excluded.quote().matches("(?:不要|排除|不选|避开)\\s*" + Pattern.quote(excluded.value()))) return true;
            // 去掉已经明确归入排除品牌的原文段，避免其中的否定词重复触发歧义。
            remaining = remaining.replace(excluded.quote(), " ");
        }
        // 剩余文本中出现否定、备选或范围风险词时要求澄清。
        return RISK.matcher(remaining).find();
    }
    /** Narrow explicit assignments can update a field; all other negation/alternatives retain the existing blockers. */
    // 仅消除已匹配的明确赋值句式，再复用否定与备选风险检查。
    public boolean requiresIncrementalClarification(String message,GuideSlotProposal proposal){
        // 读取规范化后的消息或字段值，作为本轮后续校验和返回的依据。
        String normalized=message;
        // 只消除完整规格赋值句式中的改动动词，未匹配文本保留风险检查。
        for(var spec:proposal.specs())normalized=assignment(normalized,spec.quote(),Pattern.quote(spec.name())+"\\s*(?:改为|改成)\\s*"+Pattern.quote(spec.value()));
        // 对明确场景赋值采用同样的限定归一化。
        if(proposal.scenario()!=null)normalized=assignment(normalized,proposal.scenario().quote(),"场景\\s*(?:改为|改成)\\s*"+Pattern.quote(proposal.scenario().value()));
        // 对明确分类或品类赋值采用同样的限定归一化。
        if(proposal.category()!=null)normalized=assignment(normalized,proposal.category().quote(),"(?:分类|品类)\\s*(?:改为|改成)\\s*"+Pattern.quote(proposal.category().value()));
        // 读取带原文引用的预算上下界，作为本轮后续校验和返回的依据。
        var budget=proposal.budget();
        // 有预算增量时进一步检查上下界语义是否冲突。
        if(budget!=null){
            // 原文说上限却提取出下界，或说下限却提取出上界时要求澄清。
            if(budget.quote().contains("上限") && budget.min()!=null || budget.quote().contains("下限") && budget.max()!=null)return true;
            // 定义最多两位小数的非负金额正则片段，用于识别明确预算赋值句式。
            String number="[0-9]+(?:\\.[0-9]{1,2})?";
            // 按是否同时给出上下界构造允许的人民币预算赋值句式。
            String form=budget.min()!=null && budget.max()!=null?"预算\\s*(?:改为|改成)\\s*"+number+"\\s*(?:到|-)\\s*"+number+"\\s*元"
                    :budget.min()!=null?"预算下限\\s*(?:改为|改成)\\s*"+number+"\\s*元":"预算上限\\s*(?:改为|改成)\\s*"+number+"\\s*元";
            // 只在预算引文完整匹配允许的赋值句式时归一化改动动词，其他文字仍接受风险检测。
            normalized=assignment(normalized,budget.quote(),form);
        }
        // 把归一化文本重新交给保守风险检查，未放行的歧义仍需澄清。
        return requiresClarification(normalized,proposal);
    }
    // 只对整段原文匹配限定赋值形式的内容移除改动动词，保留其他歧义。
    private String assignment(String message,String quote,String pattern){
        // 原文整段匹配限定赋值句式时才去除改动词，其他消息保持原样。
        return quote.matches(pattern)?message.replace(quote,quote.replaceFirst("改为|改成","")):message;
    }
}
