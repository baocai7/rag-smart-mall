package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.rag.domain.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;

class GuideProposalProvenanceTests {
    static final String TOKEN="00000000-0000-0000-0000-000000000001",REV="00000000-0000-0000-0000-000000000002",STAMP="a".repeat(64);
    record Legacy(String token,String expectedRevision,GuideSlots slots,String catalogFingerprint,long promptVersionId,int promptVersion,GuideStateSnapshot appliedState) { }
    @Test void legacyModelProposalKeepsTheExactSerializedBytesRequiredByLuaCas()throws Exception{
        var json=new ObjectMapper();var old=new Legacy(TOKEN,REV,GuideSlots.empty(),STAMP,8,1,null);
        var current=new GuideProposal(TOKEN,REV,GuideSlots.empty(),STAMP,8,1,null);
        String raw=json.writeValueAsString(old);assertThat(json.writeValueAsString(current)).isEqualTo(raw).doesNotContain("proposalSource");
        var decoded=json.readValue(raw,GuideProposal.class);assertThat(decoded.source()).isEqualTo("MODEL_SLOT_EXTRACTION");assertThat(json.writeValueAsString(decoded)).isEqualTo(raw);
    }
    @Test void explicitProvenanceMustBePresentAndCannotBorrowModelMetadata()throws Exception{
        var json=new ObjectMapper();var explicit=new GuideProposal(TOKEN,REV,GuideSlots.empty(),STAMP,null,null,null,"EXPLICIT_SLOT_EDIT");
        assertThat(json.readValue(json.writeValueAsString(explicit),GuideProposal.class)).isEqualTo(explicit);assertThat(explicit.source()).isEqualTo("EXPLICIT_SLOT_EDIT");
        assertThatThrownBy(()->new GuideProposal(TOKEN,REV,GuideSlots.empty(),STAMP,null,null,null,null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new GuideProposal(TOKEN,REV,GuideSlots.empty(),STAMP,8L,1,null,"EXPLICIT_SLOT_EDIT")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new GuideProposal(TOKEN,REV,GuideSlots.empty(),STAMP,null,null,null,"UNKNOWN")).isInstanceOf(IllegalArgumentException.class);
    }
}
