// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ElasticsearchClient，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入ElasticsearchException，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入IOException，识别ES客户端传输失败。
import java.io.IOException;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

/** Exact-name removal, with fresh identity/alias guards and post-delete absence observation. */
// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 只删除精确物理索引，操作前核对UUID、别名和读代际，操作后再次观察缺失才确认结果。
public class ElasticsearchProductIndexRemoval implements ProductIndexRemoval {
    // 保存Elasticsearch客户端，由当前对象后续步骤读取。
    private final ElasticsearchClient client;
    // 保存ES索引身份观察端口，由当前对象后续步骤读取。
    private final ProductIndexInventory inventory;
    // 保存索引契约与代际管理服务，由当前对象后续步骤读取。
    private final ProductSearchIndexProvisioner indexes;
    // 注入ElasticsearchProductIndexRemoval所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ElasticsearchProductIndexRemoval(ElasticsearchClient client,ProductIndexInventory inventory,ProductSearchIndexProvisioner indexes){this.client=client;
        // 保存ES索引身份观察端口、索引契约与代际管理服务，供该对象后续业务步骤使用。
        this.inventory=inventory;
        // 保存索引契约与代际管理服务，供该对象后续业务步骤使用。
        this.indexes=indexes;}
    // 对精确物理索引及UUID进行最后身份防护，删除后重新观察确认缺失。
    @Override public Result remove(ProductSearchIndexContract index,String uuid){
        // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
        var configured=indexes.configuredContract();
        // 核验当前配置契约、部署索引命名空间、目标索引契约、商品或索引版本之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!configured.indexPrefix().equals(index.indexPrefix())||index.version()==configured.version())throw new ProductIndexRemoval.Protected();
        // 核对目标仍是原授权UUID且未挂接受保护别名，避免同名索引重建后误操作新实例。
        if(uuid==null||!uuid.matches("[A-Za-z0-9_-]{1,128}"))throw new IllegalArgumentException("Invalid cleanup UUID.");
        // 取得current：只读观察索引UUID、别名或发布指向，供后续身份和状态保护使用。
        var current=inventory.inspect(index);
        // 按本次实时观察区分目标存在与缺失，再应用相应身份核验或对账路径。
        if(!current.present())return Result.ABSENT_CONFIRMED;
        // 确认读别名仍指向观察的代际，防止切代期间将不同索引的事实混在一起。
        if(!uuid.equals(current.indexUuid())||current.hasAliases()||inventory.readGeneration(configured)==index.version())throw new ProductIndexRemoval.Protected();
        // 初始化acknowledged为false，后续仅在对应步骤得到确认后更新。
        boolean acknowledged=false;
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try{
            // 核验Elasticsearch客户端、SQL结果行或候选复核结果、目标索引契约之间的约束，条件不满足时按当前分支拒绝或处理。
            if(!client.indices().delete(r->r.index(index.physicalIndexName())).acknowledged())throw unavailable();
            // 初始化acknowledged为true，后续仅在对应步骤得到确认后更新。
            acknowledged=true;
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        }catch(ElasticsearchException e){if(e.status()!=404)throw unavailable();}
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        catch(IOException e){throw unavailable();}
        // 取得after：只读观察索引UUID、别名或发布指向，供后续身份和状态保护使用。
        var after=inventory.inspect(index);
        // 按本次实时观察区分目标存在与缺失，再应用相应身份核验或对账路径。
        if(after.present()){if(!uuid.equals(after.indexUuid()))throw new ProductIndexRemoval.Protected();
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw unavailable();}
        // 返回本步骤结果：对精确物理索引及UUID进行最后身份防护，删除后重新观察确认缺失。
        return acknowledged?Result.DELETE_CONFIRMED:Result.ABSENT_CONFIRMED;
    }
    // 构造当前依赖不可用的固定异常，避免透传内部存储或网络信息。
    private IllegalStateException unavailable(){return new IllegalStateException("Product index deletion outcome is not confirmed.");}
}
