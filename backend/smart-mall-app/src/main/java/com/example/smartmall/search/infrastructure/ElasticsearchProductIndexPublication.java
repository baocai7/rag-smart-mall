package com.example.smartmall.search.infrastructure;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch.indices.AliasDefinition;
import com.example.smartmall.search.domain.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.util.List;
import org.springframework.stereotype.Repository;

/** One configured namespace; remove requires the old alias to exist, fencing late duplicate switches. */
@Repository
public class ElasticsearchProductIndexPublication implements ProductIndexPublication {
    private final ElasticsearchClient client;
    private final ProductSearchIndexProvisioner indexes;
    public ElasticsearchProductIndexPublication(ElasticsearchClient client,ProductSearchIndexProvisioner indexes){this.client=client;this.indexes=indexes;}
    @Override public AliasState inspect(ProductRebuildJob job){
        var target=target(job);
        try{
            var result=client.indices().getAlias(r->r.name(target.readAlias())).result();
            if(result.size()!=1)return AliasState.CONFLICT;
            var entry=result.entrySet().iterator().next();var alias=entry.getValue().aliases().get(target.readAlias());
            if(!valid(alias))return AliasState.CONFLICT;
            if(entry.getKey().equals(target.physicalIndexName()))return AliasState.TARGET;
            if(entry.getKey().equals(source(job).physicalIndexName()))return AliasState.SOURCE;
            return AliasState.CONFLICT;
        }catch(ElasticsearchException e){if(e.status()==404)return AliasState.CONFLICT;throw unavailable();}
        catch(IOException e){throw unavailable();}
    }
    @Override public void verifyTarget(ProductRebuildJob job){
        var target=target(job);var actual=indexes.verifyVersion(job.targetGeneration());
        if(!actual.equals(target))throw new IllegalStateException("Product publication contract changed.");
    }
    @Override public boolean covers(ProductRebuildJob job,List<Requirement> requirements){
        var target=target(job);if(requirements==null||requirements.size()>100)throw new IllegalArgumentException("Invalid coverage page.");
        if(requirements.isEmpty())return true;
        try{
            var result=client.mget(r->r.index(target.physicalIndexName()).ids(requirements.stream().map(v->Long.toString(v.productId())).toList()).realtime(true),JsonNode.class).docs();
            if(result.size()!=requirements.size())return false;
            for(int i=0;i<requirements.size();i++){
                var item=result.get(i);var required=requirements.get(i);
                if(!item.isResult()||!item.result().found()||item.result().source()==null)return false;
                var doc=item.result();var source=doc.source();var version=source.get("version");
                if(!Long.toString(required.productId()).equals(doc.id())||!Long.toString(required.productId()).equals(source.path("productId").asText())
                        ||version==null||!version.isIntegralNumber()||!version.canConvertToLong())return false;
                long v=version.longValue();if(v<required.minimumVersion()||v==Long.MAX_VALUE||doc.version()==null||doc.version()!=v+1)return false;
                String status=source.path("status").asText();if(!List.of("ON_SALE","OFF_SALE").contains(status))return false;
                if(v==required.minimumVersion()&&required.indexable()!=null&&!status.equals(required.indexable()?"ON_SALE":"OFF_SALE"))return false;
                if("ON_SALE".equals(status)&&(!source.path("embedding").isArray()||source.path("embedding").size()!=job.embeddingDimensions()))return false;
            }
            return true;
        }catch(IOException|ElasticsearchException e){throw unavailable();}
    }
    @Override public void switchAlias(ProductRebuildJob job){
        var target=target(job);var source=source(job);
        try{
            var response=client.indices().updateAliases(r->r
                    .actions(a->a.remove(v->v.index(source.physicalIndexName()).alias(target.readAlias()).mustExist(true)))
                    .actions(a->a.add(v->v.index(target.physicalIndexName()).alias(target.readAlias()).isWriteIndex(false)
                            .filter(q->q.term(t->t.field("status").value("ON_SALE"))))));
            if(!response.acknowledged())throw unavailable();
        }catch(IOException|ElasticsearchException e){throw unavailable();}
    }
    private ProductSearchIndexContract target(ProductRebuildJob job){
        if(!indexes.configuredContract().indexPrefix().equals(job.namespace()))throw new IllegalArgumentException("Publication namespace does not belong to this deployment.");
        return new ProductSearchIndexContract(job.namespace(),job.targetGeneration(),job.embeddingDimensions());
    }
    private ProductSearchIndexContract source(ProductRebuildJob job){return new ProductSearchIndexContract(job.namespace(),job.sourceGeneration(),job.embeddingDimensions());}
    private boolean valid(AliasDefinition alias){
        if(alias==null||!Boolean.FALSE.equals(alias.isWriteIndex())||alias.routing()!=null||alias.indexRouting()!=null||alias.searchRouting()!=null)return false;
        var filter=alias.filter();return filter!=null&&filter.isTerm()&&!Boolean.TRUE.equals(filter.term().caseInsensitive())&&"status".equals(filter.term().field())
                &&filter.term().value().isString()&&"ON_SALE".equals(filter.term().value().stringValue());
    }
    private IllegalStateException unavailable(){return new IllegalStateException("Product publication dependency could not be confirmed.");}
}
