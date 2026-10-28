package com.example.smartmall.search.infrastructure;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.*;
import com.example.smartmall.catalog.application.CatalogProductIndexView;
import com.example.smartmall.embedding.domain.EmbeddingClient;
import com.example.smartmall.search.application.ProductIndexAssembler;
import com.example.smartmall.search.domain.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.*;

class ElasticsearchProductIndexReuseReaderTests {
    final ElasticsearchClient client=mock(ElasticsearchClient.class);
    final EmbeddingClient model=mock(EmbeddingClient.class);
    final ProductIndexAssembler assembler=new ProductIndexAssembler(model);
    final ElasticsearchProductIndexReuseReader reader=new ElasticsearchProductIndexReuseReader(client);
    final ProductSearchIndexContract contract=new ProductSearchIndexContract("repair-test",2,2);
    final CatalogProductIndexView product=new CatalogProductIndexView(100,"P100","Synthetic headphones","",null,"",7,List.of("7"),List.of("Light"),"Synthetic description",List.of(),List.of(new CatalogProductIndexView.Sku(200,"S200",new BigDecimal("99.00"),Map.of(),4)),"ON_SALE",4,LocalDateTime.of(2026,10,27,0,0));
    final ObjectMapper json=new ObjectMapper();ObjectNode source;
    @BeforeEach void setup(){source=json.valueToTree(ProductIndexPayload.payload(assembler.assembleWithVector(product,2,List.of(1.0,0.0))));}
    void response(long external,ObjectNode payload)throws Exception{var response=GetResponse.<JsonNode>of(b->b.index(contract.physicalIndexName()).id("100").found(true).version(external).source((JsonNode)payload));when(client.get(any(GetRequest.class),eq(JsonNode.class))).thenReturn(response);when(client.get(org.mockito.ArgumentMatchers.<java.util.function.Function<GetRequest.Builder,co.elastic.clients.util.ObjectBuilder<GetRequest>>>any(),eq(JsonNode.class))).thenReturn(response);}
    ProductIndexDocument read(){return reader.readVerified(contract,"100",4,vector->assembler.assembleWithVector(product,2,vector));}
    void rejects(){assertThatThrownBy(this::read).isInstanceOf(ProductIndexReuseException.class).satisfies(e->assertThat(((ProductIndexReuseException)e).failure()).isEqualTo(ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT));verifyNoInteractions(model);}
    @Test void validReuseRefreshesSqlMetadataWithoutCallingModel()throws Exception{source.put("stockAvailable",false);source.put("brandName","Old synthetic metadata");response(5,source);var result=read();assertThat(result.stockAvailable()).isTrue();assertThat(result.brandName()).isEmpty();verifyNoInteractions(model);}
    @Test void changedTextAndExternalOrBusinessVersionsCannotReuse()throws Exception{source.put("title","Other input");response(5,source);rejects();source.put("title",product.title());response(6,source);rejects();source.put("version",3);response(5,source);rejects();}
    @Test void absentWrongSizedZeroAndNonfiniteVectorsFailWithoutModel()throws Exception{source.remove("embedding");response(5,source);rejects();for(List<Double> vector:List.of(List.of(1.0),List.of(0.0,0.0),List.of(Double.POSITIVE_INFINITY,0.0),List.of(Double.MAX_VALUE,1.0))){source.set("embedding",json.valueToTree(vector));response(5,source);rejects();}}
    @Test void transportFailureHasFixedCodeAndNoProviderFallback()throws Exception{when(client.get(org.mockito.ArgumentMatchers.<java.util.function.Function<GetRequest.Builder,co.elastic.clients.util.ObjectBuilder<GetRequest>>>any(),eq(JsonNode.class))).thenThrow(new java.io.IOException("synthetic upstream private detail"));assertThatThrownBy(this::read).isInstanceOf(ProductIndexReuseException.class).hasMessage("REPAIR_SOURCE_UNAVAILABLE");verifyNoInteractions(model);}
}
