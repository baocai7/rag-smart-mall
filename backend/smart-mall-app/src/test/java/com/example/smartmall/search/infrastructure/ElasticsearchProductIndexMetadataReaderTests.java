// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search.infrastructure;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 的参数匹配器，精确控制桩与调用校验。
import static org.mockito.ArgumentMatchers.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入ES Java 客户端。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 ES 客户端的 *，用于构造请求或实际响应。
import co.elastic.clients.elasticsearch.core.*;
// 引入 ES 客户端的 ObjectBuilder，用于构造请求或实际响应。
import co.elastic.clients.util.ObjectBuilder;
// 引入商品索引命名空间、物理代际和向量维度契约。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入 Jackson 的 *，构造或读取测试 JSON 投影。
import com.fasterxml.jackson.databind.*;
// 引入 IOException，模拟或核对失败分支的异常语义。
import java.io.IOException;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入集合或可选值工具 Function，组织候选、查询条件和测试数据。
import java.util.function.Function;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;

// 校验实时读取仅请求商品版本元数据，区分缺失、损坏投影与依赖失败。
class ElasticsearchProductIndexMetadataReaderTests {
    // 把 client 设为 Mockito 替身，独立控制ES Java 客户端的返回、故障和调用次数。
    final ElasticsearchClient client=mock(ElasticsearchClient.class);
    // 用本例的受控依赖组装 reader，测试ElasticsearchProductIndexMetadataReader的实际实现。
    final ElasticsearchProductIndexMetadataReader reader=new ElasticsearchProductIndexMetadataReader(client);
    // 构造 index：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
    final ProductSearchIndexContract index=new ProductSearchIndexContract("diagnostic-tests",3,2);
    // 构造 json：测试 JSON 编解码器，数据由本用例固定。
    final ObjectMapper json=new ObjectMapper();
    // 组装可控的 ES 响应或预设 GET 返回，用于复现超时、版本或投影损坏。
    GetResponse<JsonNode> response(boolean found,String source,long external)throws Exception {
        // 保存 body：JsonNode，来自调用 source==null?null:json.readTree(source)。
        JsonNode body=source==null?null:json.readTree(source);
        // 返回组装指定命中、版本和分片状态的 ES 响应得到的测试数据或业务结果。
        return GetResponse.of(r->r.index(index.physicalIndexName()).id("12").found(found).version(external)
                .source(body));
    }
    // 拦截真实构建的 GET 请求，核对物理索引、实时读取和字段白名单后返回指定响应。
    void answer(GetResponse<JsonNode> result)throws Exception {
        // 拦截读取响应或构造实时 ES GET 请求，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(client.get(org.mockito.ArgumentMatchers.<Function<GetRequest.Builder,ObjectBuilder<GetRequest>>>any(),eq(JsonNode.class)))
                .thenAnswer(inv->{
            // 保存 f：Builder,ObjectBuilder<GetRequest，来自调用 inv.getArgument(0)。
            Function<GetRequest.Builder,ObjectBuilder<GetRequest>> f=inv.getArgument(0);
                    // 保存 request：构造Builder。
                    var request=f.apply(new GetRequest.Builder()).build();
            // 断言实际请求的物理索引（request.index()）：等于 index.physicalIndexName()。
            assertThat(request.index()).isEqualTo(index.physicalIndexName());
                    // 断言实时读取标记（request.realtime()）：为真。
                    assertThat(request.realtime()).isTrue();
            // 断言source 字段白名单（request.sourceIncludes()）：按顺序恰好包含 "productId", "version", "status"。
            assertThat(request.sourceIncludes()).containsExactly("productId","version","status");
                    // 返回 result，供调用者核对本例的状态或枚举结果。
                    return result;});
    }
    // 实时读取只请求 productId、version、status，允许有业务版本的下架墓碑。
    @Test void readsOnlyMetadataAndAcceptsVersionedTombstone()throws Exception {
        // 复用测试准备步骤：拦截真实构建的 GET 请求，核对物理索引、实时读取和字段白名单后返回指定响应。
        answer(response(true,"{\"productId\":\"12\",\"version\":4,\"status\":\"OFF_SALE\"}",5));
        // 执行实时回读索引商品版本元数据并保存o，后续核对真实返回字段与当前场景预期。
        var o=reader.read(index,12);
        // 断言元数据合法标记（o.validMetadata()）：为真。
        assertThat(o.validMetadata()).isTrue();
        // 断言当前来源版本（o.sourceVersion()）：等于 4。
        assertThat(o.sourceVersion()).isEqualTo(4);
        // 断言ES 外部版本（o.externalVersion()）：等于 5。
        assertThat(o.externalVersion()).isEqualTo(5);
    }
    // ES 明确 found=false 才是文档缺失，不能与传输失败混淆。
    @Test void missingDocumentRemainsDifferentFromDependencyFailure()throws Exception {
        // 复用测试准备步骤：拦截真实构建的 GET 请求，核对物理索引、实时读取和字段白名单后返回指定响应。
        answer(response(false,null,1));
        // 断言物理文档存在标记（reader.read(index,12).present()）：为假。
        assertThat(reader.read(index,12).present()).isFalse();
    }
    // source 商品 ID 与请求不一致时标记元数据无效且不泄露原始正文。
    @Test void differentSourceIdentityIsInvalidWithoutExposingRawBody()throws Exception {
        // 复用测试准备步骤：拦截真实构建的 GET 请求，核对物理索引、实时读取和字段白名单后返回指定响应。
        answer(response(true,"{\"productId\":\"99\",\"version\":4,\"status\":\"ON_SALE\"}",5));
        // 执行实时回读索引商品版本元数据并保存o，后续核对真实返回字段与当前场景预期。
        var o=reader.read(index,12);
        // 断言物理文档存在标记（o.present()）：为真。
        assertThat(o.present()).isTrue();
        // 断言元数据合法标记（o.validMetadata()）：为假。
        assertThat(o.validMetadata()).isFalse();
        // 断言任务或商品状态（o.status()）：为空。
        assertThat(o.status()).isNull();
    }
    // 字符串版本不能自动转数值后冒充合法元数据。
    @Test void textualVersionDoesNotSilentlyConvert()throws Exception {
        // 复用测试准备步骤：拦截真实构建的 GET 请求，核对物理索引、实时读取和字段白名单后返回指定响应。
        answer(response(true,"{\"productId\":\"12\",\"version\":\"4\",\"status\":\"ON_SALE\"}",5));
        // 断言元数据合法标记（reader.read(index,12).validMetadata()）：为假。
        assertThat(reader.read(index,12).validMetadata()).isFalse();
    }
    // 外部版本不符时保留实际观测值，不静默修正掩盖问题。
    @Test void externalMismatchIsObservableRatherThanNormalized()throws Exception {
        // 复用测试准备步骤：拦截真实构建的 GET 请求，核对物理索引、实时读取和字段白名单后返回指定响应。
        answer(response(true,"{\"productId\":\"12\",\"version\":4,\"status\":\"ON_SALE\"}",9));
        // 断言ES 外部版本（reader.read(index,12).externalVersion()）：等于 9。
        assertThat(reader.read(index,12).externalVersion()).isEqualTo(9);
    }
    // 元数据读取传输异常按固定消息失败，不能当作缺失文档。
    @Test void transportFaultNeverBecomesMissing()throws Exception {
        // 预设读取响应或构造实时 ES GET 请求抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(client.get(org.mockito.ArgumentMatchers.<Function<GetRequest.Builder,ObjectBuilder<GetRequest>>>any(),eq(JsonNode.class)))
                .thenThrow(new IOException("synthetic private body"));
        // 断言实时回读索引商品版本元数据会抛出异常 IllegalStateException。
        assertThatThrownBy(()->reader.read(index,12)).isInstanceOf(IllegalStateException.class)
                .hasMessage("Product document metadata could not be observed.");
    }
}
