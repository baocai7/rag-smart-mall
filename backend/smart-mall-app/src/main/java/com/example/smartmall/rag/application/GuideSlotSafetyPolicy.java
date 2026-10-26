package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.GuideSlotProposal;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Conservative review blockers, not a natural-language entailment classifier. */
@Component
public class GuideSlotSafetyPolicy {
    private static final Pattern RISK = Pattern.compile(
            "不|没|无|非|别|勿|排除|避开|除外|除了|但|而是|改成|改为|或者|还是|取消|除非|仅|只要|至少|至多|以下|以上|以内|以外|低于|高于|超过|不到|最多|最少|[<>≤≥]|(?i:\\b(?:not|no|without|except|but|or|under|over|below|above|at\\s+least|at\\s+most)\\b)");

    public boolean requiresClarification(String message, GuideSlotProposal proposal) {
        String remaining = message;
        for (var excluded : proposal.excludeBrands()) {
            // A quoted mention alone does not establish an exclusion. Accept only this narrow explicit form.
            if (!excluded.quote().matches("(?:不要|排除|不选|避开)\\s*" + Pattern.quote(excluded.value()))) return true;
            remaining = remaining.replace(excluded.quote(), " ");
        }
        return RISK.matcher(remaining).find();
    }
    /** Narrow explicit assignments can update a field; all other negation/alternatives retain the existing blockers. */
    public boolean requiresIncrementalClarification(String message,GuideSlotProposal proposal){
        String normalized=message;
        for(var spec:proposal.specs())normalized=assignment(normalized,spec.quote(),Pattern.quote(spec.name())+"\\s*(?:改为|改成)\\s*"+Pattern.quote(spec.value()));
        if(proposal.scenario()!=null)normalized=assignment(normalized,proposal.scenario().quote(),"场景\\s*(?:改为|改成)\\s*"+Pattern.quote(proposal.scenario().value()));
        if(proposal.category()!=null)normalized=assignment(normalized,proposal.category().quote(),"(?:分类|品类)\\s*(?:改为|改成)\\s*"+Pattern.quote(proposal.category().value()));
        var budget=proposal.budget();
        if(budget!=null){
            if(budget.quote().contains("上限") && budget.min()!=null || budget.quote().contains("下限") && budget.max()!=null)return true;
            String number="[0-9]+(?:\\.[0-9]{1,2})?";
            String form=budget.min()!=null && budget.max()!=null?"预算\\s*(?:改为|改成)\\s*"+number+"\\s*(?:到|-)\\s*"+number+"\\s*元"
                    :budget.min()!=null?"预算下限\\s*(?:改为|改成)\\s*"+number+"\\s*元":"预算上限\\s*(?:改为|改成)\\s*"+number+"\\s*元";
            normalized=assignment(normalized,budget.quote(),form);
        }
        return requiresClarification(normalized,proposal);
    }
    private String assignment(String message,String quote,String pattern){
        return quote.matches(pattern)?message.replace(quote,quote.replaceFirst("改为|改成","")):message;
    }
}
