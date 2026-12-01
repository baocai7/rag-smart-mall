// 文件管理模块：用例编排与事务边界。
package com.example.smartmall.file.application;

// 引入 ObjectStorage：按存储桶和对象路径读写私有文件的端口，读取流由调用者关闭。
import com.example.smartmall.file.domain.ObjectStorage;
// 引入 PrivateObjectPresence：仅查询私有对象是否存在的端口，不返回正文和私有地址。
import com.example.smartmall.file.domain.PrivateObjectPresence;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 Supplier：集合、可选值及数据校验。
import java.util.function.Supplier;
// 引入 Logger：业务日志记录。
import org.slf4j.Logger;
// 引入 LoggerFactory：业务日志记录。
import org.slf4j.LoggerFactory;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 *：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.*;
// 引入 *：文件模块业务服务与内部结果类型。
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions.*;

// 注册由 Spring 注入的业务服务。
@Service
// 在事务外观察并删除私有知识上传对象，用短事务租约、累计删除许可和持久回执处理重试与响应丢失。
public class KnowledgeUploadCleanupService {
    // 计算并保存 LOG（本类日志记录器）：LoggerFactory.getLogger(KnowledgeUploadCleanupService.class)。
    private static final Logger LOG=LoggerFactory.getLogger(KnowledgeUploadCleanupService.class);
    // 声明或接收 transactions：知识上传清理短事务服务。
    private final KnowledgeUploadCleanupTransactions transactions;
    // 声明或接收 presence：私有对象存在性查询接口。
    private final PrivateObjectPresence presence;
    // 声明或接收 storage：私有对象存储接口。
    private final ObjectStorage storage;
    // 构造KnowledgeUploadCleanupService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeUploadCleanupService(KnowledgeUploadCleanupTransactions transactions,PrivateObjectPresence presence,ObjectStorage storage){
        // 保存构造依赖：知识上传清理短事务服务。
        this.transactions=transactions;
        // 保存构造依赖：私有对象存在性查询接口。
        this.presence=presence;
        // 保存构造依赖：私有对象存储接口。
        this.storage=storage;
    }
    // 要求当前不在事务中，避免对象存储、向量或索引调用占用数据库长事务。
    @Transactional(propagation=Propagation.NEVER)
    // 基于确认的文件指纹执行有租约和预算保护的上传清理。
    public View cleanup(long fileId,String fingerprint,Supplier<Actor> authority,String trace){
        // 声明或接收 claim：本 worker 持有的任务领取凭据。
        Claim claim;
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try{
            // 更新 claim（本 worker 持有的任务领取凭据）为知识上传清理短事务服务中的本 worker 持有的任务领取凭据。
            claim=transactions.claim(fileId,fingerprint,authority,trace);
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch(RuntimeException failure){
            // 向上层传播本次失败，避免报告业务成功。
            throw safe(failure);
        }
        // 根据本 worker 持有的任务领取凭据判断是否进入本分支（claim.completed()!=null)return claim.completed();）；满足时返回要求文件已逻辑删除、无引用且有对应持久完成审计才认可重放。
        if(claim.completed()!=null)return claim.completed();
        // 计算并保存 issued（是否已发出对象删除请求）：false,returned=false,finalizing=false（对象删除调用是否正常返回、是否已进入最终清理登记阶段）。
        boolean issued=false,returned=false,finalizing=false;
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try{
            // 根据每次访问时重新获取当前权限的回调判断是否进入本分支（!observe(claim,authority))）。
            if(!observe(claim,authority)){
                // 更新 finalizing（是否已进入最终清理登记阶段）为成立。
                finalizing=true;
                // 返回确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计。
                return transactions.complete(claim,"ABSENT_CONFIRMED",authority,trace);
            }
            // 根据知识上传清理短事务服务判断是否进入本分支（!transactions.reserveDelete(claim,authority,trace)）；条件触发则当前状态或并发版本与预期不符。
            if(!transactions.reserveDelete(claim,authority,trace))throw new ApiException(ErrorCode.STATE_CONFLICT,"Deletion budget is exhausted; only an absent object can be confirmed.");
            // 计算并保存 address（校验后允许操作的对象地址）：检查操作身份、目标或持久租约是否满足当前动作要求。
            Address address=transactions.validate(claim,authority);
            // 更新 issued（是否已发出对象删除请求）为成立。
            issued=true;
            // 删除精确指定的对象或标记文件元数据已删除。
            storage.delete(address.bucket(),address.key());
            // 返回ed=true。
            returned=true;
            // 根据每次访问时重新获取当前权限的回调判断是否进入本分支（observe(claim,authority)）；条件触发则依赖暂时不可用的稳定错误，避免透传底层异常。
            if(observe(claim,authority))throw unavailable();
            // 更新 finalizing（是否已进入最终清理登记阶段）为成立。
            finalizing=true;
            // 返回确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计。
            return transactions.complete(claim,"DELETE_CONFIRMED",authority,trace);
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch(RuntimeException failure){
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try{
                // 计算并保存 completed（completed）：异常后回查持久完成审计，防止响应丢失造成重复删除。
                View completed=transactions.completedIfRecorded(claim,authority);
                // 条件 completed!=null)return completed; 决定当前分支；满足时返回completed。
                if(completed!=null)return completed;
            }
            // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
            catch(RuntimeException recovery){
                // 根据捕获的失败判断是否进入本分支（denied(recovery))failure=recovery;）。
                if(denied(recovery))failure=recovery;
            }
            // 根据是否已进入最终清理登记阶段判断是否进入本分支（issued&&!finalizing)）。
            if(issued&&!finalizing){
                // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
                try{
                    // 根据知识上传清理短事务服务判断是否进入本分支（!observe(claim,authority))return transactions.complete(claim,returned?"DELETE_CONFIRMED":"ABSENT_CONFIRMED",authority,trace);）；满足时返回确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计。
                    if(!observe(claim,authority))return transactions.complete(claim,returned?"DELETE_CONFIRMED":"ABSENT_CONFIRMED",authority,trace);
                }
                // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
                catch(RuntimeException ignored){
                }
            }
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try{
                // 计算并保存 completed（completed）：异常后回查持久完成审计，防止响应丢失造成重复删除。
                View completed=transactions.completedIfRecorded(claim,authority);
                // 条件 completed!=null)return completed; 决定当前分支；满足时返回completed。
                if(completed!=null)return completed;
            }
            // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
            catch(RuntimeException recovery){
                // 根据捕获的失败判断是否进入本分支（denied(recovery))failure=recovery;）。
                if(denied(recovery))failure=recovery;
            }
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try{
                // 只释放精确匹配的旧租约，保留失败分类并按剩余预算回到待处理或人工复核。
                transactions.defer(claim,code(failure),trace);
            }
            // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
            catch(RuntimeException releaseFailure){
                // 记录任务或文件标识及安全错误分类，便于排查且不输出私有文件正文。
                LOG.warn("knowledge_cleanup_release_pending taskId={} type={}",claim.taskId(),releaseFailure.getClass().getSimpleName());
            }
            // 向上层传播本次失败，避免报告业务成功。
            throw safe(failure);
        }
    }
    // 先复核当前权限和清理租约，再仅查询精确私有对象是否存在。
    private boolean observe(Claim claim,Supplier<Actor> authority){
        // 计算并保存 address（校验后允许操作的对象地址）：检查操作身份、目标或持久租约是否满足当前动作要求。
        Address address=transactions.validate(claim,authority);
        // 返回探测对象是否存在，仅明确的不存在结果返回 false。
        return presence.exists(address.bucket(),address.key());
    }
    // 识别或构造当前授权不满足的业务错误。
    private boolean denied(RuntimeException failure){
        // 返回api中的稳定业务错误码。
        return failure instanceof ApiException api&&(api.errorCode()==ErrorCode.ACCESS_DENIED||api.errorCode()==ErrorCode.UNAUTHORIZED);
    }
    // 提取或归一化稳定错误分类，避免暴露底层异常内容。
    private String code(RuntimeException failure){
        // 根据捕获的失败判断是否进入本分支（failure instanceof ApiException api)）。
        if(failure instanceof ApiException api){
            // 根据稳定业务错误码判断是否进入本分支（api.errorCode()==ErrorCode.ACCESS_DENIED||api.errorCode()==ErrorCode.UNAUTHORIZED)return "ACCESS_DENIED";）；满足时返回"ACCESS_DENIED"。
            if(api.errorCode()==ErrorCode.ACCESS_DENIED||api.errorCode()==ErrorCode.UNAUTHORIZED)return "ACCESS_DENIED";
            // 根据稳定业务错误码判断是否进入本分支（api.errorCode()==ErrorCode.STATE_CONFLICT||api.errorCode()==ErrorCode.RESOURCE_NOT_FOUND)return "STATE_CONFLICT";）；满足时返回"STATE_CONFLICT"。
            if(api.errorCode()==ErrorCode.STATE_CONFLICT||api.errorCode()==ErrorCode.RESOURCE_NOT_FOUND)return "STATE_CONFLICT";
        }
        // 返回"DEPENDENCY_UNAVAILABLE"。
        return "DEPENDENCY_UNAVAILABLE";
    }
    // 保留安全业务错误，将非业务故障转换为固定依赖不可用错误。
    private RuntimeException safe(RuntimeException failure){
        // 返回api中的稳定业务错误码。
        return failure instanceof ApiException api&&api.errorCode()!=ErrorCode.DEPENDENCY_UNAVAILABLE?api:unavailable();
    }
    // 构造依赖暂时不可用的稳定错误，避免透传底层异常。
    private ApiException unavailable(){
        // 依赖故障，返回固定消息避免暴露内部细节。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge upload cleanup is currently unavailable.");
    }
}
