// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.GuideSlotProposal;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.GuideSlots;
// 引入 JSON 处理能力，编码历史快照并严格检查模型输出结构。
import com.fasterxml.jackson.core.JsonParser;
// 引入 JSON 处理能力，编码历史快照并严格检查模型输出结构。
import com.fasterxml.jackson.databind.*;
// 使用精确十进制金额表示预算，避免浮点误差。
import java.math.BigDecimal;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.*;
// 使用受限正则表达式识别字段格式或语义风险。
import java.util.regex.Pattern;
// 将组件注册到 Spring 容器以便依赖注入。
import org.springframework.stereotype.Component;

/** Literal provenance and structural validation, not a semantic entailment or catalog-mapping oracle. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Component
// 严格校验模型 JSON 的结构、重复键、原文引用和人民币金额；不代替语义理解或目录映射。
public class GuideSlotProposalParser {
    // 从预算引用原文识别最多两位小数的金额。
    private static final Pattern NUMBER=Pattern.compile("(?<![0-9.−])[+-]?[0-9]+(?:\\.[0-9]{1,2})?(?![0-9.])");
    // 保存开启严格结构验证的 JSON 读取器。
    private final ObjectReader reader;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideSlotProposalParser(ObjectMapper mapper){
        // 读取开启严格结构验证的 JSON 读取器，作为本轮后续校验和返回的依据。
        reader=mapper.reader().with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }
    // 把受限 JSON 输出解析为带原文出处的槽位提案，任何结构或引用异常均拒绝。
    public GuideSlotProposal parse(String output,String message){
        // 模型输出最多一万两千字符；用户原文必须非空且不超过两千字符，否则不进入 JSON 解析。
        if (output==null || output.length()>12000 || message==null || message.isBlank() || message.length()>2000) throw invalid();
        try {
            // 解析 JSON 结构，并由后续字段检查拒绝不符合契约的内容。
            JsonNode root=reader.readTree(output);
            // 根对象必须恰好包含分类、预算、场景、规格和排除品牌五个字段。
            fields(root,"category","budget","scenario","specs","excludeBrands");
            // 解析带用户原文引用的分类标签建议；此时仍是标签，还不是受控分类 ID。
            var category=term(root.get("category"),message,128);
            // 解析带原文依据的使用场景标签，并限制长度。
            var scenario=term(root.get("scenario"),message,200);
            // 读取带原文引用的预算上下界，作为本轮后续校验和返回的依据。
            GuideSlotProposal.Budget budget=null;
            // 读取可空预算对象，未提供预算时不构造金额边界。
            JsonNode b=root.get("budget");
            // 只有模型明确给出预算对象时才验证金额及币种出处。
            if (!b.isNull()) {
                // 预算对象只允许上下界与原文引用，并要求引用来自本轮消息。
                fields(b,"min","max","quote");String quote=quote(b,message);
                // 分别读取模型声明的预算下限与上限，非法金额由 amount 拒绝。
                BigDecimal min=amount(b.get("min")),max=amount(b.get("max"));
                // 预算对象必须至少给出一个上下界，不能以空预算伪装已提取到金额。
                if (min==null && max==null) throw invalid();
                // 构造完整偏好并复用其分类、预算、规格和品牌约束校验。
                new GuideSlots(null,min,max,null,null,null,false); // shared money range/precision bound
                // 读取统一大小写后用于币种检查的预算原文，作为本轮后续校验和返回的依据。
                String currency=quote.toUpperCase(Locale.ROOT);
                // 仅接受明确人民币标记；即使含人民币词也拒绝混入其他币种。
                if (!(currency.contains("元") || currency.contains("人民币") || currency.contains("CNY"))
                        || Pattern.compile("USD|美元|美金|HKD|港币|日元|JPY|EUR|欧元|\\$|€").matcher(currency).find()) throw invalid();
                // 建立用于收集预算原文中实际出现的十进制数值的列表，按后续处理顺序逐项加入。
                var numbers=new ArrayList<BigDecimal>();var matcher=NUMBER.matcher(quote);
                // 扫描预算原文中的每个数值，形成可用于核对上下界的集合。
                while(matcher.find()){
                    // 构造当前原文中解析出的金额数值，固定当前处理阶段所需的字段。
                    var number=new BigDecimal(matcher.group());
                    // An ASCII range such as 80-120 has a separator; a standalone -120 remains negative.
                    // 处理 80-120 这类连字符区间，独立负数仍保留负号供范围校验拒绝。
                    if(number.signum()<0 && matcher.start()>0 && Character.isDigit(quote.charAt(matcher.start()-1))) number=number.negate();
                    // 保留原文实际出现的金额，禁止模型自行换算或补造数值。
                    numbers.add(number);
                }
                // 每个非空预算边界都必须与引用原文中的某个数值相等。
                if (min!=null && numbers.stream().noneMatch(n->n.compareTo(min)==0)
                        || max!=null && numbers.stream().noneMatch(n->n.compareTo(max)==0)) throw invalid();
                // 构造带原文引用的预算上下界，固定当前处理阶段所需的字段。
                budget=new GuideSlotProposal.Budget(min,max,quote);
            }
            // 取出规格和排除品牌的原始 JSON 数组，后续逐项核对字段与用户原文。
            JsonNode rawSpecs=root.get("specs"),rawBrands=root.get("excludeBrands");
            // 规格和品牌都必须是数组且各最多十项，防止任意结构或超量输出进入映射。
            if (!rawSpecs.isArray() || rawSpecs.size()>10 || !rawBrands.isArray() || rawBrands.size()>10) throw invalid();
            // 收集尚未映射到代码的规格名称、值及原文引文；names 用于拒绝重复规格名。
            List<GuideSlotProposal.Spec> specs=new ArrayList<>();Set<String> names=new HashSet<>();
            // 逐项验证规格名称、取值、引用来源及名称唯一性。
            for(var s:rawSpecs){
                // 规格对象只允许名称、取值和引用，并分别约束名称与取值长度。
                fields(s,"name","value","quote");String quote=quote(s,message),name=text(s.get("name"),64),value=text(s.get("value"),128);
                // 规格名称与值都必须出现在同一原文引文中，且规格名称不能重复。
                if (!quote.contains(name) || !quote.contains(value) || !names.add(name)) throw invalid();
                // 保存同时具有名称、取值和原文出处的规格提案。
                specs.add(new GuideSlotProposal.Spec(name,value,quote));
            }
            // 收集带原文依据的排除品牌标签，并用 values 检测品牌值是否重复。
            List<GuideSlotProposal.Term> brands=new ArrayList<>();Set<String> values=new HashSet<>();
            // 逐个解析品牌标签，拒绝空标签或重复品牌，再保存已验证的原文提案。
            for(var brand:rawBrands){var term=term(brand,message,128);if(term==null || !values.add(term.value()))throw invalid();brands.add(term);}
            // 返回通过结构与原文出处校验的完整提案，尚未赋予目录标识。
            return new GuideSlotProposal(category,budget,scenario,specs,brands);
        // JSON 解析、结构、原文出处或金额验证任一失败，都统一拒绝整份模型提案。
        }catch(Exception ex){throw invalid();}
    }
    // 解析可空的偏好词，要求词值出现在其引用原文中。
    private GuideSlotProposal.Term term(JsonNode n,String message,int limit){
        // 空节点表示未提及该偏好；有值时严格验证字段、引用和受限文本。
        if (n.isNull())return null;fields(n,"value","quote");String q=quote(n,message),value=text(n.get("value"),limit);
        // 提取值必须是所引用用户原文的字面子串，通过后才构建带出处的标签。
        if (!q.contains(value))throw invalid();return new GuideSlotProposal.Term(value,q);
    }
    // 读取引用片段，并要求该片段确实出现在本轮用户消息中。
    private String quote(JsonNode n,String message){String q=text(n.get("quote"),500);if(!message.contains(q))throw invalid();return q;}
    // 读取受长度限制的文本，拒绝空白、首尾空格和控制字符。
    private String text(JsonNode n,int max){
        // 标签值必须是 JSON 字符串；校验类型后再读取文本。
        if(n==null || !n.isTextual())throw invalid();String value=n.textValue();
        // 拒绝空白、超长、首尾空格或控制字符，返回规范且受限的标签原文。
        if(value.isBlank() || value.length()>max || !value.equals(value.trim()) || value.codePoints().anyMatch(Character::isISOControl))throw invalid();return value;
    }
    // 读取可空的 JSON 数值金额，不接受字符串形式金额。
    private BigDecimal amount(JsonNode n){if(n.isNull())return null;if(!n.isNumber())throw invalid();return n.decimalValue();}
    // 比较实际字段与许可字段集合，拒绝缺失字段和额外字段。
    private void fields(JsonNode n,String... expected){
        // 字段集合检查仅接受 JSON 对象，随后收集实际键名供精确比较。
        if(n==null || !n.isObject())throw invalid();Set<String> actual=new HashSet<>();n.fieldNames().forEachRemaining(actual::add);
        // 实际键名必须与约定集合完全相同，缺字段和额外字段都不能通过。
        if(!actual.equals(Set.of(expected)))throw invalid();
    }
    // 创建说明输入不符合当前契约的参数异常。
    private IllegalArgumentException invalid(){return new IllegalArgumentException("Guide slot proposal is invalid.");}
}
