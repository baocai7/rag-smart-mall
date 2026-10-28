package com.example.smartmall.search.infrastructure;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.example.smartmall.search.domain.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.util.function.Function;
import org.springframework.stereotype.Repository;

/** Reuse only an exact current-version vector whose embedding inputs still match SQL. */
@Repository
public class ElasticsearchProductIndexReuseReader implements ProductIndexReuseReader {
    private final ElasticsearchClient client;
    private final ObjectMapper mapper=new ObjectMapper();
    public ElasticsearchProductIndexReuseReader(ElasticsearchClient client){this.client=client;}

    @Override public ProductIndexDocument readVerified(ProductSearchIndexContract source,String productId,long version,
            Function<List<Double>,ProductIndexDocument> expected){
        source.requireProvisionable();
        if(productId==null||!productId.matches("[1-9][0-9]*")||version<0||version==Long.MAX_VALUE)throw new IllegalArgumentException("Invalid vector reuse identity.");
        final co.elastic.clients.elasticsearch.core.GetResponse<JsonNode> response;
        try{response=client.get(r->r.index(source.physicalIndexName()).id(productId),JsonNode.class);}
        catch(Exception e){throw failure(ProductRebuildFailure.REPAIR_SOURCE_UNAVAILABLE);}
        if(!response.found()||response.source()==null||response.version()!=version+1)throw failure(ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT);
        JsonNode actual=response.source(),vector=actual.path("embedding");
        if(!actual.path("version").isIntegralNumber()||!actual.path("version").canConvertToLong()||actual.path("version").longValue()!=version
                ||!vector.isArray()||vector.size()!=source.embeddingDimensions())throw failure(ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT);
        List<Double> values=new ArrayList<>();
        for(JsonNode value:vector){if(!value.isNumber()||!Double.isFinite(value.doubleValue()))throw failure(ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT);values.add(value.doubleValue());}
        final ProductIndexDocument document;
        try{document=expected.apply(List.copyOf(values));}
        catch(IllegalArgumentException e){throw failure(ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT);}
        JsonNode wanted=mapper.valueToTree(ProductIndexPayload.payload(document));
        for(String key:List.of("productId","productNo","status","version","title","subtitle","sellingPoints","description")){
            if(!actual.has(key)||!ProductIndexPayload.equivalent(wanted.path(key),actual.path(key),false))throw failure(ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT);
        }
        return document;
    }
    private ProductIndexReuseException failure(ProductRebuildFailure code){return new ProductIndexReuseException(code);}
}
