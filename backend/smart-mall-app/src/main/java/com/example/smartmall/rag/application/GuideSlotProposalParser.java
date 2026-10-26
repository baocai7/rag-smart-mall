package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.GuideSlotProposal;
import com.example.smartmall.rag.domain.GuideSlots;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Literal provenance and structural validation, not a semantic entailment or catalog-mapping oracle. */
@Component
public class GuideSlotProposalParser {
    private static final Pattern NUMBER=Pattern.compile("(?<![0-9.−])[+-]?[0-9]+(?:\\.[0-9]{1,2})?(?![0-9.])");
    private final ObjectReader reader;
    public GuideSlotProposalParser(ObjectMapper mapper){
        reader=mapper.reader().with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .with(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }
    public GuideSlotProposal parse(String output,String message){
        if (output==null || output.length()>12000 || message==null || message.isBlank() || message.length()>2000) throw invalid();
        try {
            JsonNode root=reader.readTree(output);
            fields(root,"category","budget","scenario","specs","excludeBrands");
            var category=term(root.get("category"),message,128);
            var scenario=term(root.get("scenario"),message,200);
            GuideSlotProposal.Budget budget=null;
            JsonNode b=root.get("budget");
            if (!b.isNull()) {
                fields(b,"min","max","quote");String quote=quote(b,message);
                BigDecimal min=amount(b.get("min")),max=amount(b.get("max"));
                if (min==null && max==null) throw invalid();
                new GuideSlots(null,min,max,null,null,null,false); // shared money range/precision bound
                String currency=quote.toUpperCase(Locale.ROOT);
                if (!(currency.contains("元") || currency.contains("人民币") || currency.contains("CNY"))
                        || Pattern.compile("USD|美元|美金|HKD|港币|日元|JPY|EUR|欧元|\\$|€").matcher(currency).find()) throw invalid();
                var numbers=new ArrayList<BigDecimal>();var matcher=NUMBER.matcher(quote);
                while(matcher.find()){
                    var number=new BigDecimal(matcher.group());
                    // An ASCII range such as 80-120 has a separator; a standalone -120 remains negative.
                    if(number.signum()<0 && matcher.start()>0 && Character.isDigit(quote.charAt(matcher.start()-1))) number=number.negate();
                    numbers.add(number);
                }
                if (min!=null && numbers.stream().noneMatch(n->n.compareTo(min)==0)
                        || max!=null && numbers.stream().noneMatch(n->n.compareTo(max)==0)) throw invalid();
                budget=new GuideSlotProposal.Budget(min,max,quote);
            }
            JsonNode rawSpecs=root.get("specs"),rawBrands=root.get("excludeBrands");
            if (!rawSpecs.isArray() || rawSpecs.size()>10 || !rawBrands.isArray() || rawBrands.size()>10) throw invalid();
            List<GuideSlotProposal.Spec> specs=new ArrayList<>();Set<String> names=new HashSet<>();
            for(var s:rawSpecs){
                fields(s,"name","value","quote");String quote=quote(s,message),name=text(s.get("name"),64),value=text(s.get("value"),128);
                if (!quote.contains(name) || !quote.contains(value) || !names.add(name)) throw invalid();
                specs.add(new GuideSlotProposal.Spec(name,value,quote));
            }
            List<GuideSlotProposal.Term> brands=new ArrayList<>();Set<String> values=new HashSet<>();
            for(var brand:rawBrands){var term=term(brand,message,128);if(term==null || !values.add(term.value()))throw invalid();brands.add(term);}
            return new GuideSlotProposal(category,budget,scenario,specs,brands);
        }catch(Exception ex){throw invalid();}
    }
    private GuideSlotProposal.Term term(JsonNode n,String message,int limit){
        if (n.isNull())return null;fields(n,"value","quote");String q=quote(n,message),value=text(n.get("value"),limit);
        if (!q.contains(value))throw invalid();return new GuideSlotProposal.Term(value,q);
    }
    private String quote(JsonNode n,String message){String q=text(n.get("quote"),500);if(!message.contains(q))throw invalid();return q;}
    private String text(JsonNode n,int max){
        if(n==null || !n.isTextual())throw invalid();String value=n.textValue();
        if(value.isBlank() || value.length()>max || !value.equals(value.trim()) || value.codePoints().anyMatch(Character::isISOControl))throw invalid();return value;
    }
    private BigDecimal amount(JsonNode n){if(n.isNull())return null;if(!n.isNumber())throw invalid();return n.decimalValue();}
    private void fields(JsonNode n,String... expected){
        if(n==null || !n.isObject())throw invalid();Set<String> actual=new HashSet<>();n.fieldNames().forEachRemaining(actual::add);
        if(!actual.equals(Set.of(expected)))throw invalid();
    }
    private IllegalArgumentException invalid(){return new IllegalArgumentException("Guide slot proposal is invalid.");}
}
