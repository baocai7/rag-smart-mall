// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 KnowledgeUploadCleanupService：在事务外观察并删除私有知识上传对象，用短事务租约、累计删除许可和持久回执处理重试与响应丢失。
import com.example.smartmall.file.application.KnowledgeUploadCleanupService;
// 引入 KnowledgeUploadCleanupTransactions：在短事务内校验上传所有者、当前权限、文件指纹和租约，登记清理意图、删除预算与最终审计回执。
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions;
// 引入 *：文件模块业务服务与内部结果类型。
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions.*;
// 引入 TraceContext：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 TraceIdGenerator：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 DataAccessException：DataAccessException 提供的类型或方法支持。
import org.springframework.dao.DataAccessException;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 TransactionException：Spring 事务边界与隔离控制。
import org.springframework.transaction.TransactionException;
// 引入 *：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.*;

// 注册由 Spring 注入的业务服务。
@Service
// 以当前知识管理员作为上传所有者，提供有限清理列表、详情和显式清理入口。
public class OwnedKnowledgeUploadCleanupService {
    // 声明或接收 authorization：知识管理实时权限校验服务。
    private final KnowledgeManagementAuthorization authorization;
    // 声明或接收 transactions：知识上传清理短事务服务。
    private final KnowledgeUploadCleanupTransactions transactions;
    // 声明 cleanup，承载当前方法或结果结构的对应业务数据。
    private final KnowledgeUploadCleanupService cleanup;
    // 声明或接收 traces：追踪标识生成器。
    private final TraceIdGenerator traces;
    // 构造OwnedKnowledgeUploadCleanupService，保存依赖或校验数据快照，供后续业务处理使用。
    public OwnedKnowledgeUploadCleanupService(KnowledgeManagementAuthorization authorization,KnowledgeUploadCleanupTransactions transactions,
            // 计算并保存 cleanup（cleanup）：authorization;this.transactions=transactions;this.cleanup=cleanup;this.traces=traces;}（知识管理实时权限校验服务、知识上传清理短事务服务、追踪标识生成器）。
            KnowledgeUploadCleanupService cleanup,TraceIdGenerator traces){this.authorization=authorization;this.transactions=transactions;this.cleanup=cleanup;this.traces=traces;}
    // 按已校验的范围和分页边界返回业务列表。
    public Page list(Long cursor,int limit){
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try{
            // 返回按已校验的范围和分页边界返回业务列表。
            return transactions.list(cursor,limit,this::actor);
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch(DataAccessException|TransactionException failure){
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw KnowledgeManagementAuthorization.unavailable();
        }
    }
    // 读取权限范围内的一条业务详情。
    public View detail(long fileId){
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try{
            // 返回知识上传清理短事务服务中的查询详情。
            return transactions.detail(fileId,this::actor);
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch(DataAccessException|TransactionException failure){
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw KnowledgeManagementAuthorization.unavailable();
        }
    }
    // 要求当前不在事务中，避免对象存储、向量或索引调用占用数据库长事务。
    @Transactional(propagation=Propagation.NEVER)
    // 基于确认的文件指纹执行有租约和预算保护的上传清理。
    public View cleanup(long fileId,String fingerprint){
        // 返回基于确认的文件指纹执行有租约和预算保护的上传清理。
        return cleanup.cleanup(fileId,fingerprint,this::actor,TraceContext.currentTraceId().orElseGet(traces::next));
    }
    // 重新读取当前登录用户及数据库有效权限。
    private Actor actor(){
        // 计算并保存 manager（当前知识管理员身份）：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
        var manager=authorization.requireManager();
        // 返回当前用户及数据库有效角色。
        return new Actor(manager.userId(),manager.role());
    }
}
