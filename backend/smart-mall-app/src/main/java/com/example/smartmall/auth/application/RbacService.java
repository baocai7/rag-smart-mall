// 声明角色权限所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 AuthorizationSnapshot：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AuthorizationSnapshot;
// 引入 RbacCache：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.RbacCache;
// 引入 RbacRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.RbacRepository;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 Logger：记录后台处理或依赖故障的诊断日志。
import org.slf4j.Logger;
// 引入 LoggerFactory：记录后台处理或依赖故障的诊断日志。
import org.slf4j.LoggerFactory;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;
// 引入 TransactionSynchronization：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.support.TransactionSynchronization;
// 引入 TransactionSynchronizationManager：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.support.TransactionSynchronizationManager;

// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 权限快照服务：缓存未命中时从数据库加载有效用户授权；角色变更时在当前阶段与事务提交后分别使缓存失效。
public class RbacService {

    // 约定 LOG：本实现的诊断日志入口。
    private static final Logger LOG = LoggerFactory.getLogger(RbacService.class);

    // 声明角色权限数据仓储依赖，由构造器注入后供业务使用。
    private final RbacRepository repository;
    // 声明权限快照缓存依赖，由构造器注入后供业务使用。
    private final RbacCache cache;

    // 通过构造器接收角色权限所需依赖，并保存供后续业务调用。
    public RbacService(RbacRepository repository, RbacCache cache) {
        // 保存角色权限数据仓储依赖或配置，供实例方法复用。
        this.repository = repository;
        // 保存权限快照缓存依赖或配置，供实例方法复用。
        this.cache = cache;
    }

    // 优先取得缓存权限；未命中时加载数据库中的有效用户及角色权限。
    public Optional<AuthorizationSnapshot> findActiveAuthorization(long userId) {
        // 先读取该用户的短期权限快照，命中时免去本次数据库加载。
        Optional<AuthorizationSnapshot> cached = cache.find(userId);
        // 若cached中存在可用值，进入此分支处理。
        if (cached.isPresent()) {
            // 返回cached。
            return cached;
        }

        // 缓存未命中时查询数据库中的有效用户、有效角色及权限关系。
        Optional<AuthorizationSnapshot> loaded = repository.findActiveAuthorization(userId);
        // 仅把实际存在的有效授权快照写回缓存，不缓存不存在用户的占位权限。
        loaded.ifPresent(cache::put);
        // 返回loaded。
        return loaded;
    }

    // 使用户权限快照缓存失效。
    public void invalidate(long userId) {
        // 删除该用户的权限快照；角色变更路径还会在提交后再次清理，处理提交前的旧值回填。
        cache.invalidate(userId);
    }

    // 先失效权限缓存，再注册提交后回调以处理事务期间的旧值回填。
    public void invalidateForCommittedChange(long userId) {
        // 删除该用户的权限快照；角色变更路径还会在提交后再次清理，处理提交前的旧值回填。
        cache.invalidate(userId);
        // 若当前没有可注册提交后回调的事务同步上下文，进入此分支处理。
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            // 当前条件下无需后续处理，直接结束本次调用。
            return;
        }
        // 注册事务同步回调，在数据库提交后再次使权限缓存失效。
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            // 实现接口或父类约定的方法，保持调用方使用统一契约。
            @Override
            // 数据库提交后再次清理权限缓存，避免提交前查询回填旧授权。
            public void afterCommit() {
                // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
                try {
                    // 删除该用户的权限快照；角色变更路径还会在提交后再次清理，处理提交前的旧值回填。
                    cache.invalidate(userId);
                // 处理运行时失败；按本分支释放资源、记录清理故障或保持原异常。
                } catch (RuntimeException exception) {
                    // 记录事件标识和诊断参数，供定位后台处理或依赖故障。
                    LOG.error("rbac_cache_post_commit_invalidation_failed userId={} exceptionType={}",
                            // 传入ID 的无符号十进制文本，避免前端数字精度丢失、exception经 getClass 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                            Long.toUnsignedString(userId), exception.getClass().getSimpleName());
                }
            }
        });
    }
}
