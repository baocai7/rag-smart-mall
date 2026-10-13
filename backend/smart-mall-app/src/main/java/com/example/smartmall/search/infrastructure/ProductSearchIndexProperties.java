package com.example.smartmall.search.infrastructure;

import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuration for the rebuildable product search read model. */
@ConfigurationProperties(prefix = "smart-mall.search.product")
public record ProductSearchIndexProperties(
        Integer version,
        Integer embeddingDimensions,
        String analyzer) {

    public ProductSearchIndexProperties {
        version = version == null ? 1 : version;
        analyzer = analyzer == null || analyzer.isBlank() ? "ik_max_word" : analyzer.trim();
    }

    public ProductSearchIndexContract contract(DeploymentResourceProperties deployment) {
        if (deployment == null || deployment.elasticsearchIndexPrefix() == null
                || deployment.elasticsearchIndexPrefix().isBlank()) {
            throw new IllegalStateException("Elasticsearch index prefix is not configured.");
        }
        return new ProductSearchIndexContract(deployment.elasticsearchIndexPrefix(), version,
                embeddingDimensions);
    }
}
