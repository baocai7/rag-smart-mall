// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ElasticsearchClient，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入ElasticsearchException，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
// 引入ProductIndexMetadataReader，用于实时读取单个商品ES文档的标识、版本和状态。
import com.example.smartmall.search.domain.ProductIndexMetadataReader;
// 引入ProductSearchIndexContract，用于商品索引的命名、代际和向量维度契约。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入JsonNode，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入IOException，识别ES客户端传输失败。
import java.io.IOException;
// 引入集合，用于唯一性检查或固定值白名单。
import java.util.Set;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 实时GET单个商品的ES版本元数据，区分文档缺失、元数据非法和索引依赖故障。
public class ElasticsearchProductIndexMetadataReader implements ProductIndexMetadataReader {
    // 保存Elasticsearch客户端，由当前对象后续步骤读取。
    private final ElasticsearchClient client;

    // 注入ElasticsearchProductIndexMetadataReader所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ElasticsearchProductIndexMetadataReader(ElasticsearchClient client) { this.client = client; }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 读取实时索引元数据，或将SQL与ES双侧观察合并为诊断结果。
    public Observation read(ProductSearchIndexContract index, long productId) {
        // 在创建或访问正式商品索引前要求向量维度已经锁定。
        index.requireProvisionable();
        // 核验商品标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if (productId <= 0) { throw new IllegalArgumentException("Invalid product identity."); }
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 计算并保存业务标识，供当前步骤的后续校验或结果组装使用。
            String id = Long.toString(productId);
            // 实时读取明确物理代际中的单个文档，随后按版本和载荷检查结果，索引级404仍按依赖错误处理。
            var response = client.get(r -> r.index(index.physicalIndexName()).id(id).realtime(true)
                    // 只读取当前用途所需字段，搜索响应不返回原始向量或无关内部内容。
                    .sourceIncludes("productId","version","status"), JsonNode.class);
            // An index-level 404 is a dependency fault, not a missing document.
            // 根据实时GET明确区分文档不存在与已有文档；不能把网络或索引级故障当作文档缺失。
            if (!response.found()) { return new Observation(false,null,null,null,false); }
            // 取得来源文档或索引：从任务来源代际及固定维度构造源索引契约。
            JsonNode source = response.source();
            // 将商品或索引版本作为ES外部版本。
            Long external = response.version();
            // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
            if (source == null || !id.equals(response.id()) || !index.physicalIndexName().equals(response.index())
                    || !source.path("productId").isTextual() || !id.equals(source.path("productId").textValue())
                    || !source.path("version").isIntegralNumber() || !source.path("version").canConvertToLong()
                    || source.path("version").longValue()<0 || source.path("version").longValue()==Long.MAX_VALUE
                    || external==null || external<1 || !source.path("status").isTextual()
                    || !Set.of("ON_SALE","OFF_SALE").contains(source.path("status").textValue())) {
                // 返回Observation对象。
                return new Observation(true,null,null,null,false);
            }
            // 返回Observation对象。
            return new Observation(true,source.path("version").longValue(),external,
                    source.path("status").textValue(),true);
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        } catch (IOException | ElasticsearchException e) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Product document metadata could not be observed.");
        }
    }
}
