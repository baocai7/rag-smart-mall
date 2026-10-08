package com.example.smartmall.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.example.smartmall.search.domain.ProductSearchIndexContract;
import org.junit.jupiter.api.Test;

class ProductSearchIndexContractTests {

    @Test
    void derivesVersionedPhysicalIndexAndStableReadAlias() {
        ProductSearchIndexContract contract =
                new ProductSearchIndexContract("smart-mall-dev", 1, 1024);

        assertThat(contract.physicalIndexName()).isEqualTo("smart-mall-dev_product_v1");
        assertThat(contract.readAlias()).isEqualTo("smart-mall-dev_product_read");
        assertThat(contract.embeddingDimensionLocked()).isTrue();
    }

    @Test
    void missingDimensionBlocksFormalProvisioningUntilOq02IsClosed() {
        ProductSearchIndexContract contract =
                new ProductSearchIndexContract("smart-mall-dev", 1, null);

        assertThat(contract.embeddingDimensionLocked()).isFalse();
        assertThatIllegalStateException()
                .isThrownBy(contract::requireProvisionable)
                .withMessageContaining("OQ-02");
    }

    @Test
    void rejectsUnsafeNamesAndVersions() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ProductSearchIndexContract("Smart Mall", 1, 1024));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ProductSearchIndexContract("smart-mall-dev", 0, 1024));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ProductSearchIndexContract("smart-mall-dev", 1, 0));
    }
}
