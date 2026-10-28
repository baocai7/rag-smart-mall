package com.example.smartmall.search.infrastructure;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch.indices.get.Feature;
import com.example.smartmall.search.domain.*;
import java.io.IOException;
import org.springframework.stereotype.Repository;

@Repository
public class ElasticsearchProductIndexInventory implements ProductIndexInventory {
    private final ElasticsearchClient client;
    public ElasticsearchProductIndexInventory(ElasticsearchClient client){this.client=client;}
    @Override public int readGeneration(ProductSearchIndexContract configured){
        try{
            var result=client.indices().getAlias(r->r.name(configured.readAlias())).result();if(result.size()!=1)throw unavailable();
            var entry=result.entrySet().iterator().next();var alias=entry.getValue().aliases().get(configured.readAlias());
            if(alias==null||!Boolean.FALSE.equals(alias.isWriteIndex())||alias.routing()!=null||alias.indexRouting()!=null||alias.searchRouting()!=null)throw unavailable();
            var filter=alias.filter();if(filter==null||!filter.isTerm()||Boolean.TRUE.equals(filter.term().caseInsensitive())||!"status".equals(filter.term().field())||!filter.term().value().isString()||!"ON_SALE".equals(filter.term().value().stringValue()))throw unavailable();
            String prefix=configured.indexPrefix()+"_product_v",name=entry.getKey();if(!name.startsWith(prefix))throw unavailable();
            String number=name.substring(prefix.length());if(!number.matches("[1-9][0-9]{0,9}"))throw unavailable();int generation=Integer.parseInt(number);
            if(!new ProductSearchIndexContract(configured.indexPrefix(),generation,configured.embeddingDimensions()).physicalIndexName().equals(name))throw unavailable();return generation;
        }catch(IOException|ElasticsearchException|NumberFormatException e){throw unavailable();}
    }
    @Override public Observation inspect(ProductSearchIndexContract index){
        try{
            var response=client.indices().get(r->r.index(index.physicalIndexName()).features(Feature.Aliases,Feature.Settings)).result();
            if(response.size()!=1||!response.containsKey(index.physicalIndexName()))throw unavailable();var state=response.get(index.physicalIndexName());
            if(state.settings()==null||state.settings().index()==null)throw unavailable();
            return new Observation(true,state.settings().index().uuid(),!state.aliases().isEmpty());
        }catch(ElasticsearchException e){if(e.status()==404)return new Observation(false,null,false);throw unavailable();}
        catch(IOException e){throw unavailable();}
    }
    private IllegalStateException unavailable(){return new IllegalStateException("Product index inventory could not be confirmed.");}
}
