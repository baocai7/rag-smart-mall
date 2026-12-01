// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入CatalogProductProjectionSnapshot，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot;
// 引入EmbeddingDimensionMismatchException，调用文本向量服务或读取当前模型契约。
import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
// 引入EmbeddingQuotaExhaustedException，调用文本向量服务或读取当前模型契约。
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
// 引入ProductIndexDocument，用于公开商品搜索的不可变读模型，包含有效上架商品、SKU/类目摘要、聚合价格、库存提示与向量。
import com.example.smartmall.search.domain.ProductIndexDocument;
// 引入ProductIndexExecutionException，用于携带固定索引执行错误码的异常，避免将模型或传输层异常内容写入任务记录。
import com.example.smartmall.search.domain.ProductIndexExecutionException;
// 引入ProductIndexFailure，用于增量索引允许持久化的错误码，并明确哪些故障可以自动重试。
import com.example.smartmall.search.domain.ProductIndexFailure;
// 引入ProductIndexStore，用于支持版本防护的商品索引写入端口，区分实际应用、同版本重放和已被更新版本覆盖。
import com.example.smartmall.search.domain.ProductIndexStore;
// 引入ProductSearchIndexContract，用于商品索引的命名、代际和向量维度契约。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入ProductSearchIndexProvisioner，用于创建或核验商品索引代际及mapping，单独维护只读且仅含上架商品的读别名。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入Propagation，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Propagation;
// 引入Transactional，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Transactional;

