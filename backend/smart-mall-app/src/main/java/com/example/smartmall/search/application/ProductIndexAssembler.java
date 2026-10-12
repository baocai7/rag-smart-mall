package com.example.smartmall.search.application;

import com.example.smartmall.catalog.domain.ManagedProductDetail;
import com.example.smartmall.embedding.domain.EmbeddingClient;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.search.domain.ProductIndexDocument;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** Converts the catalog's stable read DTO into the public product search document. */
public final class ProductIndexAssembler {

    private final EmbeddingClient embeddingClient;

    public ProductIndexAssembler(EmbeddingClient embeddingClient) {
        this.embeddingClient = Objects.requireNonNull(embeddingClient, "embeddingClient must not be null");
    }

    public ProductIndexDocument assemble(ManagedProductDetail product, int expectedDimensions) {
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
        if (vectors.size() != 1 || vectors.getFirst().index() != 0
                || vectors.getFirst().values().size() != expectedDimensions) {
            throw new IllegalStateException("Product embedding batch does not match the index contract.");
        }

        List<ManagedProductDetail.ManagedProductSku> skus = product.skus().stream()
                .sorted(Comparator.comparingLong(ManagedProductDetail.ManagedProductSku::id)).toList();
        BigDecimal priceMin = skus.stream().map(ManagedProductDetail.ManagedProductSku::price)
                .min(Comparator.naturalOrder()).orElseThrow();
        BigDecimal priceMax = skus.stream().map(ManagedProductDetail.ManagedProductSku::price)
                .max(Comparator.naturalOrder()).orElseThrow();
        List<ProductIndexDocument.SkuSummary> skuSummaries = skus.stream()
                .map(sku -> new ProductIndexDocument.SkuSummary(Long.toUnsignedString(sku.id()), sku.code(),
                        sku.price(), sku.specs()))
                .toList();
        return new ProductIndexDocument(
                Long.toUnsignedString(product.id()), product.productNo(), product.title(), product.subtitle(),
                product.sellingPoints(), product.description(), product.brandId() == null
                        ? null : Long.toUnsignedString(product.brandId()), product.brand(),
                Long.toUnsignedString(product.categoryId()), List.of(Long.toUnsignedString(product.categoryId())),
                List.of(), skuSummaries, priceMin, priceMax,
                skus.stream().anyMatch(sku -> sku.stockHint() > 0), product.status(), product.mysqlVersion(),
                product.updatedAt(), vectors.getFirst().values());
    }
}
