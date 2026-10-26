package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.catalog.domain.GuideCatalogRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;

class GuideCatalogConfirmationServiceTests {
    final GuideCatalogRepository repository=mock(GuideCatalogRepository.class);
    final GuideCatalogConfirmationService service=new GuideCatalogConfirmationService(repository,
            new GuideCatalogMappingService(repository,new ObjectMapper()),new ObjectMapper());
    void valid() {
        when(repository.findCategoryNames(7)).thenReturn(List.of("耳机"));
        when(repository.findLeafCategoryIds("耳机")).thenReturn(List.of(7L));
        when(repository.findSkuAttributes(7,"color")).thenReturn(List.of(new GuideCatalogRepository.Attribute("color","OPTION","[\"黑色\"]")));
        when(repository.findBrandNames("品牌A")).thenReturn(List.of("品牌A"));
        when(repository.findBrandIds("品牌A")).thenReturn(List.of(8L));
    }
    Optional<String> stamp() { return service.fingerprint("7",Map.of("color","黑色"),List.of("品牌A")); }
    @Test void bindsCanonicalDefinitionsAndBrandIdentity() {
        valid();var first=stamp().orElseThrow();assertThat(first).matches("[0-9a-f]{64}");assertThat(stamp()).contains(first);
        when(repository.findBrandIds("品牌A")).thenReturn(List.of(9L));assertThat(stamp().orElseThrow()).isNotEqualTo(first);
    }
    @Test void changedOptionsInvalidateProofEvenIfSelectedValueRemainsValid() {
        valid();var first=stamp().orElseThrow();
        when(repository.findSkuAttributes(7,"color")).thenReturn(List.of(new GuideCatalogRepository.Attribute("color","OPTION","[\"黑色\",\"白色\"]")));
        assertThat(stamp().orElseThrow()).isNotEqualTo(first);
    }
    @Test void disabledAmbiguousOrNonCanonicalDefinitionsHaveNoProof() {
        valid();when(repository.findLeafCategoryIds("耳机")).thenReturn(List.of(7L,9L));assertThat(stamp()).isEmpty();
        when(repository.findCategoryNames(7)).thenReturn(List.of());assertThat(stamp()).isEmpty();
    }
    @Test void emptyCatalogSlotsCanStillConfirmExplicitBudgetOrScenario() {
        assertThat(service.fingerprint(null,Map.of(),List.of())).isPresent();verifyNoInteractions(repository);
    }
}
