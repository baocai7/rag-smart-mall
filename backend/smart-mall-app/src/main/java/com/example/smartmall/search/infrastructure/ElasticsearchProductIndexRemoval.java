package com.example.smartmall.search.infrastructure;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import com.example.smartmall.search.domain.*;
import java.io.IOException;
import org.springframework.stereotype.Repository;

/** Exact-name removal, with fresh identity/alias guards and post-delete absence observation. */
@Repository
public class ElasticsearchProductIndexRemoval implements ProductIndexRemoval {
    private final ElasticsearchClient client;
    private final ProductIndexInventory inventory;
    private final ProductSearchIndexProvisioner indexes;
    public ElasticsearchProductIndexRemoval(ElasticsearchClient client,ProductIndexInventory inventory,ProductSearchIndexProvisioner indexes){this.client=client;this.inventory=inventory;this.indexes=indexes;}
    @Override public Result remove(ProductSearchIndexContract index,String uuid){
        var configured=indexes.configuredContract();if(!configured.indexPrefix().equals(index.indexPrefix())||index.version()==configured.version())throw new ProductIndexRemoval.Protected();
        if(uuid==null||!uuid.matches("[A-Za-z0-9_-]{1,128}"))throw new IllegalArgumentException("Invalid cleanup UUID.");
        var current=inventory.inspect(index);if(!current.present())return Result.ABSENT_CONFIRMED;
        if(!uuid.equals(current.indexUuid())||current.hasAliases()||inventory.readGeneration(configured)==index.version())throw new ProductIndexRemoval.Protected();
        boolean acknowledged=false;
        try{
            if(!client.indices().delete(r->r.index(index.physicalIndexName())).acknowledged())throw unavailable();
            acknowledged=true;
        }catch(ElasticsearchException e){if(e.status()!=404)throw unavailable();}
        catch(IOException e){throw unavailable();}
        var after=inventory.inspect(index);if(after.present()){if(!uuid.equals(after.indexUuid()))throw new ProductIndexRemoval.Protected();throw unavailable();}
        return acknowledged?Result.DELETE_CONFIRMED:Result.ABSENT_CONFIRMED;
    }
    private IllegalStateException unavailable(){return new IllegalStateException("Product index deletion outcome is not confirmed.");}
}
