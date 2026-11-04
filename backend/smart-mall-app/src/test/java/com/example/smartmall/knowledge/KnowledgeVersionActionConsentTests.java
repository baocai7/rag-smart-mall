package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent;
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.Operation;
import com.example.smartmall.shared.error.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

class KnowledgeVersionActionConsentTests {
    @ParameterizedTest @EnumSource(Operation.class)
    void explicitConsentBindsExactActionTargetAndSourceVersion(Operation op){
        var value=consent(op,op==Operation.ROLLBACK?"Synthetic rollback":null);value.requireMatches(2,4,op);
        assertThat(value.confirmationSha256()).matches("[0-9a-f]{64}");
        invalid(()->value.requireMatches(3,4,op));invalid(()->value.requireMatches(2,5,op));
        invalid(()->value.requireMatches(2,4,op==Operation.DISABLE?Operation.PUBLISH:Operation.DISABLE));
    }
    @Test void normalizedUnicodeReasonHasStableUtf8AuditHash()throws Exception {
        var value=consent(Operation.ROLLBACK,"  合成回滚原因\r\n核对旧版本😀  ");assertThat(value.reason()).isEqualTo("合成回滚原因\n核对旧版本😀");
        assertThat(value.reasonSha256()).isEqualTo(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(value.reason().getBytes(java.nio.charset.StandardCharsets.UTF_8))));
    }
    static Stream<String> invalidReasons(){return Stream.of(null,"","  ","\u00a0","bad\u0000reason","bad\rreason","bad\treason","x".repeat(501));}
    @ParameterizedTest(name="invalid-reason[{index}]") @MethodSource("invalidReasons")
    void invalidReasonCannotBecomeAuditableConsent(String reason){invalid(()->consent(Operation.ROLLBACK,reason));}
    @Test void unicodeCodePointBoundaryIsBoundedWithoutSplittingCharacters(){assertThat(consent(Operation.ROLLBACK,"😀".repeat(500)).reason().codePointCount(0,1000)).isEqualTo(500);invalid(()->consent(Operation.ROLLBACK,"😀".repeat(501)));}
    @ParameterizedTest @ValueSource(strings={"PUBLISH","DISABLE"})
    void otherActionsCannotSilentlyDiscardReason(String action){invalid(()->consent(Operation.valueOf(action),"unexpected reason"));}
    @Test void missingOrForgedConfirmationIsRejected(){
        for(String text:new String[]{null,"","PUBLISH_KNOWLEDGE_VERSION:3:4","PUBLISH_KNOWLEDGE_VERSION:2:5","ROLLBACK_KNOWLEDGE_VERSION:2:4"," PUBLISH_KNOWLEDGE_VERSION:2:4"})invalid(()->new KnowledgeVersionActionConsent(2,4,Operation.PUBLISH,text,null));
    }
    KnowledgeVersionActionConsent consent(Operation op,String reason){return new KnowledgeVersionActionConsent(2,4,op,op.text(2,4),reason);}
    void invalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable work){assertThatThrownBy(work).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));}
}
