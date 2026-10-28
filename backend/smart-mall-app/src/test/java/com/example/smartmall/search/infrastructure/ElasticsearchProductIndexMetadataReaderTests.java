package com.example.smartmall.search.infrastructure;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.*;
import co.elastic.clients.util.ObjectBuilder;
import com.example.smartmall.search.domain.ProductSearchIndexContract;
import com.fasterxml.jackson.databind.*;
import java.io.IOException;
import java.util.*;
import java.util.function.Function;
import org.junit.jupiter.api.*;

class ElasticsearchProductIndexMetadataReaderTests {
    final ElasticsearchClient client=mock(ElasticsearchClient.class);
    final ElasticsearchProductIndexMetadataReader reader=new ElasticsearchProductIndexMetadataReader(client);
    final ProductSearchIndexContract index=new ProductSearchIndexContract("diagnostic-tests",3,2);
    final ObjectMapper json=new ObjectMapper();
    GetResponse<JsonNode> response(boolean found,String source,long external)throws Exception {
        JsonNode body=source==null?null:json.readTree(source);
        return GetResponse.of(r->r.index(index.physicalIndexName()).id("12").found(found).version(external)
                .source(body));
    }
    void answer(GetResponse<JsonNode> result)throws Exception {
        when(client.get(org.mockito.ArgumentMatchers.<Function<GetRequest.Builder,ObjectBuilder<GetRequest>>>any(),eq(JsonNode.class)))
                .thenAnswer(inv->{Function<GetRequest.Builder,ObjectBuilder<GetRequest>> f=inv.getArgument(0);
                    var request=f.apply(new GetRequest.Builder()).build();assertThat(request.index()).isEqualTo(index.physicalIndexName());
                    assertThat(request.realtime()).isTrue();assertThat(request.sourceIncludes()).containsExactly("productId","version","status");
                    return result;});
    }
    @Test void readsOnlyMetadataAndAcceptsVersionedTombstone()throws Exception {
        answer(response(true,"{\"productId\":\"12\",\"version\":4,\"status\":\"OFF_SALE\"}",5));
        var o=reader.read(index,12);assertThat(o.validMetadata()).isTrue();assertThat(o.sourceVersion()).isEqualTo(4);assertThat(o.externalVersion()).isEqualTo(5);
    }
    @Test void missingDocumentRemainsDifferentFromDependencyFailure()throws Exception {
        answer(response(false,null,1));assertThat(reader.read(index,12).present()).isFalse();
    }
    @Test void differentSourceIdentityIsInvalidWithoutExposingRawBody()throws Exception {
        answer(response(true,"{\"productId\":\"99\",\"version\":4,\"status\":\"ON_SALE\"}",5));
        var o=reader.read(index,12);assertThat(o.present()).isTrue();assertThat(o.validMetadata()).isFalse();assertThat(o.status()).isNull();
    }
    @Test void textualVersionDoesNotSilentlyConvert()throws Exception {
        answer(response(true,"{\"productId\":\"12\",\"version\":\"4\",\"status\":\"ON_SALE\"}",5));
        assertThat(reader.read(index,12).validMetadata()).isFalse();
    }
    @Test void externalMismatchIsObservableRatherThanNormalized()throws Exception {
        answer(response(true,"{\"productId\":\"12\",\"version\":4,\"status\":\"ON_SALE\"}",9));
        assertThat(reader.read(index,12).externalVersion()).isEqualTo(9);
    }
    @Test void transportFaultNeverBecomesMissing()throws Exception {
        when(client.get(org.mockito.ArgumentMatchers.<Function<GetRequest.Builder,ObjectBuilder<GetRequest>>>any(),eq(JsonNode.class)))
                .thenThrow(new IOException("synthetic private body"));
        assertThatThrownBy(()->reader.read(index,12)).isInstanceOf(IllegalStateException.class)
                .hasMessage("Product document metadata could not be observed.");
    }
}
