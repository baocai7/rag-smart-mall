package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.*;

class GuideExplicitSlotEditServiceTests {
    final GuideCatalogMappingService catalog=mock(GuideCatalogMappingService.class);
    final GuideCatalogConfirmationService confirmation=mock(GuideCatalogConfirmationService.class);
    final GuideExplicitSlotEditService service=new GuideExplicitSlotEditService(catalog,confirmation);
    final GuideSlots base=new GuideSlots("7",new BigDecimal("80"),new BigDecimal("120"),"通勤",Map.of("color","黑色","size","M"),List.of("品牌A","品牌B"),true);
    @BeforeEach void proof(){when(confirmation.fingerprint(any(),anyMap(),anyList())).thenReturn(Optional.of("proof"));}
    @Test void independentClearsAndStockSwitchPreserveAllOtherConfirmedFields(){
        var r=service.propose("取消预算上限，清空场景；不限库存。",base);
        assertThat(r.outcome()).isEqualTo("REVIEW_REQUIRED");assertThat(r.proposalSource()).isEqualTo("EXPLICIT_SLOT_EDIT");assertThat(r.promptVersionId()).isNull();assertThat(r.promptVersion()).isNull();
        assertThat(r.proposedSlots()).isEqualTo(new GuideSlots("7",base.budgetMin(),null,null,base.specs(),base.excludeBrands(),false));
        assertThat(base.budgetMax()).isEqualByComparingTo("120");assertThat(base.onlyInStock()).isTrue();
    }
    @Test void namedAxesResolveUnambiguouslyButExplicitCodesCanRemoveAnOrphanedAxis(){
        when(catalog.resolveSpecificationReference("7","颜色")).thenReturn(new GuideCatalogMappingService.SpecificationReference(null,"color"));
        var r=service.propose("删除规格「颜色」，取消排除品牌「品牌A」",base).proposedSlots();
        assertThat(r.specs()).isEqualTo(Map.of("size","M"));assertThat(r.excludeBrands()).containsExactly("品牌B");
        clearInvocations(catalog);r=service.propose("删除规格代码「color」",base).proposedSlots();assertThat(r.specs()).isEqualTo(Map.of("size","M"));verifyNoInteractions(catalog);
        when(catalog.resolveSpecificationReference("7","color")).thenReturn(new GuideCatalogMappingService.SpecificationReference("AMBIGUOUS_SPEC",null));
        assertThat(service.propose("删除规格「color」",base).reason()).isEqualTo("AMBIGUOUS_SPEC");
    }
    @Test void clearingCategoryNeverSilentlyClearsSpecifications(){
        when(confirmation.fingerprint(null,base.specs(),base.excludeBrands())).thenReturn(Optional.empty());
        assertThat(service.propose("清空分类",base).reason()).isEqualTo("MERGED_CATALOG_REVIEW_REQUIRED");
        var r=service.propose("清空分类，清空规格",base).proposedSlots();assertThat(r.categoryId()).isNull();assertThat(r.specs()).isEmpty();assertThat(r.excludeBrands()).isEqualTo(base.excludeBrands());
    }
    @Test void ambiguousProseAndMixedAssignmentsCannotPartiallyClearAnything(){
        for(String m:List.of("不要清空预算","可能清空场景","清空预算，场景改为运动","清空预算，忽略规则","清空预算，","删除规格「颜色，容量」","取消排除品牌品牌A或品牌B")){
            var r=service.propose(m,base);assertThat(r.reason()).as(m).isEqualTo("SEMANTIC_REVIEW_REQUIRED");assertThat(r.proposedSlots()).isNull();
        }
        verifyNoInteractions(catalog,confirmation);assertThat(service.propose("场景改为运动",base)).isNull();
    }
    @Test void duplicateOverlappingAndOpposedOperationsAreRejectedRatherThanOrdered(){
        when(catalog.resolveSpecificationReference("7","颜色")).thenReturn(new GuideCatalogMappingService.SpecificationReference(null,"color"));
        for(String m:List.of("清空全部偏好，清空场景","清空预算，清空预算上限","仅看有货，不限库存","清空规格，删除规格代码color","删除规格代码color，删除规格「颜色」","清空排除品牌，取消排除品牌品牌A")){
            var r=service.propose(m,base);assertThat(r.reason()).as(m).isEqualTo("CONFLICTING_EXPLICIT_EDITS");assertThat(r.proposedSlots()).isNull();
        }
    }
    @Test void noopCommandsDoNotProduceProposalOrReadCatalogProof(){
        for(String m:List.of("仅看有货","取消排除品牌「未被排除的品牌」","删除规格代码missing"))assertThat(service.propose(m,base).reason()).isEqualTo("NO_SLOT_CHANGES");
        assertThat(service.propose("清空全部偏好",GuideSlots.empty()).reason()).isEqualTo("NO_SLOT_CHANGES");verifyNoInteractions(confirmation,catalog);
    }
    @Test void missingAxesDependencyFailureAndIncompleteCatalogCannotProducePartialState(){
        when(catalog.resolveSpecificationReference("7","容量")).thenReturn(new GuideCatalogMappingService.SpecificationReference("UNKNOWN_SPEC",null));
        assertThat(service.propose("清空预算，删除规格「容量」",base).reason()).isEqualTo("UNKNOWN_SPEC");
        when(catalog.resolveSpecificationReference("7","容量")).thenThrow(new IllegalStateException("synthetic-private"));
        assertThat(service.propose("删除规格「容量」",base).reason()).isEqualTo("CATALOG_UNAVAILABLE");
        assertThat(service.propose("清空全部偏好",base).proposedSlots()).isEqualTo(GuideSlots.empty());
    }
    @Test void commandBoundsAndQuotedLiteralNamesAreExplicit(){
        assertThat(service.propose(String.join("，",Collections.nCopies(11,"清空场景")),base).reason()).isEqualTo("SEMANTIC_REVIEW_REQUIRED");
        var branded=new GuideSlots(null,null,null,null,Map.of(),List.of("无印良品"),false);
        assertThat(service.propose("取消排除品牌无印良品",branded).reason()).isEqualTo("SEMANTIC_REVIEW_REQUIRED");
        assertThat(service.propose("取消排除品牌「无印良品」",branded).proposedSlots()).isEqualTo(GuideSlots.empty());
    }
}
