package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.GuideCatalogRepository;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read-only catalog preview. Consumers must request confirmation and revalidate before use. */
@Service
public class GuideCatalogMappingService {
    private final GuideCatalogRepository repository;
    private final ObjectMapper json;
    public GuideCatalogMappingService(GuideCatalogRepository repository, ObjectMapper json) {
        this.repository = repository; this.json = json;
    }

    @Transactional(readOnly = true)
    public Result resolve(String category, List<Spec> specs, List<String> excludedBrands) {
        if (category != null && !label(category) || specs == null || excludedBrands == null
                || specs.size() > 10 || excludedBrands.size() > 10
                || specs.stream().anyMatch(s -> s == null || !label(s.name()) || !label(s.value()))
                || excludedBrands.stream().anyMatch(b -> !label(b))) {
            throw new IllegalArgumentException("Invalid catalog mapping request.");
        }
        Long categoryId = null;
        if (category != null) {
            var matches = repository.findLeafCategoryIds(category);
            if (matches.size() != 1) return rejected(matches.isEmpty() ? "UNKNOWN_CATEGORY" : "AMBIGUOUS_CATEGORY");
            categoryId = matches.getFirst();
        }
        if (categoryId == null && !specs.isEmpty()) return rejected("SPEC_REQUIRES_CATEGORY");
        Map<String, String> mappedSpecs = new LinkedHashMap<>();
        for (var spec : specs) {
            var matches = repository.findSkuAttributes(categoryId, spec.name());
            if (matches.size() != 1) return rejected(matches.isEmpty() ? "UNKNOWN_SPEC" : "AMBIGUOUS_SPEC");
            var attribute = matches.getFirst();
            if (!attribute.code().matches("[A-Za-z0-9_-]{1,64}")) return rejected("INVALID_CATALOG_DEFINITION");
            // Free text/numeric/boolean interpretations require a separate, explicit normalization contract.
            if (!"OPTION".equals(attribute.valueType())) return rejected("UNCONTROLLED_SPEC");
            try {
                if (attribute.optionJson() == null || attribute.optionJson().length() > 32000) return rejected("INVALID_CATALOG_DEFINITION");
                var options = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(attribute.optionJson());
                if (!options.isArray() || options.isEmpty() || options.size() > 200) return rejected("INVALID_CATALOG_DEFINITION");
                var unique = new java.util.HashSet<String>();
                for (var option : options) {
                    if (!option.isTextual() || !label(option.textValue()) || !unique.add(option.textValue())) return rejected("INVALID_CATALOG_DEFINITION");
                }
                if (!unique.contains(spec.value())) return rejected("UNKNOWN_SPEC_VALUE");
            } catch (java.io.IOException ex) { return rejected("INVALID_CATALOG_DEFINITION"); }
            // Name and code aliases may resolve to the same axis. Never silently overwrite either proposal.
            if (mappedSpecs.putIfAbsent(attribute.code(), spec.value()) != null) return rejected("CONFLICTING_SPEC");
        }
        var brands = new java.util.ArrayList<String>();
        for (var brand : excludedBrands) {
            var matches = repository.findBrandNames(brand);
            if (matches.size() != 1) return rejected(matches.isEmpty() ? "UNKNOWN_BRAND" : "AMBIGUOUS_BRAND");
            if (brands.contains(matches.getFirst())) return rejected("CONFLICTING_BRAND");
            brands.add(matches.getFirst());
        }
        return new Result("MAPPED", null, categoryId == null ? null : categoryId.toString(), Map.copyOf(mappedSpecs), List.copyOf(brands));
    }

    /** Resolve explicit delta labels against the confirmed category when this message omits it. */
    @Transactional(readOnly=true)
    public Result resolveIncrement(String confirmedCategoryId,String explicitCategory,List<Spec> specs,List<String> excludedBrands){
        String category=explicitCategory;
        if(category==null && confirmedCategoryId!=null){
            long id;
            try{id=Long.parseLong(confirmedCategoryId);if(id<=0)throw new NumberFormatException();}
            catch(NumberFormatException ex){throw new IllegalArgumentException("Invalid confirmed category.");}
            var names=repository.findCategoryNames(id);
            if(names.size()!=1)return rejected("UNKNOWN_CATEGORY");
            category=names.getFirst();
        }
        var result=resolve(category,specs,excludedBrands);
        if(explicitCategory==null && !java.util.Objects.equals(confirmedCategoryId,result.categoryId()) && "MAPPED".equals(result.outcome()))
            return rejected("AMBIGUOUS_CATEGORY");
        return result;
    }

    /** Only resolves an axis reference; removal still requires membership in the confirmed specification map. */
    @Transactional(readOnly=true)
    public SpecificationReference resolveSpecificationReference(String categoryId,String label){
        if(categoryId==null || !categoryId.matches("[1-9][0-9]{0,18}") || !label(label))return new SpecificationReference("UNKNOWN_SPEC",null);
        var attributes=repository.findSkuAttributes(Long.parseLong(categoryId),label);
        if(attributes.size()!=1)return new SpecificationReference(attributes.isEmpty()?"UNKNOWN_SPEC":"AMBIGUOUS_SPEC",null);
        String code=attributes.getFirst().code();
        if(!code.matches("[A-Za-z0-9_-]{1,64}"))return new SpecificationReference("INVALID_CATALOG_DEFINITION",null);
        return new SpecificationReference(null,code);
    }
    public record SpecificationReference(String reason,String code) { }

    private static boolean label(String value) {
        return value != null && !value.isBlank() && value.length() <= 128 && value.equals(value.trim())
                && value.codePoints().noneMatch(Character::isISOControl);
    }
    private Result rejected(String reason) { return new Result("REJECTED", reason, null, Map.of(), List.of()); }
    public record Spec(String name, String value) { }
    public record Result(String outcome, String reason, String categoryId, Map<String, String> specs, List<String> excludeBrands) { }
}
