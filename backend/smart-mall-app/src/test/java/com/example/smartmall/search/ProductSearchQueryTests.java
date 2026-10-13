package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.smartmall.search.domain.ProductSearchQuery;
import com.example.smartmall.search.domain.ProductSearchPage;
import com.example.smartmall.search.domain.ProductSearchSort;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProductSearchQueryTests {
    @Test
    void requiresTextOrEmbeddingAndNormalizesOptionalIds() {
        assertThatThrownBy(() -> new ProductSearchQuery("", null, null, null, null, false, 1, 20, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        var query = new ProductSearchQuery("  耳机  ", " 12 ", "34", new BigDecimal("10"),
                new BigDecimal("99"), true, 3, 10, List.of());
        assertThat(query.text()).isEqualTo("耳机");
        assertThat(query.categoryId()).isEqualTo("12");
        assertThat(query.offset()).isEqualTo(20);
    }

    @Test
    void rejectsUnsafePagingIdsAndPriceBounds() {
        assertThatThrownBy(() -> new ProductSearchQuery("x", "0", null, null, null, false, 1, 20, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProductSearchQuery("x", null, null, new BigDecimal("9"),
                new BigDecimal("1"), false, 1, 20, List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProductSearchQuery("x", null, null, null, null, false, -1, 20, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProductSearchQuery("x", null, null, null, null, false, 1, 101, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProductSearchQuery("x", null, null, new BigDecimal("1.001"), null,
                false, 1, 20, List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProductSearchQuery("x", "99999999999999999999", null, null, null,
                false, 1, 20, List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNonFiniteVectors() {
        assertThatThrownBy(() -> new ProductSearchQuery("", null, null, null, null, false, 1, 20,
                List.of(Double.NaN))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProductSearchQuery("", null, null, null, null, false, 1, 20,
                List.of(Double.MAX_VALUE))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProductSearchQuery("", null, null, null, null, false, 1, 20,
                List.of(0.0, 0.0))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProductSearchQuery("", null, null, null, null, false, 1, 20,
                java.util.Arrays.asList(0.1, null))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void boundsTextAndBm25WindowBeforeRemoteCalls() {
        assertThat(new ProductSearchQuery("x", null, null, null, null, false, 100, 100, List.of()).offset())
                .isEqualTo(9900);
        assertThatThrownBy(() -> new ProductSearchQuery("x", null, null, null, null, false, 101, 100, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProductSearchQuery("x".repeat(201), null, null, null, null,
                false, 1, 20, List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void keepsVectorRecallBoundedAndNeverSilentlyIgnoresText() {
        assertThatThrownBy(() -> new ProductSearchQuery("耳机", null, null, null, null, false, 1, 20,
                List.of(0.1, 0.2))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProductSearchQuery("", null, null, null, null, false, 6, 20,
                List.of(0.1, 0.2))).isInstanceOf(IllegalArgumentException.class);
        var source = new java.util.ArrayList<>(List.of(0.1, 0.2));
        var query = new ProductSearchQuery("", null, null, null, null, false, 5, 20, source);
        source.clear();
        assertThat(query.embedding()).containsExactly(0.1, 0.2);
    }

    @Test
    void sortValuesAreAClosedWhitelistAndVectorCandidateOrderCannotBeChanged() {
        assertThat(ProductSearchSort.parse(null)).isEqualTo(ProductSearchSort.RELEVANCE);
        assertThat(ProductSearchSort.parse(" PRICE_ASC ")).isEqualTo(ProductSearchSort.PRICE_ASC);
        assertThat(ProductSearchSort.parse("price_desc")).isEqualTo(ProductSearchSort.PRICE_DESC);
        assertThatThrownBy(() -> ProductSearchSort.parse("priceMin;_script"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ProductSearchSort.parse("_score desc"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ProductSearchQuery("", null, null, null, null, false, 1, 20,
                List.of(0.1, 0.2), ProductSearchSort.PRICE_ASC)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void computesNextPageUsingOneBasedPageNumbers() {
        assertThat(new ProductSearchPage(List.of(), 21, true, 1, 20).hasNext()).isTrue();
        assertThat(new ProductSearchPage(List.of(), 20, true, 1, 20).hasNext()).isFalse();
    }
}
