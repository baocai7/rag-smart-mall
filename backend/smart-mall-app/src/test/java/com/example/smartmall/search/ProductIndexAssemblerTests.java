package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.smartmall.catalog.application.CatalogProductIndexView;
import com.example.smartmall.embedding.domain.EmbeddingClient;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.search.application.ProductIndexAssembler;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ProductIndexAssemblerTests {

    private final EmbeddingClient embeddingClient = mock(EmbeddingClient.class);
    private final ProductIndexAssembler assembler = new ProductIndexAssembler(embeddingClient);

    @Test
    void assemblesOnlyPublicOnSaleFieldsAndStableSkuSummary() {
        var product = product("ON_SALE");
        when(embeddingClient.embed(List.of("耳机\n降噪\n主动降噪 长续航\n纯文本说明")))
                .thenReturn(List.of(new EmbeddingVector(0, List.of(0.1, 0.2))));

        var document = assembler.assemble(product, 2);

        assertThat(document.productId()).isEqualTo("100");
        assertThat(document.priceMin()).isEqualByComparingTo("99.00");
        assertThat(document.priceMax()).isEqualByComparingTo("199.00");
        assertThat(document.stockAvailable()).isTrue();
        assertThat(document.skuSummaries()).extracting("skuId").containsExactly("2", "3");
        assertThat(document.attributes()).extracting("code").containsExactly("material");
        verify(embeddingClient).embed(List.of("耳机\n降噪\n主动降噪 长续航\n纯文本说明"));
    }

    @Test
    void rejectsDraftBeforeCallingEmbeddingProvider() {
        assertThatThrownBy(() -> assembler.assemble(product("DRAFT"), 2))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ON_SALE");
        verifyNoInteractions(embeddingClient);
    }

    @Test
    void rejectsUnexpectedEmbeddingBatchOrDimension() {
        when(embeddingClient.embed(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of());
        assertThatThrownBy(() -> assembler.assemble(product("ON_SALE"), 2))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("embedding batch");
        when(embeddingClient.embed(org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(List.of(new EmbeddingVector(0, List.of(0.1))));
        assertThatThrownBy(() -> assembler.assemble(product("ON_SALE"), 2))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("embedding batch");
    }

    private static CatalogProductIndexView product(String status) {
        return new CatalogProductIndexView(100, "P-100", "耳机", "降噪", 9L, "声场", 7,
                List.of("7"), List.of("主动降噪", "长续航"), "纯文本说明", List.of(
                new CatalogProductIndexView.Attribute("material", "材质", "铝")), List.of(
                new CatalogProductIndexView.Sku(3, "SKU-B", new BigDecimal("199.00"),
                        Map.of("颜色", "黑"), 0),
                new CatalogProductIndexView.Sku(2, "SKU-A", new BigDecimal("99.00"),
                        Map.of("颜色", "白"), 4)), status, 4,
                LocalDateTime.of(2026, 10, 12, 12, 0));
    }
}
