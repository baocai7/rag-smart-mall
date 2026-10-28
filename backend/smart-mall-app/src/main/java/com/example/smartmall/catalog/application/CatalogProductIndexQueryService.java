package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.BrandRepository;
import com.example.smartmall.catalog.domain.CategoryDefinition;
import com.example.smartmall.catalog.domain.CategoryRepository;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.catalog.domain.ProductIndexAttributeRepository;
import com.example.smartmall.catalog.domain.ProductProjectionStateRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Short consistent catalog read; callers invoke Embedding only after this transaction ends. */
@Service
public class CatalogProductIndexQueryService {
    private final ProductAdministrationRepository products;
    private final CategoryRepository categories;
    private final BrandRepository brands;
    private final ProductIndexAttributeRepository attributes;
    private final ProductProjectionStateRepository states;

    public CatalogProductIndexQueryService(ProductAdministrationRepository products, CategoryRepository categories,
            BrandRepository brands, ProductIndexAttributeRepository attributes, ProductProjectionStateRepository states) {
        this.products = products;
        this.categories = categories;
        this.brands = brands;
        this.attributes = attributes;
        this.states = states;
    }

    @Transactional(readOnly=true)
    public java.util.List<Long> scanProductIds(long afterId,int limit){
        if(afterId<0 || limit<1 || limit>21)throw new IllegalArgumentException("Invalid catalog rebuild page.");
        return java.util.List.copyOf(states.scanAfter(afterId,limit));
    }
    @Transactional(readOnly=true)
    public Optional<Long> projectionVersion(long productId){
        if(productId<=0)throw new IllegalArgumentException("Invalid projection identity.");
        return states.find(productId).map(ProductProjectionStateRepository.State::version);
    }

    /** Current version/eligibility requirements in one bounded consistent catalog read. */
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ,timeout=5)
    public java.util.List<PublicationRequirement> publicationRequirements(long afterId,int limit){
        if(afterId<0||limit<1||limit>20)throw new IllegalArgumentException("Invalid publication catalog page.");
        return states.scanAfter(afterId,limit).stream().map(id->{
            var value=snapshot(id).orElseThrow(()->new IllegalStateException("Catalog row disappeared during publication read."));
            return new PublicationRequirement(id,value.version(),value.product().isPresent());
        }).toList();
    }
    public record PublicationRequirement(long productId,long version,boolean indexable) { }

    @Transactional(readOnly=true)
    public ProjectionCounts projectionCounts(){var counts=states.counts();return new ProjectionCounts(counts.products(),counts.onSaleProducts());}
    public record ProjectionCounts(long products,long potentiallySearchableProducts) { }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<CatalogProductProjectionSnapshot> snapshot(long productId) {
        if (productId <= 0) { throw new IllegalArgumentException("productId must be positive."); }
        return states.find(productId).map(state -> new CatalogProductProjectionSnapshot(state.id(), state.version(),
                "ON_SALE".equals(state.status()) && !state.deleted() ? findIndexable(productId) : Optional.empty()));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<CatalogProductIndexView> findIndexable(long productId) {
        if (productId <= 0) {
            throw new IllegalArgumentException("productId must be positive.");
        }
        var product = products.findDetail(productId).orElse(null);
        if (product == null || !"ON_SALE".equals(product.status())) {
            return Optional.empty();
        }
        Map<Long, CategoryDefinition> enabled = categories.findEnabled().stream()
                .collect(Collectors.toMap(CategoryDefinition::id, Function.identity()));
        var path = new ArrayList<String>();
        var visited = new HashSet<Long>();
        Long categoryId = product.categoryId();
        while (categoryId != null) {
            CategoryDefinition category = enabled.get(categoryId);
            if (category == null || !visited.add(categoryId)) {
                return Optional.empty();
            }
            path.add(Long.toString(categoryId));
            categoryId = category.parentId();
        }
        Collections.reverse(path);
        var skus = product.skus().stream().filter(sku -> sku.onSale())
                .map(sku -> new CatalogProductIndexView.Sku(sku.id(), sku.code(), sku.price(), sku.specs(),
                        sku.stockHint())).toList();
        if (skus.isEmpty()) {
            return Optional.empty();
        }
        var brand = product.brandId() == null ? null : brands.findManagedById(product.brandId())
                .filter(value -> value.enabled()).orElse(null);
        return Optional.of(new CatalogProductIndexView(product.id(), product.productNo(), product.title(),
                product.subtitle(), brand == null ? null : brand.id(), brand == null ? "" : brand.name(),
                product.categoryId(), path, product.sellingPoints(), product.description(),
                attributes.findEnabled(productId).stream().map(attribute -> new CatalogProductIndexView.Attribute(
                        attribute.code(), attribute.name(), attribute.value())).toList(),
                skus, product.status(), product.mysqlVersion(), product.updatedAt()));
    }
}
