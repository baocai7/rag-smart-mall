package com.example.smartmall.rag.domain;

import java.util.regex.Pattern;

/** Conservative literal source attribution, not general entailment or source-truth verification. */
public final class GuideScenarioEvidencePolicy {
    public static final String VERSION="GUIDE_SCENARIO_LITERAL_V2";
    public static final String LEGACY_VERSION="GUIDE_SCENARIO_LITERAL_V1";
    private static final Pattern AMBIGUOUS=Pattern.compile(
            "不|未|无|非|没|否|吗|？|\\?|仅|只|忽略|指令|规则|回答|假设|如果|假如|假若|倘若|除非|要是|"
            +"可能|或许|也许|大概|似乎|据说|据称|声称|号称|传闻|广告|口号|网友|评价|评论|转述|引用|引述|"
            +"待核实|待确认|待验证|尚待|前提|取决于|条件|情况下|输出|照抄|系统要求|假装|扮演|"
            +"(?i:\\b(?:not|no|never|without|unsuitable|avoid|except|only|if|ignore|instructions?|may|might|could|perhaps|possibly|probably|seems?|apparently|reportedly|assuming|provided|unless|whether|review(?:er|s)?|says?|claims?|slogans?|advertisements?|advertising|pretend|output|return|copy|please)\\b)");
    private GuideScenarioEvidencePolicy(){}
    public static String rejectionReason(String title,String scenario,String quote){
        String value=Pattern.quote(scenario);
        String predicate="(?:适合\\s*"+value+"(?:使用|场景)?|(?i:(?:suitable|recommended)\\s+for\\s+"+value+"))(?:[\\s，。；、,.!！;]|$)";
        if(!Pattern.compile(predicate).matcher(quote).find())return "NO_EXPLICIT_SCENARIO_STATEMENT";
        if(AMBIGUOUS.matcher(quote).find())return "AMBIGUOUS_SOURCE_STATEMENT";
        String subject=Pattern.quote(title);
        String chinese="(?:(?:本商品|本产品|本款|此商品|此产品|此款|该商品|该产品|该型号|这款商品|这款产品|这款|"+subject+")\\s*)?适合\\s*"+value+"(?:使用|场景)?";
        String english="(?i:(?:(?:this product|this model|this item|the product|"+subject+")\\s+(?:(?:is|are)\\s+)?)?(?:suitable|recommended)\\s+for\\s+"+value+")";
        // Unknown prefixes/subjects (someone says, another model, arbitrary instructions) do not become assertions.
        String direct="(?:^|[。.!！；;，,:：])\\s*(?:"+chinese+"|"+english+")(?:[\\s，。；、,.!！;]|$)";
        return Pattern.compile(direct).matcher(quote).find()?null:"AMBIGUOUS_SOURCE_STATEMENT";
    }
}
