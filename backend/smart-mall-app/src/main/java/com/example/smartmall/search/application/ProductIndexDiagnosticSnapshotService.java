// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入CatalogProductIndexQueryService，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入ProductSearchIndexProvisioner，用于创建或核验商品索引代际及mapping，单独维护只读且仅含上架商品的读别名。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入*，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.*;
// 引入CurrentPrincipalProvider，取得当前登录主体并核验入口权限。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入DataAccessException，识别数据库访问或唯一约束故障并映射业务错误。
import org.springframework.dao.DataAccessException;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入TransactionException，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.TransactionException;
// 引入*，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.*;

/** Fresh SQL authorization and catalog/route facts, without Elasticsearch or model I/O. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 声明只读访问；在当前事务保持重复读取的一致视图；事务最长5秒。
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ,timeout=5)
// 仅从SQL读取商品诊断权限、业务状态、投影版本、路由及最近增量成功时间，形成供远程诊断复核的快照。
public class ProductIndexDiagnosticSnapshotService {
    // 保存当前业务的SQL存储端口，由当前对象后续步骤读取。
    private final ProductIndexDiagnosticRepository repository;
    // 保存商品目录事实查询服务，由当前对象后续步骤读取。
    private final CatalogProductIndexQueryService catalog;
    // 保存商品代际路由服务，由当前对象后续步骤读取。
    private final ProductIndexRoutingService routing;
    // 保存索引契约与代际管理服务，由当前对象后续步骤读取。
    private final ProductSearchIndexProvisioner indexes;
    // 保存当前登录主体提供者，由当前对象后续步骤读取。
    private final CurrentPrincipalProvider principals;

    // 注入ProductIndexDiagnosticSnapshotService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductIndexDiagnosticSnapshotService(ProductIndexDiagnosticRepository repository,
            // 声明或传递catalog（商品目录事实查询服务）、routing（商品代际路由服务），保持调用参数与当前业务范围一致。
            CatalogProductIndexQueryService catalog,ProductIndexRoutingService routing,
            // 声明或传递indexes（索引契约与代际管理服务）、principals（当前登录主体提供者），保持调用参数与当前业务范围一致。
            ProductSearchIndexProvisioner indexes,CurrentPrincipalProvider principals) {
        // 保存当前业务的SQL存储端口、商品目录事实查询服务、商品代际路由服务、索引契约与代际管理服务、当前登录主体提供者，供该对象后续业务步骤使用。
        this.repository=repository;
        // 保存商品目录事实查询服务、商品代际路由服务、索引契约与代际管理服务、当前登录主体提供者，供该对象后续业务步骤使用。
        this.catalog=catalog;
        // 保存商品代际路由服务、索引契约与代际管理服务、当前登录主体提供者，供该对象后续业务步骤使用。
        this.routing=routing;
        // 保存索引契约与代际管理服务、当前登录主体提供者，供该对象后续业务步骤使用。
        this.indexes=indexes;
        // 保存当前登录主体提供者，供该对象后续业务步骤使用。
        this.principals=principals;
    }

    // 使用独立短事务读取或提交当前事实；声明只读访问；使用读已提交隔离以观察已提交的权限撤销和状态更新；事务最长5秒。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 在短SQL事务中读取权限、当前目录状态及索引路由快照。
    public Snapshot load(long productId) {
        // 核验商品标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(productId<=0)throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid product identity.");
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 取得当前用户并核验实时权限，后续操作使用该主体并在返回前复核。
            long actor=actor();
            // 重新从SQL核验当前用户角色和权限，撤销后立即拒绝继续操作。
            if(!repository.mayRead(actor))throw denied();
            // 取得found：读取商品业务状态与版本事实，保留软删除标记用于诊断。
            var found=repository.product(productId);
            // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
            if(found.isEmpty()){recheck(actor);
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product was not found.");}
            // 取出已确认存在的任务或商品状态快照，后续在锁或二次核验下使用。
            var state=found.get();
            // 核验MySQL商品业务版本、已确认搜索投影版本之间的约束，条件不满足时按当前分支拒绝或处理。
            if(state.businessVersion()<0||state.businessVersion()==Long.MAX_VALUE||state.confirmedVersion()<0)
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalStateException("Invalid product version state.");
            // 计算并保存当前商品索引投影，供当前步骤的后续校验或结果组装使用。
            var projection=catalog.snapshot(productId).orElseThrow(()->new IllegalStateException("Product projection disappeared."));
            // 核验当前商品索引投影、商品或索引版本、MySQL商品业务版本之间的约束，条件不满足时按当前分支拒绝或处理。
            if(projection.version()!=state.businessVersion())throw new IllegalStateException("Product projection is inconsistent.");
            // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
            var configured=indexes.configuredContract();
            // 将Snapshot对象作为已验证目录或知识快照。
            var snapshot=new Snapshot(actor,configured,routing.resolve(configured),state,projection.product().isPresent(),
                    // 只统计商品增量索引任务的最近成功时间，不混用重建发布历史。
                    repository.lastIncrementalSuccessAt(productId));
            // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
            recheck(actor);
            // 返回已验证目录或知识快照。
            return snapshot;
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        } catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product index diagnostic is currently unavailable.");
        }
    }

    // 重新读取同一商品的SQL诊断快照并比较全部字段，发生权限、商品或路由变化时要求重试。
    public void confirm(Snapshot observed) {
        // 核验业务标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if(!load(observed.product().id()).equals(observed))
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new ApiException(ErrorCode.STATE_CONFLICT,"Product or index route changed during observation; retry.");
    }

    // 要求有效登录主体并取得正数用户ID。
    private long actor() {
        // 返回本步骤结果：要求有效登录主体并取得正数用户ID。
        return principals.current().filter(p->p.userId()>0)
                .orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
    }
    // 在读取或写入结果返回前再次核验主体与权限，及时识别操作期间发生的权限撤销。
    private void recheck(long actor) {
        // 重新从SQL核验当前用户角色和权限，撤销后立即拒绝继续操作。
        if(actor()!=actor||!repository.mayRead(actor))throw denied();
    }
    // 构造固定的无权限错误，避免暴露底层权限表细节。
    private ApiException denied() {
        // 返回ApiException对象。
        return new ApiException(ErrorCode.ACCESS_DENIED,"Current product index diagnostic permission is required.");
    }

    // SQL侧权限、路由与目录事实的观察快照，远程调用后再次确认未变。
    public record Snapshot(long actor,ProductSearchIndexContract configured,ProductIndexRoute route,
            // 声明或传递indexable（是否满足索引资格），保持调用参数与当前业务范围一致。
            ProductIndexDiagnosticRepository.ProductState product,boolean indexable,
            // 声明或传递lastIncrementalSuccessAt（最近增量索引成功时间），保持调用参数与当前业务范围一致。
            LocalDateTime lastIncrementalSuccessAt) { }
}
