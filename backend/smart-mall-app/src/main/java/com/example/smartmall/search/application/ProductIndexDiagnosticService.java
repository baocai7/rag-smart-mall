// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入*，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.*;
// 引入Clock，表达UTC业务时间、日期范围或持续时间。
import java.time.Clock;
// 引入Instant，表达UTC业务时间、日期范围或持续时间。
import java.time.Instant;
// 引入DataAccessException，识别数据库访问或唯一约束故障并映射业务错误。
import org.springframework.dao.DataAccessException;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入TransactionException，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.TransactionException;
// 引入*，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.*;

// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
@Transactional(propagation=Propagation.NEVER)
// 对比商品业务版本、已确认投影版本和实时ES文档版本；观察前后复核索引UUID、读代际和SQL快照。
public class ProductIndexDiagnosticService {
    // 保存带最新权限的SQL快照服务，由当前对象后续步骤读取。
    private final ProductIndexDiagnosticSnapshotService snapshots;
    // 保存ES索引身份观察端口，由当前对象后续步骤读取。
    private final ProductIndexInventory inventory;
    // 保存完整知识版本分块列表，由当前对象后续步骤读取。
    private final ProductIndexMetadataReader documents;
    // 保存可注入时钟，由当前对象后续步骤读取。
    private final Clock clock;

