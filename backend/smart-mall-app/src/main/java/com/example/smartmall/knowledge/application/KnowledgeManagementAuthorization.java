// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 KnowledgeManagementAccess：KnowledgeManagementAccess的领域数据与业务约束。
import com.example.smartmall.knowledge.domain.KnowledgeManagementAccess;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 CurrentPrincipalProvider：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 DataAccessException：DataAccessException 提供的类型或方法支持。
import org.springframework.dao.DataAccessException;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 TransactionException：Spring 事务边界与隔离控制。
import org.springframework.transaction.TransactionException;

// 注册由 Spring 注入的业务服务。
@Service
// 以当前登录用户和数据库实时有效角色判定知识管理权限，并在操作完成前重新校验同一身份。
public class KnowledgeManagementAuthorization {
    // 声明或接收 access：数据库权限查询接口。
    private final KnowledgeManagementAccess access;
    // 声明或接收 principals：当前登录身份提供器。
    private final CurrentPrincipalProvider principals;
    // 构造KnowledgeManagementAuthorization，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeManagementAuthorization(KnowledgeManagementAccess access, CurrentPrincipalProvider principals) {
        // 保存构造依赖：数据库权限查询接口。
        this.access=access;
        // 保存构造依赖：当前登录身份提供器。
        this.principals=principals;
    }
    // 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
    public Manager requireManager() {
        // 计算并保存 actor（当前操作身份）：当前登录身份提供器中的本次读取的当前状态。
        long actor=principals.current().filter(p -> p.userId()>0)
                // 目标或有效身份缺失时立即报告对应错误，禁止继续后续处理。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 role（当前有效角色）：按数据库实时有效用户、角色与权限读取知识管理角色。
            String role=access.currentManagerRole(actor);
            // 根据当前有效角色判断是否进入本分支（role==null）；条件触发则识别或构造当前授权不满足的业务错误。
            if(role==null)throw denied();
            // 返回Manager 数据。
            return new Manager(actor,role);
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch(DataAccessException | TransactionException exception) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw unavailable();
        }
    }
    // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
    public Manager recheck(Manager admitted) {
        // 计算并保存 current（本次读取的当前状态）：requireManager()。
        Manager current=requireManager();
        // 操作开始与结束必须是同一个当前授权用户；条件触发则识别或构造当前授权不满足的业务错误。
        if(current.userId()!=admitted.userId())throw denied();
        // 返回本次读取的当前状态。
        return current;
    }
    // 构造依赖暂时不可用的稳定错误，避免透传底层异常。
    static ApiException unavailable() {
        // 依赖故障，返回固定消息避免暴露内部细节。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge management is currently unavailable.");
    }
    // 识别或构造当前授权不满足的业务错误。
    private ApiException denied() {
        // 当前数据库有效权限不足。
        return new ApiException(ErrorCode.ACCESS_DENIED,"Current knowledge management permission is required.");
    }
    // 当前有效知识管理员标识及实际角色。
    public record Manager(long userId,String role) {
    }
}
