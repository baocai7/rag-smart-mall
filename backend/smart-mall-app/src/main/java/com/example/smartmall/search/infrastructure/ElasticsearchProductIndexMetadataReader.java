package com.example.smartmall.search.infrastructure;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import com.example.smartmall.search.domain.ProductIndexMetadataReader;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.Set;
import org.springframework.stereotype.Repository;

@Repository
public class ElasticsearchProductIndexMetadataReader implements ProductIndexMetadataReader {
    private final ElasticsearchClient client;

    public ElasticsearchProductIndexMetadataReader(ElasticsearchClient client) { this.client = client; }

    @Override
    public Observation read(ProductSearchIndexContract index, long productId) {
        index.requireProvisionable();
        if (productId <= 0) { throw new IllegalArgumentException("Invalid product identity."); }
        try {
            String id = Long.toString(productId);
            var response = client.get(r -> r.index(index.physicalIndexName()).id(id).realtime(true)
                    .sourceIncludes("productId","version","status"), JsonNode.class);
            // An index-level 404 is a dependency fault, not a missing document.
            if (!response.found()) { return new Observation(false,null,null,null,false); }
            JsonNode source = response.source();
            Long external = response.version();
            if (source == null || !id.equals(response.id()) || !index.physicalIndexName().equals(response.index())
                    || !source.path("productId").isTextual() || !id.equals(source.path("productId").textValue())
                    || !source.path("version").isIntegralNumber() || !source.path("version").canConvertToLong()
                    || source.path("version").longValue()<0 || source.path("version").longValue()==Long.MAX_VALUE
                    || external==null || external<1 || !source.path("status").isTextual()
                    || !Set.of("ON_SALE","OFF_SALE").contains(source.path("status").textValue())) {
                return new Observation(true,null,null,null,false);
            }
            return new Observation(true,source.path("version").longValue(),external,
                    source.path("status").textValue(),true);
        } catch (IOException | ElasticsearchException e) {
            throw new IllegalStateException("Product document metadata could not be observed.");
        }
    }
}
