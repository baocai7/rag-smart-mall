// 声明引用上限与知识检索策略的一致快照所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.application;

// 引入 AnswerCitationSettingsRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AnswerCitationSettingsRepository;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.*;
// 引入 *：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.model.*;
// 引入 DataAccessException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataAccessException;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;
// 引入 *：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.*;

// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 检索策略快照：在同一独立事务中前后复读知识检索和引用配置；任何一组变化都拒绝返回混合版本的策略。
public class RagRetrievalPolicySnapshotService implements RagRetrievalPolicyProvider {
    // 声明知识检索配置服务依赖，由构造器注入后供业务使用。
    private final KnowledgeRetrievalSettingsService retrieval;
    // 声明引用上限配置仓储依赖，由构造器注入后供业务使用。
    private final AnswerCitationSettingsRepository citations;
    // 声明引用上限配置解码服务依赖，由构造器注入后供业务使用。
    private final AnswerCitationSettingsService citationDecoder;
    // 通过构造器接收引用上限与知识检索策略的一致快照所需依赖，并保存供后续业务调用。
    public RagRetrievalPolicySnapshotService(KnowledgeRetrievalSettingsService retrieval,
            // 接收引用上限配置仓储、引用上限配置解码服务，供本方法或记录组件使用。
            AnswerCitationSettingsRepository citations,AnswerCitationSettingsService citationDecoder) {
        // 保存知识检索配置服务、引用上限配置仓储、引用上限配置解码服务依赖或配置，供实例方法复用。
        this.retrieval=retrieval;this.citations=citations;this.citationDecoder=citationDecoder;
    }
    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 声明只读事务，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    // 读取并严格解析运行时生效配置，仅在记录确实缺失时采用允许的默认来源。
    public RagRetrievalPolicy current() {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得读取当前配置；无新版记录时同时读取兼容的旧配置键集合的结果，保存为首次观察到的检索配置供后续使用。
            var first=retrieval.observe();var citation=citations.active();
            // 取得RagRetrievalPolicy对象，保存为当前策略供后续使用。
            var policy=new RagRetrievalPolicy(citationDecoder.decodeCurrent(citation),retrieval.decodeCurrent(first));
            // 取得读取当前配置；无新版记录时同时读取兼容的旧配置键集合的结果，保存为复读得到的检索配置供后续使用。
            var last=retrieval.observe();var latestCitation=citations.active();
            // 若前后两次配置观察结果不同，存在并发变更，进入此分支处理。
            if(!first.equals(last) || !citation.equals(latestCitation)) {
                // 以状态或版本冲突错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.STATE_CONFLICT,"Retrieval policy changed while being read; retry with a new answer.");
            }
            // 返回当前策略。
            return policy;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        }catch(DataAccessException ex){throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Retrieval policy is temporarily unavailable.");}
    }
}
