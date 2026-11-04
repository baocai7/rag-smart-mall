package com.example.smartmall.knowledge.domain;

import com.example.smartmall.shared.error.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.HexFormat;

/** Binds explicit action confirmation to its target and optimistic source version. */
public record KnowledgeVersionActionConsent(long versionId,int expectedSourceVersion,Operation operation,String confirmation,String reason) {
    public enum Operation { PUBLISH,ROLLBACK,DISABLE;
        public String text(long id,int sourceVersion){return name()+"_KNOWLEDGE_VERSION:"+id+":"+sourceVersion;}
    }
    public KnowledgeVersionActionConsent {
        if(versionId<=0||expectedSourceVersion<0||expectedSourceVersion==Integer.MAX_VALUE||operation==null
                ||!operation.text(versionId,expectedSourceVersion).equals(confirmation))throw invalid();
        if(operation==Operation.ROLLBACK){
            if(reason==null)throw invalid();
            reason=reason.replace("\r\n","\n").strip();
            if(reason.isEmpty()||reason.codePoints().allMatch(c->Character.isWhitespace(c)||Character.isSpaceChar(c))
                    ||reason.codePointCount(0,reason.length())>500||reason.codePoints().anyMatch(c->Character.isISOControl(c)&&c!='\n'))throw invalid();
        }else if(reason!=null)throw invalid();
    }
    public void requireMatches(long id,int sourceVersion,Operation action){if(versionId!=id||expectedSourceVersion!=sourceVersion||operation!=action)throw invalid();}
    public String confirmationSha256(){return hash(confirmation);}
    public String reasonSha256(){return reason==null?null:hash(reason);}
    private static String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException failure){throw new IllegalStateException("SHA-256 unavailable",failure);}}
    private static ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Use the exact action confirmation for this version and source version; rollback requires a reason of 1 to 500 characters.");}
}
