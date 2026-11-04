package com.example.smartmall.test;

import java.util.*;

/** Explicit confirmation payloads for existing synthetic knowledge action journeys. */
public final class KnowledgeActionPayloads {
    private KnowledgeActionPayloads(){}
    public static Map<String,Object> body(long versionId,String action,int sourceVersion){return body(Long.toString(versionId),action,sourceVersion);}
    public static Map<String,Object> body(String versionId,String action,int sourceVersion){
        var result=new LinkedHashMap<String,Object>();result.put("expectedSourceVersion",sourceVersion);
        result.put("confirmation",action.toUpperCase(Locale.ROOT)+"_KNOWLEDGE_VERSION:"+versionId+":"+sourceVersion);
        if(action.equals("rollback"))result.put("reason","Synthetic verified rollback");return result;
    }
}
