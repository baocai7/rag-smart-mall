// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 CurrentPrincipal：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 DataAccessException：DataAccessException 提供的类型或方法支持。
import org.springframework.dao.DataAccessException;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 TransactionException：Spring 事务边界与隔离控制。
import org.springframework.transaction.TransactionException;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

// 注册由 Spring 注入的业务服务。
@Service
// 用原始明确确认的操作查询历史提交回执，在读取前后核验当前发布权限。
public class KnowledgeVersionActionReceiptService {
    // 声明或接收 publishers：知识版本发布权限与生命周期仓储。
    private final KnowledgeVersionLifecycleRepository publishers;
    // 声明或接收 receipts：历史版本操作提交回执仓储。
    private final KnowledgeVersionActionReceiptRepository receipts;

    // 构造KnowledgeVersionActionReceiptService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeVersionActionReceiptService(KnowledgeVersionLifecycleRepository publishers,
            // 声明或接收 receipts：历史版本操作提交回执仓储。
            KnowledgeVersionActionReceiptRepository receipts) {
        // 保存构造依赖：知识版本发布权限与生命周期仓储。
        this.publishers = publishers;
        // 保存构造依赖：历史版本操作提交回执仓储。
        this.receipts = receipts;
    }

    // 要求当前不在事务中，避免对象存储、向量或索引调用占用数据库长事务。
    @Transactional(propagation = Propagation.NEVER)
    // 用当前发布权限保护历史回执读取，读取完成或目标缺失前再次复核权限。
    public KnowledgeVersionActionObservation observe(CurrentPrincipal actor, KnowledgeVersionActionConsent consent) {
        // 根据用户标识判断是否进入本分支（actor == null || actor.userId() <= 0)）。
        if (actor == null || actor.userId() <= 0) {
            // 缺少有效登录身份。
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.");
        }
        // 根据用户对目标、操作及源版本的明确确认判断是否进入本分支（consent == null)）。
        if (consent == null) {
            // 参数格式或边界不符合接口约定。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "The original confirmed action payload is required.");
        }
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 检查当前登录身份及数据库实时管理或发布权限。
            authorize(actor.userId());
            // 声明或接收 observation：历史提交与当前状态的观测结果。
            KnowledgeVersionActionObservation observation;
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try {
                // 更新 observation（历史提交与当前状态的观测结果）为读取匹配原始确认内容的历史结果或探测私有对象当前事实。
                observation = receipts.observe(actor.userId(), consent);
            }
            // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
            catch (ApiException missing) {
                // 根据稳定业务错误码判断是否进入本分支（missing.errorCode() != ErrorCode.RESOURCE_NOT_FOUND)）。
                if (missing.errorCode() != ErrorCode.RESOURCE_NOT_FOUND) {
                    // 向上层传播本次失败，避免报告业务成功。
                    throw missing;
                }
                // 检查当前登录身份及数据库实时管理或发布权限。
                authorize(actor.userId());
                // 向上层传播本次失败，避免报告业务成功。
                throw missing;
            }
            // 检查当前登录身份及数据库实时管理或发布权限。
            authorize(actor.userId());
            // 返回历史提交与当前状态的观测结果。
            return observation;
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch (DataAccessException | TransactionException failure) {
            // 依赖故障，返回固定消息避免暴露内部细节。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Knowledge action result verification is currently unavailable.");
        }
    }

    // 检查当前登录身份及数据库实时管理或发布权限。
    private void authorize(long actorId) {
        // 当前用户必须仍具有数据库发布授权。
        if (publishers.currentPublisherRole(actorId) == null) {
            // 当前数据库有效权限不足。
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Current knowledge publication permission is required.");
        }
    }
}
