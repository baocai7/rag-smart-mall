// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ElasticsearchClient，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入ElasticsearchException，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
// 引入Feature，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch.indices.get.Feature;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入IOException，识别ES客户端传输失败。
import java.io.IOException;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 只读核验商品读别名的唯一代际、过滤条件和索引UUID，供诊断、发布与清理建立身份依据。
public class ElasticsearchProductIndexInventory implements ProductIndexInventory {
    // 保存Elasticsearch客户端，由当前对象后续步骤读取。
    private final ElasticsearchClient client;
    // 注入ElasticsearchProductIndexInventory所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ElasticsearchProductIndexInventory(ElasticsearchClient client){this.client=client;}
    // 核验读别名只有一个合法目标且保持既定过滤条件，再解析其索引代际。
    @Override public int readGeneration(ProductSearchIndexContract configured){
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 计算并保存当前业务处理结果，供当前步骤的后续校验或结果组装使用。
            var result=client.indices().getAlias(r->r.name(configured.readAlias())).result();
            // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
            if(result.size()!=1)throw unavailable();
            // 在已经核验唯一目标后取出真实物理索引与对应读别名定义，继续检查过滤和路由。
            var entry=result.entrySet().iterator().next();var alias=entry.getValue().aliases().get(configured.readAlias());
            // 检查读别名保持只读、唯一目标和固定上架过滤；不满足时不能安全切换或确认。
            if(alias==null||!Boolean.FALSE.equals(alias.isWriteIndex())||alias.routing()!=null||alias.indexRouting()!=null||alias.searchRouting()!=null)throw unavailable();
            // 读取别名过滤；必须是精确ON_SALE term且无大小写放宽，其他过滤不能冒充公开读契约。
            var filter=alias.filter();
            // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
            if(filter==null||!filter.isTerm()||Boolean.TRUE.equals(filter.term().caseInsensitive())||!"status".equals(filter.term().field())||!filter.term().value().isString()||!"ON_SALE".equals(filter.term().value().stringValue()))throw unavailable();
            // 要求物理名称属于当前部署的商品代际前缀，后缀再按规范正整数解析。
            String prefix=configured.indexPrefix()+"_product_v",name=entry.getKey();
            // 核验JSON字段名之间的约束，条件不满足时按当前分支拒绝或处理。
            if(!name.startsWith(prefix))throw unavailable();
            // 把已通过格式检查的number转换成数值，同时由异常分支处理溢出。
            String number=name.substring(prefix.length());
            // 按服务端固定格式校验输入，禁止非规范标识或无效值进入后续查询。
            if(!number.matches("[1-9][0-9]{0,9}"))throw unavailable();
            // 把已通过格式检查的索引代际转换成数值，同时由异常分支处理溢出。
            int generation=Integer.parseInt(number);
            // 检查向量元素有限、可表示为float32且不全为零，保证余弦检索输入有效。
            if(!new ProductSearchIndexContract(configured.indexPrefix(),generation,configured.embeddingDimensions()).physicalIndexName().equals(name))throw unavailable();
            // 返回索引代际。
            return generation;
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        }catch(IOException|ElasticsearchException|NumberFormatException e){throw unavailable();}
    }
    // 只读观察索引UUID、别名或发布指向，供后续身份和状态保护使用。
    @Override public Observation inspect(ProductSearchIndexContract index){
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 只读取明确物理索引的设置和别名，获取实际UUID与任何别名保护事实。
            var response=client.indices().get(r->r.index(index.physicalIndexName()).features(Feature.Aliases,Feature.Settings)).result();
            // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
            if(response.size()!=1||!response.containsKey(index.physicalIndexName()))throw unavailable();var state=response.get(index.physicalIndexName());
            // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
            if(state.settings()==null||state.settings().index()==null)throw unavailable();
            // 返回Observation对象。
            return new Observation(true,state.settings().index().uuid(),!state.aliases().isEmpty());
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        }catch(ElasticsearchException e){if(e.status()==404)return new Observation(false,null,false);
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw unavailable();}
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        catch(IOException e){throw unavailable();}
    }
    // 构造当前依赖不可用的固定异常，避免透传内部存储或网络信息。
    private IllegalStateException unavailable(){return new IllegalStateException("Product index inventory could not be confirmed.");}
}
