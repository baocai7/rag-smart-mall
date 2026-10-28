package com.example.smartmall.search.application;

import com.example.smartmall.catalog.application.CatalogProductIndexView;
import com.example.smartmall.embedding.domain.EmbeddingClient;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.search.domain.ProductIndexDocument;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Converts the catalog's stable read DTO into the public product search document. */
@Component
public final class ProductIndexAssembler {

    private final EmbeddingClient embeddingClient;

    public ProductIndexAssembler(EmbeddingClient embeddingClient) {
        this.embeddingClient = Objects.requireNonNull(embeddingClient, "embeddingClient must not be null");
    }

    public ProductIndexDocument assemble(CatalogProductIndexView product, int expectedDimensions) {
        Objects.requireNonNull(product, "product must not be null");
        if (expectedDimensions < 1) {
            throw new IllegalArgumentException("expectedDimensions must be positive.");
        }
        if (!"ON_SALE".equals(product.status())) {
            throw new IllegalArgumentException("Only ON_SALE products can be indexed.");
        }
        if (product.skus().isEmpty()) {
            throw new IllegalArgumentException("An indexed product requires at least one SKU.");
        }

        String embeddingText = List.of(product.title(), product.subtitle(),
                String.join(" ", product.sellingPoints()), product.description()).stream()
                .filter(Objects::nonNull).map(String::trim).filter(value -> !value.isBlank())
                .collect(Collectors.joining("\n"));
        List<EmbeddingVector> vectors = embeddingClient.embed(List.of(embeddingText));
        if (vectors == null || vectors.size() != 1 || vectors.getFirst() == null || vectors.getFirst().index() != 0
                || vectors.getFirst().values().size() != expectedDimensions) {
            throw new IllegalStateException("Product embedding batch does not match the index contract.");
        }

        return assembleWithVector(product,expectedDimensions,vectors.getFirst().values());
    }

    /** Reuses an already verified same-contract vector; this method cannot call the model. */
    public ProductIndexDocument assembleWithVector(CatalogProductIndexView product,int expectedDimensions,List<Double> values){
        Objects.requireNonNull(product,"product must not be null");
        if(expectedDimensions<1||values==null||values.size()!=expectedDimensions||!"ON_SALE".equals(product.status())||product.skus().isEmpty())
            throw new IllegalArgumentException("Product/vector copy does not match its contract.");
        List<CatalogProductIndexView.Sku> skus = product.skus().stream()
                .sorted(Comparator.comparingLong(CatalogProductIndexView.Sku::id)).toList();
        BigDecimal priceMin = skus.stream().map(CatalogProductIndexView.Sku::price)
                .min(Comparator.naturalOrder()).orElseThrow();
        BigDecimal priceMax = skus.stream().map(CatalogProductIndexView.Sku::price)
                .max(Comparator.naturalOrder()).orElseThrow();
        List<ProductIndexDocument.SkuSummary> skuSummaries = skus.stream()
                .map(sku -> new ProductIndexDocument.SkuSummary(Long.toUnsignedString(sku.id()), sku.code(),
                        sku.price(), sku.specs()))
                .toList();
        List<ProductIndexDocument.ProductAttribute> attributes = product.attributes().stream()
                .map(attribute -> new ProductIndexDocument.ProductAttribute(attribute.code(),
                        attribute.name(), attribute.value())).toList();
        return new ProductIndexDocument(
                Long.toUnsignedString(product.id()), product.productNo(), product.title(), product.subtitle(),
                product.sellingPoints(), product.description(), product.brandId() == null
                        ? null : Long.toUnsignedString(product.brandId()), product.brandName(),
                Long.toUnsignedString(product.categoryId()), product.categoryPath(),
                attributes, skuSummaries, priceMin, priceMax,
                skus.stream().anyMatch(sku -> sku.stockHint() > 0), product.status(), product.version(),
                product.updatedAt(), values);
    }
}
