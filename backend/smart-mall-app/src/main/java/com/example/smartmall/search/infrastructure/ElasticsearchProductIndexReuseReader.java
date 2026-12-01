// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ElasticsearchClient，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入JsonNode，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入ObjectMapper，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 引入函数式映射契约，传递投影构造逻辑。
import java.util.function.Function;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

/** Reuse only an exact current-version vector whose embedding inputs still match SQL. */
// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 读取精确版本的源向量，并与当前SQL构造的向量输入逐字段比较；不一致时拒绝复制且不调用模型。
public class ElasticsearchProductIndexReuseReader implements ProductIndexReuseReader {
    // 保存Elasticsearch客户端，由当前对象后续步骤读取。
    private final ElasticsearchClient client;
    // 将ObjectMapper对象作为JSON序列化与树形比较工具。
    private final ObjectMapper mapper=new ObjectMapper();
    // 注入ElasticsearchProductIndexReuseReader所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ElasticsearchProductIndexReuseReader(ElasticsearchClient client){this.client=client;}

    // 读取精确版本的源文档和向量，与当前SQL构造的向量输入比较后才允许复用。
    @Override public ProductIndexDocument readVerified(ProductSearchIndexContract source,String productId,long version,
            // 声明或传递expected（预期字段值或文档），保持调用参数与当前业务范围一致。
            Function<List<Double>,ProductIndexDocument> expected){
        // 在创建或访问正式商品索引前要求向量维度已经锁定。
        source.requireProvisionable();
        // 按服务端固定格式校验输入，禁止非规范标识或无效值进入后续查询。
        if(productId==null||!productId.matches("[1-9][0-9]*")||version<0||version==Long.MAX_VALUE)throw new IllegalArgumentException("Invalid vector reuse identity.");
        // 保存response，由当前对象后续步骤读取。
        final co.elastic.clients.elasticsearch.core.GetResponse<JsonNode> response;
        // 实时读取明确物理代际中的单个文档，随后按版本和载荷检查结果，索引级404仍按依赖错误处理。
        try{response=client.get(r->r.index(source.physicalIndexName()).id(productId),JsonNode.class);}
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        catch(Exception e){throw failure(ProductRebuildFailure.REPAIR_SOURCE_UNAVAILABLE);}
        // 根据实时GET明确区分文档不存在与已有文档；不能把网络或索引级故障当作文档缺失。
        if(!response.found()||response.source()==null||response.version()!=version+1)throw failure(ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT);
        // 取得实际读回字段值或文档：从任务来源代际及固定维度构造源索引契约。
        JsonNode actual=response.source(),vector=actual.path("embedding");
        // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
        if(!actual.path("version").isIntegralNumber()||!actual.path("version").canConvertToLong()||actual.path("version").longValue()!=version
                ||!vector.isArray()||vector.size()!=source.embeddingDimensions())throw failure(ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT);
        // 创建可追加的向量数值，按本步骤处理顺序收集数据。
        List<Double> values=new ArrayList<>();
        // 遍历向量元素，逐项处理并保持当前批次的业务约束。
        for(JsonNode value:vector){if(!value.isNumber()||!Double.isFinite(value.doubleValue()))throw failure(ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT);
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            values.add(value.doubleValue());}
        // 保存待写入或读回的搜索文档，由当前对象后续步骤读取。
        final ProductIndexDocument document;
        // 把已读回源向量交给基于当前SQL事实的组装函数，校验向量后重新形成目标文档。
        try{document=expected.apply(List.copyOf(values));}
        // 将格式、范围或契约校验失败转换为此入口约定的安全错误。
        catch(IllegalArgumentException e){throw failure(ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT);}
        // 计算并保存当前SQL事实构造的预期ES载荷，供当前步骤的后续校验或结果组装使用。
        JsonNode wanted=mapper.valueToTree(ProductIndexPayload.payload(document));
        // 遍历与向量输入有关的固定商品字段，逐项处理并保持当前批次的业务约束。
        for(String key:List.of("productId","productNo","status","version","title","subtitle","sellingPoints","description")){
            // 核验实际读回字段值或文档、当前SQL事实构造的预期ES载荷之间的约束，条件不满足时按当前分支拒绝或处理。
            if(!actual.has(key)||!ProductIndexPayload.equivalent(wanted.path(key),actual.path(key),false))throw failure(ProductRebuildFailure.REPAIR_SOURCE_NOT_CURRENT);
        }
        // 返回待写入或读回的搜索文档。
        return document;
    }
    // 把内部失败原因转换为可跨模块传播的固定异常或错误枚举。
    private ProductIndexReuseException failure(ProductRebuildFailure code){return new ProductIndexReuseException(code);}
}
