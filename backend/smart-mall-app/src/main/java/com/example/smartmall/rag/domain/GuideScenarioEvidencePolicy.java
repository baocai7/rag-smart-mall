package com.example.smartmall.rag.domain;

// 引入 Pattern，提供时间、集合、数值或传输等基础类型。
import java.util.regex.Pattern;

/** Conservative literal source attribution, not general entailment or source-truth verification. */
// 使用保守的字面规则判断来源是否明确陈述适用场景；不做一般语义蕴含或真伪鉴定。
public final class GuideScenarioEvidencePolicy {
    // 标记当前字面证据策略版本，历史快照可据此复核。
    public static final String VERSION="GUIDE_SCENARIO_LITERAL_V2";
    // 保留旧策略版本标识，支持历史记录兼容。
    public static final String LEGACY_VERSION="GUIDE_SCENARIO_LITERAL_V1";
    // 匹配否定、疑问、条件、转述及指令语气；命中则不把引文当明确肯定陈述。
    private static final Pattern AMBIGUOUS=Pattern.compile(
            "不|未|无|非|没|否|吗|？|\\?|仅|只|忽略|指令|规则|回答|假设|如果|假如|假若|倘若|除非|要是|"
            +"可能|或许|也许|大概|似乎|据说|据称|声称|号称|传闻|广告|口号|网友|评价|评论|转述|引用|引述|"
            +"待核实|待确认|待验证|尚待|前提|取决于|条件|情况下|输出|照抄|系统要求|假装|扮演|"
            +"(?i:\\b(?:not|no|never|without|unsuitable|avoid|except|only|if|ignore|instructions?|may|might|could|perhaps|possibly|probably|seems?|apparently|reportedly|assuming|provided|unless|whether|review(?:er|s)?|says?|claims?|slogans?|advertisements?|advertising|pretend|output|return|copy|please)\\b)");
    // 策略无实例状态，只通过静态方法调用。
    private GuideScenarioEvidencePolicy(){}
    // 根据商品标题、用户场景和来源引文返回拒绝原因；null 表示通过字面规则。
    public static String rejectionReason(String title,String scenario,String quote){
        // 将场景转义为正则字面量，避免用户输入改变匹配规则。
        String value=Pattern.quote(scenario);
        // 构造中英文适用性谓语，并要求场景后有合理边界。
        String predicate="(?:适合\\s*"+value+"(?:使用|场景)?|(?i:(?:suitable|recommended)\\s+for\\s+"+value+"))(?:[\\s，。；、,.!！;]|$)";
        // 没有明确出现适合该场景的措辞时，标记缺少直接场景陈述。
        if(!Pattern.compile(predicate).matcher(quote).find())return "NO_EXPLICIT_SCENARIO_STATEMENT";
        // 引文含否定、转述、条件或指令等歧义信号时保守拒绝。
        if(AMBIGUOUS.matcher(quote).find())return "AMBIGUOUS_SOURCE_STATEMENT";
        // 将商品标题按正则字面量处理，防止标题中的符号影响主语识别。
        String subject=Pattern.quote(title);
        // 中文只接受当前商品指称或精确标题作为可选主语。
        String chinese="(?:(?:本商品|本产品|本款|此商品|此产品|此款|该商品|该产品|该型号|这款商品|这款产品|这款|"+subject+")\\s*)?适合\\s*"+value+"(?:使用|场景)?";
        // 英文只接受当前商品指称或精确标题及受控适用性谓语。
        String english="(?i:(?:(?:this product|this model|this item|the product|"+subject+")\\s+(?:(?:is|are)\\s+)?)?(?:suitable|recommended)\\s+for\\s+"+value+")";
        // Unknown prefixes/subjects (someone says, another model, arbitrary instructions) do not become assertions.
        // 约束断言从句首或标点边界开始，避免任意前缀被错误归属为本商品陈述。
        String direct="(?:^|[。.!！；;，,:：])\\s*(?:"+chinese+"|"+english+")(?:[\\s，。；、,.!！;]|$)";
        // 通过受控主语及直接陈述匹配才允许；否则返回来源陈述有歧义。
        return Pattern.compile(direct).matcher(quote).find()?null:"AMBIGUOUS_SOURCE_STATEMENT";
    }
}
