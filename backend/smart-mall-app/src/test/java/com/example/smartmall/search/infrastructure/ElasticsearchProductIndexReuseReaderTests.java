// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search.infrastructure;

// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入ES Java 客户端。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 ES 客户端的 *，用于构造请求或实际响应。
import co.elastic.clients.elasticsearch.core.*;
// 引入当前 SQL 商品公开字段、SKU 与属性投影。
import com.example.smartmall.catalog.application.CatalogProductIndexView;
// 引入向量模型客户端。
import com.example.smartmall.embedding.domain.EmbeddingClient;
// 引入商品公开字段与向量文档组装器。
import com.example.smartmall.search.application.ProductIndexAssembler;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入 Jackson 的 *，构造或读取测试 JSON 投影。
import com.fasterxml.jackson.databind.*;
// 引入 Jackson 的 ObjectNode，构造或读取测试 JSON 投影。
import com.fasterxml.jackson.databind.node.ObjectNode;
// 引入 BigDecimal，支持测试所需的标准库操作。
import java.math.BigDecimal;
// 引入 LocalDateTime 表达测试日期、UTC 时间或可控期限。
import java.time.LocalDateTime;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;

// 校验修复复用向量前正文、外部版本及业务版本一致，并使用当前 SQL 元数据。
class ElasticsearchProductIndexReuseReaderTests {
    // 把 client 设为 Mockito 替身，独立控制ES Java 客户端的返回、故障和调用次数。
    final ElasticsearchClient client=mock(ElasticsearchClient.class);
    // 把 model 设为 Mockito 替身，独立控制向量模型客户端的返回、故障和调用次数。
    final EmbeddingClient model=mock(EmbeddingClient.class);
    // 用本例的受控依赖组装 assembler，测试商品公开字段与向量文档组装器的实际实现。
    final ProductIndexAssembler assembler=new ProductIndexAssembler(model);
    // 用本例的受控依赖组装 reader，测试ElasticsearchProductIndexReuseReader的实际实现。
    final ElasticsearchProductIndexReuseReader reader=new ElasticsearchProductIndexReuseReader(client);
    // 构造 contract：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
    final ProductSearchIndexContract contract=new ProductSearchIndexContract("repair-test",2,2);
    // 构造 product：当前 SQL 商品公开字段、SKU 与属性投影，数据由本用例固定。
    final CatalogProductIndexView product=new CatalogProductIndexView(100,"P100","Synthetic headphones","",null,"",7,List.of("7"),List.of("Light"),"Synthetic description",List.of(),List.of(new CatalogProductIndexView.Sku(200,"S200",new BigDecimal("99.00"),Map.of(),4)),"ON_SALE",4,LocalDateTime.of(2026,10,27,0,0));
    // 构造 json：测试 JSON 编解码器，数据由本用例固定。
    final ObjectMapper json=new ObjectMapper();
    // 声明 source，由用例初始化为ObjectNode。
    ObjectNode source;
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    @BeforeEach void setup(){
        // 把使用固定合成向量组装的合法商品文档转为可修改 JSON，后续逐字段构造复用异常。
        source=json.valueToTree(ProductIndexPayload.payload(assembler.assembleWithVector(product,2,List.of(1.0,0.0))));}
    // 组装可控的 ES 响应或预设 GET 返回，用于复现超时、版本或投影损坏。
    void response(long external,ObjectNode payload)throws Exception{
        // 保存 response：写入测试篡改文档。
        var response=GetResponse.<JsonNode>of(b->b.index(contract.physicalIndexName()).id("100").found(true).version(external).source((JsonNode)payload));
        // 预设读取响应或构造实时 ES GET 请求返回 response，使本例进入指定业务状态。
        when(client.get(any(GetRequest.class),eq(JsonNode.class))).thenReturn(response);
        // 预设读取响应或构造实时 ES GET 请求返回 response，使本例进入指定业务状态。
        when(client.get(org.mockito.ArgumentMatchers.<java.util.function.Function<GetRequest.Builder,co.elastic.clients.util.ObjectBuilder<GetRequest>>>any(),eq(JsonNode.class))).thenReturn(response);}
    // 以当前 SQL 商品版本回读并验证旧向量，再用当前商品字段重组文档。
    ProductIndexDocument read(){
        // 返回核验旧代正文与版本后复用向量得到的测试数据或业务结果。
        return reader.readVerified(contract,"100",4,vector->assembler.assembleWithVector(product,2,vector));}
    // 断言来源不再可信时使用固定修复失败码，并且不向模型回退。
    void rejects(){
        // 断言核验并复用旧索引向量会抛出异常 ProductIndexReuseException。
        assertThatThrownBy(this::read).isInstanceOf(ProductIndexReuseException.class).satisfies(e->assertThat(((ProductIndexReuseException)e).failure()).isEqualTo(ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT));
        // 确认 model 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(model);}
    // 可复用向量只用于重建内容；库存、品牌等元数据仍从当前 SQL 刷新且不调用模型。
    @Test void validReuseRefreshesSqlMetadataWithoutCallingModel()throws Exception{
        // 修改测试状态 source.put("stockAvailable",false);，准备下一条断言所需的投影或观测条件。
        source.put("stockAvailable",false);
        // 修改测试状态 source.put("brandName","Old synthetic metadata");，准备下一条断言所需的投影或观测条件。
        source.put("brandName","Old synthetic metadata");
        // 复用测试准备步骤：组装可控的 ES 响应或预设 GET 返回，用于复现超时、版本或投影损坏。
        response(5,source);
        // 执行实时回读索引商品版本元数据并保存result，后续核对真实返回字段与当前场景预期。
        var result=read();
        // 断言库存可售标记（result.stockAvailable()）：为真。
        assertThat(result.stockAvailable()).isTrue();
        // 断言品牌名称（result.brandName()）：为空集合。
        assertThat(result.brandName()).isEmpty();
        // 确认 model 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(model);}
    // 正文输入、ES 外部版本或业务版本变化都使旧向量不可复用。
    @Test void changedTextAndExternalOrBusinessVersionsCannotReuse()throws Exception{
        // 修改测试状态 source.put("title","Other input");，准备下一条断言所需的投影或观测条件。
        source.put("title","Other input");
        // 复用测试准备步骤：组装可控的 ES 响应或预设 GET 返回，用于复现超时、版本或投影损坏。
        response(5,source);
        // 复用测试准备步骤：断言来源不再可信时使用固定修复失败码，并且不向模型回退。
        rejects();
        // 修改测试状态 source.put("title",product.title());，准备下一条断言所需的投影或观测条件。
        source.put("title",product.title());
        // 复用测试准备步骤：组装可控的 ES 响应或预设 GET 返回，用于复现超时、版本或投影损坏。
        response(6,source);
        // 复用测试准备步骤：断言来源不再可信时使用固定修复失败码，并且不向模型回退。
        rejects();
        // 修改测试状态 source.put("version",3);，准备下一条断言所需的投影或观测条件。
        source.put("version",3);
        // 复用测试准备步骤：组装可控的 ES 响应或预设 GET 返回，用于复现超时、版本或投影损坏。
        response(5,source);
        // 复用测试准备步骤：断言来源不再可信时使用固定修复失败码，并且不向模型回退。
        rejects();}
    // 缺失、错误维度、零或非有限向量导致复用失败，不能回退调用模型。
    @Test void absentWrongSizedZeroAndNonfiniteVectorsFailWithoutModel()throws Exception{
        // 修改测试状态 source.remove("embedding");，准备下一条断言所需的投影或观测条件。
        source.remove("embedding");
        // 复用测试准备步骤：组装可控的 ES 响应或预设 GET 返回，用于复现超时、版本或投影损坏。
        response(5,source);
        // 复用测试准备步骤：断言来源不再可信时使用固定修复失败码，并且不向模型回退。
        rejects();
        // 遍历 List<Double> vector:List.of(List.of(1.0),List.of(0.0,0.0),List.of(Double.POSITIVE_INFINITY,0.0),List.of(Double.MAX_VALUE,1.0))，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
        for(List<Double> vector:List.of(List.of(1.0),List.of(0.0,0.0),List.of(Double.POSITIVE_INFINITY,0.0),List.of(Double.MAX_VALUE,1.0))){
            // 修改测试状态 source.set("embedding",json.valueToTree(vector));，准备下一条断言所需的投影或观测条件。
            source.set("embedding",json.valueToTree(vector));
            // 复用测试准备步骤：组装可控的 ES 响应或预设 GET 返回，用于复现超时、版本或投影损坏。
            response(5,source);
            // 复用测试准备步骤：断言来源不再可信时使用固定修复失败码，并且不向模型回退。
            rejects();}}
    // 读取复用向量传输失败返回固定来源不可用码，不扩展为模型重算。
    @Test void transportFailureHasFixedCodeAndNoProviderFallback()throws Exception{
        // 预设读取响应或构造实时 ES GET 请求抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(client.get(org.mockito.ArgumentMatchers.<java.util.function.Function<GetRequest.Builder,co.elastic.clients.util.ObjectBuilder<GetRequest>>>any(),eq(JsonNode.class))).thenThrow(new java.io.IOException("synthetic upstream private detail"));
        // 断言核验并复用旧索引向量会抛出异常 ProductIndexReuseException。
        assertThatThrownBy(this::read).isInstanceOf(ProductIndexReuseException.class).hasMessage("REPAIR_SOURCE_UNAVAILABLE");
        // 确认 model 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(model);}
}