    // 注入ProductIndexDiagnosticService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductIndexDiagnosticService(ProductIndexDiagnosticSnapshotService snapshots,
            // 声明或传递inventory（ES索引身份观察端口）、documents（完整知识版本分块列表）、clock（可注入时钟），保持调用参数与当前业务范围一致。
            ProductIndexInventory inventory,ProductIndexMetadataReader documents,Clock clock) {
        // 保存带最新权限的SQL快照服务、ES索引身份观察端口、完整知识版本分块列表、可注入时钟，供该对象后续业务步骤使用。
        this.snapshots=snapshots;
        // 保存ES索引身份观察端口、完整知识版本分块列表、可注入时钟，供该对象后续业务步骤使用。
        this.inventory=inventory;
        // 保存完整知识版本分块列表、可注入时钟，供该对象后续业务步骤使用。
        this.documents=documents;
        // 保存可注入时钟，供该对象后续业务步骤使用。
        this.clock=clock;
    }

    // 读取实时索引元数据，或将SQL与ES双侧观察合并为诊断结果。
    public Diagnostic read(long productId) {
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 取得sql：在短SQL事务中读取权限、当前目录状态及索引路由快照。
            var sql=snapshots.load(productId);
            // 将商品索引的命名、代际和向量维度契约对象作为active。
            var active=new ProductSearchIndexContract(sql.configured().indexPrefix(),sql.route().activeGeneration(),
                    // 传递索引向量维度，用于当前结果组装或下一步核验。
                    sql.route().embeddingDimensions());
            // 确认本次观察期间读别名仍指向预期代际，否则要求重试。
            requireReadGeneration(sql.configured(),active.version());
            // 取得before：只读观察索引UUID、别名或发布指向，供后续身份和状态保护使用。
            var before=inventory.inspect(active);
            // 按本次实时观察区分目标存在与缺失，再应用相应身份核验或对账路径。
            if(!before.present())throw new IllegalStateException("Active index is unavailable.");
            // 取得待写入或读回的搜索文档：读取实时索引元数据，或将SQL与ES双侧观察合并为诊断结果。
            var document=documents.read(active,productId);
            // 核验ES索引身份观察端口之间的约束，条件不满足时按当前分支拒绝或处理。
            if(!before.equals(inventory.inspect(active)))throw conflict();
            // 确认本次观察期间读别名仍指向预期代际，否则要求重试。
            requireReadGeneration(sql.configured(),active.version());
            // 在租约及当前事实仍有效时提交确认，避免把过期观察结果写成成功。
            snapshots.confirm(sql);
            // 取得product：读取商品业务状态与版本事实，保留软删除标记用于诊断。
            var product=sql.product();
            // 返回Diagnostic对象。
            return new Diagnostic(Long.toString(productId),product.status(),product.deleted(),sql.indexable(),
                    // 传递MySQL商品业务版本、已确认搜索投影版本，用于当前结果组装或下一步核验。
                    Long.toString(product.businessVersion()),Long.toString(product.confirmedVersion()),
                    // 传递商品或索引版本、路由修订号、索引实例UUID，用于当前结果组装或下一步核验。
                    active.version(),sql.route().revision(),active.physicalIndexName(),before.indexUuid(),
                    // 传递索引或文档是否存在、文档携带的业务版本、ES外部版本、当前状态，用于当前结果组装或下一步核验。
                    document.present(),text(document.sourceVersion()),text(document.externalVersion()),document.status(),
                    // 按文档缺失、元数据、外部版本、业务版本和上架状态生成诊断结论。
                    comparison(sql,document),sql.lastIncrementalSuccessAt(),clock.instant());
        // 保留已明确分类的业务错误，避免统一包装时丢失权限或状态冲突语义。
        } catch(ApiException e) { throw e; }
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        catch(DataAccessException|TransactionException|IllegalArgumentException|IllegalStateException e) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product index diagnostic is currently unavailable.");
        }
    }

    // 确认本次观察期间读别名仍指向预期代际，否则要求重试。
    private void requireReadGeneration(ProductSearchIndexContract configured,int expected) {
        // 确认读别名仍指向观察的代际，防止切代期间将不同索引的事实混在一起。
        if(inventory.readGeneration(configured)!=expected)throw conflict();
    }

    // 按文档缺失、元数据、外部版本、业务版本和上架状态生成诊断结论。
    private String comparison(ProductIndexDiagnosticSnapshotService.Snapshot sql,ProductIndexMetadataReader.Observation doc) {
        // 按本次实时观察区分目标存在与缺失，再应用相应身份核验或对账路径。
        if(!doc.present())return sql.indexable()?"MISSING_DOCUMENT":"ABSENT_NOT_INDEXABLE";
        // 元数据非法时返回INVALID_DOCUMENT诊断，避免继续比较不可信版本。
        if(!doc.validMetadata())return "INVALID_DOCUMENT";
        // 核对ES源业务版本与external版本关系；external必须等于业务版本加1。
        if(doc.externalVersion()!=doc.sourceVersion()+1)return "VERSION_CONFLICT";
        // 核对ES源业务版本与external版本关系；external必须等于业务版本加1。
        if(doc.sourceVersion()<sql.product().businessVersion())return "ES_BEHIND";
        // 核对ES源业务版本与external版本关系；external必须等于业务版本加1。
        if(doc.sourceVersion()>sql.product().businessVersion())return "ES_AHEAD";
        // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
        if(!doc.status().equals(sql.indexable()?"ON_SALE":"OFF_SALE"))return "STATE_MISMATCH";
        // 返回本步骤结果：按文档缺失、元数据、外部版本、业务版本和上架状态生成诊断结论。
        return "VERSION_MATCH";
    }
    // 声明或传递value（待校验值），保持调用参数与当前业务范围一致。
    private String text(Long value) { return value==null?null:Long.toString(value); }
    // 构造状态已变化错误，提示调用方刷新当前预览或任务后重试。
    private ApiException conflict() { return new ApiException(ErrorCode.STATE_CONFLICT,"Product index identity or read generation changed; retry."); }

    // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexDiagnostic")
    // 聚合SQL业务事实与ES实时观察的商品索引诊断视图。
    public record Diagnostic(String productId,String productStatus,boolean deleted,boolean expectedSearchable,
            // 声明或传递businessVersion（MySQL商品业务版本）、confirmedProjectionVersion（已确认搜索投影版本）、activeGeneration（当前活跃代际）、routingRevision（路由修订号），保持调用参数与当前业务范围一致。
            String businessVersion,String confirmedProjectionVersion,int activeGeneration,long routingRevision,
            // 声明或传递physicalIndex（物理索引名称）、indexUuid（索引实例UUID）、documentPresent（ES文档是否存在），保持调用参数与当前业务范围一致。
            String physicalIndex,String indexUuid,boolean documentPresent,String esSourceVersion,
            // 声明或传递comparison（SQL与ES版本比较结论），保持调用参数与当前业务范围一致。
            String esExternalVersion,String esDocumentStatus,String comparison,
            // 声明或传递lastIncrementalSuccessAt（最近增量索引成功时间）、observedAt（观察时间），保持调用参数与当前业务范围一致。
            java.time.LocalDateTime lastIncrementalSuccessAt,Instant observedAt) { }
}
