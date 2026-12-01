// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ElasticsearchClient，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入ElasticsearchException，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
// 引入AliasDefinition，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch.indices.AliasDefinition;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入JsonNode，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入IOException，识别ES客户端传输失败。
import java.io.IOException;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

/** One configured namespace; remove requires the old alias to exist, fencing late duplicate switches. */
// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 核验目标代际契约及逐商品最低版本覆盖，以原子别名操作从源代切换到目标代；移除源别名必须确实存在。
public class ElasticsearchProductIndexPublication implements ProductIndexPublication {
    // 保存Elasticsearch客户端，由当前对象后续步骤读取。
    private final ElasticsearchClient client;
    // 保存索引契约与代际管理服务，由当前对象后续步骤读取。
    private final ProductSearchIndexProvisioner indexes;
    // 注入ElasticsearchProductIndexPublication所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ElasticsearchProductIndexPublication(ElasticsearchClient client,ProductSearchIndexProvisioner indexes){this.client=client;
        // 保存索引契约与代际管理服务，供该对象后续业务步骤使用。
        this.indexes=indexes;}
    // 只读观察索引UUID、别名或发布指向，供后续身份和状态保护使用。
    @Override public AliasState inspect(ProductRebuildJob job){
        // 取得target：从任务固定信息生成目标代际契约，并拒绝不属于当前部署的命名空间。
        var target=target(job);
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 计算并保存当前业务处理结果，供当前步骤的后续校验或结果组装使用。
            var result=client.indices().getAlias(r->r.name(target.readAlias())).result();
            // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
            if(result.size()!=1)return AliasState.CONFLICT;
            // 在已经核验唯一目标后取出真实物理索引与对应读别名定义，继续检查过滤和路由。
            var entry=result.entrySet().iterator().next();var alias=entry.getValue().aliases().get(target.readAlias());
            // 检查读别名保持只读、唯一目标和固定上架过滤；不满足时不能安全切换或确认。
            if(!valid(alias))return AliasState.CONFLICT;
            // 读别名已经位于目标代际，表示之前的切换已生效，进入结果对账路径。
            if(entry.getKey().equals(target.physicalIndexName()))return AliasState.TARGET;
            // 读别名仍位于预期源代际，尚可在最新核验后申请切换。
            if(entry.getKey().equals(source(job).physicalIndexName()))return AliasState.SOURCE;
            // 返回本步骤结果：只读观察索引UUID、别名或发布指向，供后续身份和状态保护使用。
            return AliasState.CONFLICT;
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        }catch(ElasticsearchException e){if(e.status()==404)return AliasState.CONFLICT;
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw unavailable();}
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        catch(IOException e){throw unavailable();}
    }
    // 检查已经构建的目标代际确实存在且符合任务固定的索引契约。
    @Override public void verifyTarget(ProductRebuildJob job){
        // 取得target：从任务固定信息生成目标代际契约，并拒绝不属于当前部署的命名空间。
        var target=target(job);
        // 取得实际读回字段值或文档：只验证已存在的目标代际，不补建缺失的已构建索引。
        var actual=indexes.verifyVersion(job.targetGeneration());
        // 核验实际读回字段值或文档之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!actual.equals(target))throw new IllegalStateException("Product publication contract changed.");
    }
    // 逐条检查目标索引包含要求的最低业务版本、外部版本和可搜索状态。
    @Override public boolean covers(ProductRebuildJob job,List<Requirement> requirements){
        // 取得target：从任务固定信息生成目标代际契约，并拒绝不属于当前部署的命名空间。
        var target=target(job);
        // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
        if(requirements==null||requirements.size()>100)throw new IllegalArgumentException("Invalid coverage page.");
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(requirements.isEmpty())return true;
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 按当前有界批次文档ID批量实时读回，逐项核验返回位置、标识及内容。
            var result=client.mget(r->r.index(target.physicalIndexName()).ids(requirements.stream().map(v->Long.toString(v.productId())).toList()).realtime(true),JsonNode.class).docs();
            // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
            if(result.size()!=requirements.size())return false;
            // 按原有顺序逐项处理，保留批次对应关系或从1开始的排名。
            for(int i=0;i<requirements.size();i++){
                // 根据当前标识或批次位置取得item，供资格或一致性核验。
                var item=result.get(i);var required=requirements.get(i);
                // 根据实时GET明确区分文档不存在与已有文档；不能把网络或索引级故障当作文档缺失。
                if(!item.isResult()||!item.result().found()||item.result().source()==null)return false;
                // 取得批量读回的文档、正文和业务版本字段，用同一结果核验发布覆盖。
                var doc=item.result();
                // 取得来源文档或索引：从任务来源代际及固定维度构造源索引契约。
                var source=doc.source();
                // 计算并保存商品或索引版本，供当前步骤的后续校验或结果组装使用。
                var version=source.get("version");
                // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
                if(!Long.toString(required.productId()).equals(doc.id())||!Long.toString(required.productId()).equals(source.path("productId").asText())
                        ||version==null||!version.isIntegralNumber()||!version.canConvertToLong())return false;
                // 业务版本至少覆盖清单要求、不能达到long最大值，ES external版本必须恰好为业务版本加1。
                long v=version.longValue();
                // 先区分缺失值与已提供值，仅对已提供的可选条件执行后续处理。
                if(v<required.minimumVersion()||v==Long.MAX_VALUE||doc.version()==null||doc.version()!=v+1)return false;
                // 计算并保存当前状态，供当前步骤的后续校验或结果组装使用。
                String status=source.path("status").asText();
                // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
                if(!List.of("ON_SALE","OFF_SALE").contains(status))return false;
                // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
                if(v==required.minimumVersion()&&required.indexable()!=null&&!status.equals(required.indexable()?"ON_SALE":"OFF_SALE"))return false;
                // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
                if("ON_SALE".equals(status)&&(!source.path("embedding").isArray()||source.path("embedding").size()!=job.embeddingDimensions()))return false;
            }
            // 返回肯定结果。
            return true;
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        }catch(IOException|ElasticsearchException e){throw unavailable();}
    }
    // 原子移除源代读别名并绑定目标代；源别名必须仍存在，用于拒绝迟到的重复切换。
    @Override public void switchAlias(ProductRebuildJob job){
        // 取得target：从任务固定信息生成目标代际契约，并拒绝不属于当前部署的命名空间。
        var target=target(job);
        // 取得来源文档或索引：从任务来源代际及固定维度构造源索引契约。
        var source=source(job);
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 提交同一次原子别名变更，只有完整核验和当前许可都通过后才调用。
            var response=client.indices().updateAliases(r->r
                    // 明确此次ES请求的物理索引或已发布读别名，避免通配符扩大访问范围。
                    .actions(a->a.remove(v->v.index(source.physicalIndexName()).alias(target.readAlias()).mustExist(true)))
                    // 明确此次ES请求的物理索引或已发布读别名，避免通配符扩大访问范围。
                    .actions(a->a.add(v->v.index(target.physicalIndexName()).alias(target.readAlias()).isWriteIndex(false)
                            // 过滤缺失或不符合当前条件的数据，避免非法投影进入最终结果。
                            .filter(q->q.term(t->t.field("status").value("ON_SALE"))))));
            // 别名变更未获得确认时不能报告发布成功，保留不确定结果供恢复对账。
            if(!response.acknowledged())throw unavailable();
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        }catch(IOException|ElasticsearchException e){throw unavailable();}
    }
    // 从任务固定信息生成目标代际契约，并拒绝不属于当前部署的命名空间。
    private ProductSearchIndexContract target(ProductRebuildJob job){
        // 核验索引契约与代际管理服务、部署索引命名空间、当前已读取的重建任务快照、索引命名空间之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!indexes.configuredContract().indexPrefix().equals(job.namespace()))throw new IllegalArgumentException("Publication namespace does not belong to this deployment.");
        // 返回商品索引的命名、代际和向量维度契约对象。
        return new ProductSearchIndexContract(job.namespace(),job.targetGeneration(),job.embeddingDimensions());
    }
    // 从任务来源代际及固定维度构造源索引契约。
    private ProductSearchIndexContract source(ProductRebuildJob job){return new ProductSearchIndexContract(job.namespace(),job.sourceGeneration(),job.embeddingDimensions());}
    // 检查读别名是只读、无自定义路由且只筛选上架商品。
    private boolean valid(AliasDefinition alias){
        // 检查读别名保持只读、唯一目标和固定上架过滤；不满足时不能安全切换或确认。
        if(alias==null||!Boolean.FALSE.equals(alias.isWriteIndex())||alias.routing()!=null||alias.indexRouting()!=null||alias.searchRouting()!=null)return false;
        // 读取别名过滤；必须是精确ON_SALE term且无大小写放宽，其他过滤不能冒充公开读契约。
        var filter=alias.filter();
        // 传递当前字段名称或值，用于当前结果组装或下一步核验。
        return filter!=null&&filter.isTerm()&&!Boolean.TRUE.equals(filter.term().caseInsensitive())&&"status".equals(filter.term().field())
                &&filter.term().value().isString()&&"ON_SALE".equals(filter.term().value().stringValue());
    }
    // 构造当前依赖不可用的固定异常，避免透传内部存储或网络信息。
    private IllegalStateException unavailable(){return new IllegalStateException("Product publication dependency could not be confirmed.");}
}
