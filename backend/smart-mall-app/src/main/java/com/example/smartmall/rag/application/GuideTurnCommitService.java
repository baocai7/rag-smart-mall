// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.*;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Propagation;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Transactional;

/** A retry uses the same request ID and exact input; committing does not itself grant generation ownership. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 把导购消息提交和状态投影拆成两个明确步骤，同一请求重试不额外授予生成权。
public class GuideTurnCommitService {
    // 保存导购事务边界。
    private final GuideTurnTransactionService transactions;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideTurnCommitService(GuideTurnTransactionService transactions) { this.transactions=transactions; }
    // 禁止在已有数据库事务中执行本方法，避免模型或搜索调用占用事务锁。
    @Transactional(propagation=Propagation.NEVER)
    // 先提交导购消息及意图，再执行 Redis 状态投影。
    public GuideTurnCommit commit(String sessionNo,ConversationOwner owner,String requestId,String revision,String message) {
        // 先提交轮次意图和消息，确保后续投影有可恢复的事实依据。
        transactions.prepare(sessionNo,owner,requestId,revision,message);
        // 在另一短事务里投影已提交意图，返回实际投影结果。
        return transactions.project(sessionNo,owner,requestId);
    }
    // 禁止在已有数据库事务中执行本方法，避免模型或搜索调用占用事务锁。
    @Transactional(propagation=Propagation.NEVER)
    // 保留商品与约束范围地提交导购消息，然后投影已提交状态。
    public GuideTurnCommit commitChat(String sessionNo,ConversationOwner owner,String requestId,String revision,
            String message,String productId,String constraints) {
        // 先持久化带聊天范围的轮次意图与消息，随后才投影短期状态。
        transactions.prepareChat(sessionNo,owner,requestId,revision,message,productId,constraints);
        // 在另一短事务里投影已提交意图，返回实际投影结果。
        return transactions.project(sessionNo,owner,requestId);
    }
}
