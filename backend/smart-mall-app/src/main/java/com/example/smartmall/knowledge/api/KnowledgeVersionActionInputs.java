package com.example.smartmall.knowledge.api;

import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent;
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.Operation;
import com.example.smartmall.shared.error.*;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import java.io.IOException;
import java.util.*;

final class KnowledgeVersionActionInputs {
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class).with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private KnowledgeVersionActionInputs(){}
    static KnowledgeVersionActionConsent parse(String id,String body,Operation operation){
        try{
            if(id==null||!id.matches("[1-9][0-9]{0,18}")||body==null||body.length()>8192)throw invalid();
            long versionId=Long.parseLong(id);JsonNode value=JSON.readTree(body);
            Set<String> fields=operation==Operation.ROLLBACK?Set.of("expectedSourceVersion","confirmation","reason"):Set.of("expectedSourceVersion","confirmation");
            if(value==null||!value.isObject()||value.size()!=fields.size())throw invalid();
            var actual=new HashSet<String>();value.fieldNames().forEachRemaining(actual::add);if(!actual.equals(fields))throw invalid();
            var number=value.path("expectedSourceVersion");if(!number.isIntegralNumber()||!number.canConvertToInt()||!value.path("confirmation").isTextual())throw invalid();
            if(operation==Operation.ROLLBACK&&!value.path("reason").isTextual())throw invalid();
            return new KnowledgeVersionActionConsent(versionId,number.intValue(),operation,value.path("confirmation").textValue(),operation==Operation.ROLLBACK?value.path("reason").textValue():null);
        }catch(IOException|NumberFormatException failure){throw invalid();}
    }
    private static ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Use canonical IDs and the exact documented action confirmation payload.");}
}
