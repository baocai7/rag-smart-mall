package com.example.smartmall.search.infrastructure;

import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smart-mall.search.knowledge")
public record KnowledgeSearchIndexProperties(
        Integer version,
        Integer embeddingDimensions,
        String analyzer) {

    public KnowledgeSearchIndexProperties {
        version = version == null ? 1 : version;
        analyzer = analyzer == null || analyzer.isBlank() ? "standard" : analyzer.trim();
    }

    public KnowledgeSearchIndexContract contract(DeploymentResourceProperties deployment) {
        if (deployment == null || deployment.elasticsearchIndexPrefix() == null
                || deployment.elasticsearchIndexPrefix().isBlank()) {
            throw new IllegalStateException("Elasticsearch index prefix is not configured.");
        }
        return new KnowledgeSearchIndexContract(deployment.elasticsearchIndexPrefix(), version,
                embeddingDimensions, analyzer);
    }
}