/** Remote calls and read-back happen without any catalog/job database transaction. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 以当前商品快照写入搜索索引；存在在建代际时先写新代再写活跃代，并将模型或索引故障映射为固定任务错误码。
public class ProductIndexingService {
    // 保存物理索引和读别名管理服务，由当前对象后续步骤读取。
    private final ProductSearchIndexProvisioner provisioner;
    // 保存assembler，由当前对象后续步骤读取。
    private final ProductIndexAssembler assembler;
    // 保存当前索引读写端口，由当前对象后续步骤读取。
    private final ProductIndexStore store;
    // 保存商品代际路由服务，由当前对象后续步骤读取。
    private final ProductIndexRoutingService routing;
    // 保存已验证源向量读取端口，由当前对象后续步骤读取。
    private final com.example.smartmall.search.domain.ProductIndexReuseReader reuse;

    // 注入ProductIndexingService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductIndexingService(ProductSearchIndexProvisioner provisioner, ProductIndexAssembler assembler,
            // 声明或传递store（当前索引读写端口）、routing（商品代际路由服务）、reuse（已验证源向量读取端口），保持调用参数与当前业务范围一致。
            ProductIndexStore store, ProductIndexRoutingService routing, com.example.smartmall.search.domain.ProductIndexReuseReader reuse) {
        // 保存物理索引和读别名管理服务，供该对象后续业务步骤使用。
        this.provisioner = provisioner;
        // 保存assembler，供该对象后续业务步骤使用。
        this.assembler = assembler;
        // 保存当前索引读写端口，供该对象后续业务步骤使用。
        this.store = store;
        // 保存商品代际路由服务，供该对象后续业务步骤使用。
        this.routing = routing;
        // 保存已验证源向量读取端口，供该对象后续业务步骤使用。
        this.reuse = java.util.Objects.requireNonNull(reuse);
    }

    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation = Propagation.NEVER)
    // 写入当前目录快照，生成一次向量后按在建代际优先、活跃代际随后顺序双写。
    public VerifiedWrite write(CatalogProductProjectionSnapshot snapshot) {
        // 保存当前配置契约，由当前对象后续步骤读取。
        final ProductSearchIndexContract configured;
        // 保存route，由当前对象后续步骤读取。
        final com.example.smartmall.search.domain.ProductIndexRoute route;
        // 保存active，由当前对象后续步骤读取。
        final ProductSearchIndexContract active;
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            configured = provisioner.configuredContract();
            // 读取当前活跃及在建索引代际，后续写入遵循同一份路由快照。
            route = routing.resolve(configured);
            // 在数据库事务外读取配置和路由，确保当前活跃物理代际已建立且mapping合法。
            active = provisioner.provisionVersion(route.activeGeneration());
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        } catch (RuntimeException exception) { throw failure(ProductIndexFailure.INDEX_UNAVAILABLE); }
        // 初始化building为null，后续仅在对应步骤得到确认后更新。
        ProductSearchIndexContract building = null;
        // 有在建代际时尝试准备；只允许放弃尚未进入发布的失败在建任务，活跃索引写入仍必须成功。
        if (route.buildingGeneration() != null) {
            // 传递在建代际，用于当前结果组装或下一步核验。
            try { building = provisioner.provisionVersion(route.buildingGeneration()); }
            // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
            catch (RuntimeException exception) {
                // 核验商品代际路由服务、当前配置契约之间的约束，条件不满足时按当前分支拒绝或处理。
                if (!routing.abandonUnpublishedBuilding(configured, route)) throw failure(ProductIndexFailure.INDEX_UNAVAILABLE);
            }
        }
        // Generate one vector, then write the building generation first. Any update
        // visible in the old active generation has therefore also reached the new one.
        // 取得待写入或读回的搜索文档：从可搜索商品目录投影生成一次文本向量，再汇总为满足契约的搜索文档。
        var document = assemble(snapshot, active.embeddingDimensions());
        // 只有在建目标仍有效时才先写该代际，保证旧活跃代可见的更新也已到达新代。
        if (building != null) {
            // 先将同一份当前投影写入在建代际，不重复调用模型。
            try { writeTo(building, snapshot, document); }
            // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
            catch (ProductIndexExecutionException exception) {
                // 只有索引不可用且能原子放弃尚未发布的在建任务时才继续；其他错误不能被忽略。
                if (exception.failure() != ProductIndexFailure.INDEX_UNAVAILABLE
                        // 放弃在建代际失败说明其状态可能已变化，此时必须保留原错误并停止双写。
                        || !routing.abandonUnpublishedBuilding(configured, route)) throw exception;
            }
        }
        // 最后写入活跃代际，并返回该写入经过版本核验的结果。
        return writeTo(active, snapshot, document);
    }

    /** Background rebuild target only; admission, lease and cost checks belong to its executor. */
    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation = Propagation.NEVER)
    // 面向后台重建的指定目标代际写入当前商品投影。
    public VerifiedWrite writeInto(CatalogProductProjectionSnapshot snapshot, int generation) {
        // 保存索引契约，由当前对象后续步骤读取。
        final ProductSearchIndexContract contract;
        // 重建只为指定目标代际准备索引，不在此调用中切换读别名。
        try { contract = provisioner.provisionVersion(generation); }
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        catch (RuntimeException exception) { throw failure(ProductIndexFailure.INDEX_UNAVAILABLE); }
        // 返回本步骤结果：面向后台重建的指定目标代际写入当前商品投影。
        return writeTo(contract, snapshot, assemble(snapshot, contract.embeddingDimensions()));
    }

    /** Copy current SQL metadata and a verified same-contract source vector, without model calls. */
    // 禁止在现有数据库事务内执行，避免网络或模型调用长期持锁。
    @Transactional(propagation = Propagation.NEVER)
    // 复用已发布源代际中与当前SQL版本和向量输入一致的向量，写入修复目标代际。
    public VerifiedWrite reuseInto(CatalogProductProjectionSnapshot snapshot,int sourceGeneration,int targetGeneration){
        // 分别保存已经验证的修复来源契约和准备好的目标契约。
        final ProductSearchIndexContract source,target;
        // 源代际只验证、不补建；目标代际允许按当前契约创建。
        try{source=provisioner.verifyVersion(sourceGeneration);
            // 取得target：保留当前部署命名空间与维度，为指定的新代际建立并核验索引。
            target=provisioner.provisionVersion(targetGeneration);}
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        catch(RuntimeException exception){throw new com.example.smartmall.search.domain.ProductIndexReuseException(
                // 任何源/目标准备异常均记录修复源不可用，禁止继续复制未知向量。
                com.example.smartmall.search.domain.ProductRebuildFailure.REPAIR_SOURCE_UNAVAILABLE);}
        // 取得待写入或读回的搜索文档：读取商品业务状态与版本事实，保留软删除标记用于诊断。
        var document=snapshot.product().isEmpty()?null:reuse.readVerified(source,Long.toString(snapshot.productId()),snapshot.version(),
                // 传递索引向量维度，用于当前结果组装或下一步核验。
                vector->assembler.assembleWithVector(snapshot.product().orElseThrow(),target.embeddingDimensions(),vector));
        // 返回本步骤结果：复用已发布源代际中与当前SQL版本和向量输入一致的向量，写入修复目标代际。
        return writeTo(target,snapshot,document);
    }

    // 从可搜索商品目录投影生成一次文本向量，再汇总为满足契约的搜索文档。
    private ProductIndexDocument assemble(CatalogProductProjectionSnapshot snapshot, int dimensions) {
        // 初始化待写入或读回的搜索文档为null，后续仅在对应步骤得到确认后更新。
        ProductIndexDocument document = null;
        // 核验已验证目录或知识快照之间的约束，条件不满足时按当前分支拒绝或处理。
        if (snapshot.product().isPresent()) {
            // 当前商品可索引时才生成向量，异常分类为模型限额、额度、维度、文档或模型不可用。
            try { document = assembler.assemble(snapshot.product().orElseThrow(), dimensions); }
            // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
            catch (com.example.smartmall.shared.error.RateLimitException exception) {
                // 将当前不满足的执行前提映射为固定失败码，禁止确认成功。
                throw failure(ProductIndexFailure.MODEL_DAILY_CALL_LIMIT);
            }
            // 模型额度耗尽时记录固定额度原因，按已有策略降级或停止付费处理。
            catch (EmbeddingQuotaExhaustedException exception) { throw failure(ProductIndexFailure.MODEL_QUOTA_EXHAUSTED); }
            // 模型返回维度与锁定契约不符，记录维度错误而不写入错误向量。
            catch (EmbeddingDimensionMismatchException exception) {
                // 将当前不满足的执行前提映射为固定失败码，禁止确认成功。
                throw failure(ProductIndexFailure.EMBEDDING_DIMENSION_MISMATCH);
            }
            // 将格式、范围或契约校验失败转换为此入口约定的安全错误。
            catch (IllegalArgumentException exception) { throw failure(ProductIndexFailure.INVALID_PRODUCT_DOCUMENT); }
            // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
            catch (RuntimeException exception) { throw failure(ProductIndexFailure.EMBEDDING_UNAVAILABLE); }
        }
        // 返回待写入或读回的搜索文档。
        return document;
    }

    // 按商品当前是否可索引选择upsert或持久墓碑，并返回经过写入端核验的业务版本与结果。
    private VerifiedWrite writeTo(ProductSearchIndexContract contract, CatalogProductProjectionSnapshot snapshot,
            // 声明或传递document（待写入或读回的搜索文档），保持调用参数与当前业务范围一致。
            ProductIndexDocument document) {
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 计算并保存本次操作结果，供当前步骤的后续校验或结果组装使用。
            var outcome = document == null
                    ? store.delete(contract, Long.toString(snapshot.productId()), snapshot.version())
                    // 商品仍可索引则upsert，否则由另一分支写当前版本的下架墓碑。
                    : store.upsert(contract, document);
            // 返回VerifiedWrite对象。
            return new VerifiedWrite(snapshot.version(), outcome);
        // 将格式、范围或契约校验失败转换为此入口约定的安全错误。
        } catch (IllegalArgumentException exception) { throw failure(ProductIndexFailure.INVALID_PRODUCT_DOCUMENT); }
        // 当前步骤失败时走既定失败处理，避免把尚未确认的远程或数据库结果标记为成功。
        catch (RuntimeException exception) {
            // 将当前不满足的执行前提映射为固定失败码，禁止确认成功。
            throw failure(ProductIndexFailure.INDEX_UNAVAILABLE);
        }
    }

    // 把内部失败原因转换为可跨模块传播的固定异常或错误枚举。
    private ProductIndexExecutionException failure(ProductIndexFailure failure) {
        // 返回携带固定索引执行错误码的异常对象。
        return new ProductIndexExecutionException(failure);
    }

    // 已经写入并核验的索引版本或商品版本确认信息。
    public record VerifiedWrite(long version, ProductIndexStore.WriteOutcome outcome) { }
}
