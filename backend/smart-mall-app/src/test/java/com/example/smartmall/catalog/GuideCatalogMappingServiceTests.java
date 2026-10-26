package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.catalog.application.GuideCatalogMappingService;
import com.example.smartmall.catalog.domain.GuideCatalogRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class GuideCatalogMappingServiceTests {
    final GuideCatalogRepository repository = mock(GuideCatalogRepository.class);
    final GuideCatalogMappingService service = new GuideCatalogMappingService(repository, new ObjectMapper());
    final GuideCatalogMappingService.Spec black = new GuideCatalogMappingService.Spec("颜色", "黑色");
    void category() { when(repository.findLeafCategoryIds("耳机")).thenReturn(List.of(7L)); }
    void color() { when(repository.findSkuAttributes(7, "颜色")).thenReturn(List.of(new GuideCatalogRepository.Attribute("color", "OPTION", "[\"黑色\",\"白色\"]"))); }

    @Test void mapsOnlyExactDefinitionsToCodesAndCurrentBrandNames() {
        category(); color(); when(repository.findBrandNames("品牌A")).thenReturn(List.of("品牌A"));
        var result = service.resolve("耳机", List.of(black), List.of("品牌A"));
        assertThat(result.outcome()).isEqualTo("MAPPED"); assertThat(result.categoryId()).isEqualTo("7");
        assertThat(result.specs()).containsExactlyEntriesOf(java.util.Map.of("color", "黑色"));
        assertThat(result.excludeBrands()).containsExactly("品牌A");
    }
    @Test void categoryMissingOrAmbiguousNeverChoosesFirst() {
        assertThat(service.resolve("耳机", List.of(), List.of()).reason()).isEqualTo("UNKNOWN_CATEGORY");
        when(repository.findLeafCategoryIds("耳机")).thenReturn(List.of(7L, 8L));
        assertThat(service.resolve("耳机", List.of(), List.of()).reason()).isEqualTo("AMBIGUOUS_CATEGORY");
        assertThat(service.resolve(null, List.of(black), List.of()).reason()).isEqualTo("SPEC_REQUIRES_CATEGORY");
    }
    @Test void unknownAmbiguousOrUncontrolledSpecsRejectWholePreview() {
        category();
        assertThat(service.resolve("耳机", List.of(black), List.of()).reason()).isEqualTo("UNKNOWN_SPEC");
        var attribute = new GuideCatalogRepository.Attribute("color", "OPTION", "[\"黑色\"]");
        when(repository.findSkuAttributes(7, "颜色")).thenReturn(List.of(attribute, attribute));
        assertThat(service.resolve("耳机", List.of(black), List.of()).reason()).isEqualTo("AMBIGUOUS_SPEC");
        when(repository.findSkuAttributes(7, "颜色")).thenReturn(List.of(new GuideCatalogRepository.Attribute("color", "TEXT", null)));
        assertThat(service.resolve("耳机", List.of(black), List.of()).reason()).isEqualTo("UNCONTROLLED_SPEC");
    }
    @Test void malformedOptionsAndInventedValuesAreRejected() {
        category();
        for (var options : List.of("{}", "null", "[]", "[1]", "[\"黑色\",\"黑色\"]", "[\"黑色\"] {}", "broken")) {
            when(repository.findSkuAttributes(7, "颜色")).thenReturn(List.of(new GuideCatalogRepository.Attribute("color", "OPTION", options)));
            assertThat(service.resolve("耳机", List.of(black), List.of()).reason()).as(options).isEqualTo("INVALID_CATALOG_DEFINITION");
        }
        when(repository.findSkuAttributes(7, "颜色")).thenReturn(List.of(new GuideCatalogRepository.Attribute("color", "OPTION", "[\"白色\"]")));
        assertThat(service.resolve("耳机", List.of(black), List.of()).reason()).isEqualTo("UNKNOWN_SPEC_VALUE");
    }
    @Test void duplicateAxisAliasesAndAmbiguousBrandsCannotSilentlyOverwrite() {
        category(); color();
        when(repository.findSkuAttributes(7, "color")).thenReturn(List.of(new GuideCatalogRepository.Attribute("color", "OPTION", "[\"白色\"]")));
        assertThat(service.resolve("耳机", List.of(black, new GuideCatalogMappingService.Spec("color", "白色")), List.of()).reason()).isEqualTo("CONFLICTING_SPEC");
        assertThat(service.resolve("耳机", List.of(), List.of("品牌A")).reason()).isEqualTo("UNKNOWN_BRAND");
        when(repository.findBrandNames("品牌A")).thenReturn(List.of("品牌A", "品牌A"));
        assertThat(service.resolve("耳机", List.of(), List.of("品牌A")).reason()).isEqualTo("AMBIGUOUS_BRAND");
    }
    @Test void incrementCanResolveSpecNamesAgainstConfirmedCategoryWithoutModelInventedIds(){
        category();color();when(repository.findCategoryNames(7)).thenReturn(List.of("耳机"));
        assertThat(service.resolveIncrement("7",null,List.of(black),List.of()).specs()).containsEntry("color","黑色");
        assertThat(service.resolveIncrement("8",null,List.of(black),List.of()).reason()).isEqualTo("UNKNOWN_CATEGORY");
        when(repository.findLeafCategoryIds("耳机")).thenReturn(List.of(9L));
        assertThat(service.resolveIncrement("7",null,List.of(),List.of()).reason()).isEqualTo("AMBIGUOUS_CATEGORY");
    }
    @Test void invalidRequestsAreRejectedBeforeDatabaseAccess() {
        assertThatThrownBy(() -> service.resolve(" 耳机", List.of(), List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.resolve(null, java.util.Collections.nCopies(11, black), List.of())).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(repository);
    }
    @Test void specificationRemovalReferencesRequireOneExactValidAxisWithoutInventingAValue(){
        assertThat(service.resolveSpecificationReference("7","颜色").reason()).isEqualTo("UNKNOWN_SPEC");color();
        assertThat(service.resolveSpecificationReference("7","颜色").code()).isEqualTo("color");
        var a=new GuideCatalogRepository.Attribute("color","OPTION","[]");when(repository.findSkuAttributes(7,"颜色")).thenReturn(List.of(a,a));
        assertThat(service.resolveSpecificationReference("7","颜色").reason()).isEqualTo("AMBIGUOUS_SPEC");
        when(repository.findSkuAttributes(7,"颜色")).thenReturn(List.of(new GuideCatalogRepository.Attribute("bad code","OPTION","[]")));
        assertThat(service.resolveSpecificationReference("7","颜色").reason()).isEqualTo("INVALID_CATALOG_DEFINITION");
    }
}
