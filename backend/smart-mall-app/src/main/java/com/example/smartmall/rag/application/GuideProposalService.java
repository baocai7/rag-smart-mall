// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.GuideSlots;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.ErrorCode;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Propagation;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Transactional;

// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 在模型调用前后检查归属与版本，按替换或合并模式签发需用户确认的偏好预览。
public class GuideProposalService {
    // 保存整组偏好映射服务。
    private final GuideSlotMappingService mapping;
    // 保存增量偏好映射服务。
    private final GuideSlotIncrementalMappingService incremental;
    // 保存导购事务边界。
    private final GuideProposalTransactionService transactions;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideProposalService(GuideSlotMappingService mapping,GuideSlotIncrementalMappingService incremental,GuideProposalTransactionService transactions) {
        // 装配整组偏好映射服务、增量偏好映射服务、导购事务边界。
        this.mapping=mapping;this.incremental=incremental;this.transactions=transactions;
    }
    // 禁止在已有数据库事务中执行本方法，避免模型或搜索调用占用事务锁。
    @Transactional(propagation=Propagation.NEVER)
    // 按替换或合并模式生成可确认预览，并在模型调用后再次检查当前归属和版本。
    public Preview preview(String sessionNo,ConversationOwner owner,String revision,String message) {
        // 未指定模式时按整组替换生成预览。
        return preview(sessionNo,owner,revision,message,"REPLACE");
    }
    // 禁止在已有数据库事务中执行本方法，避免模型或搜索调用占用事务锁。
    @Transactional(propagation=Propagation.NEVER)
    // 按替换或合并模式生成可确认预览，并在模型调用后再次检查当前归属和版本。
    public Preview preview(String sessionNo,ConversationOwner owner,String revision,String message,String updateMode) {
        // 缺省更新模式为替换，保持原有入口语义。
        if(updateMode==null)updateMode="REPLACE";
        // 将当前校验、权限或依赖失败转换为统一接口错误。
        if(!java.util.Set.of("REPLACE","MERGE").contains(updateMode))throw new ApiException(ErrorCode.VALIDATION_FAILED,"updateMode must be REPLACE or MERGE.");
        // 将当前校验、权限或依赖失败转换为统一接口错误。
        if (message==null || message.isBlank() || message.length()>2000) throw new ApiException(ErrorCode.VALIDATION_FAILED,"message must contain 1 to 2000 characters.");
        // Release the initial owner lock before the provider call, then check current ownership/revision again.
        // 声明目录解析后的偏好映射结果，由随后受保护的调用赋值。
        GuideSlotMappingService.Result mapped;
        // 合并模式先读取受版本保护的已确认槽位作为基线。
        if("MERGE".equals(updateMode)){
            // 读取已确认偏好的原始状态，作为本轮后续校验和返回的依据。
            var base=transactions.snapshot(sessionNo,owner,revision);
            // 读取目录解析后的偏好映射结果，作为本轮后续校验和返回的依据。
            mapped=incremental.propose(message,base.guideSlots());
        }else{
            // 模型调用前或降级返回前再次检查当前归属与预期版本。
            transactions.check(sessionNo,owner,revision);
            // 读取目录解析后的偏好映射结果，作为本轮后续校验和返回的依据。
            mapped=mapping.propose(message);
        }
        // 未生成可确认偏好时返回明确的搜索降级预览。
        if (!"REVIEW_REQUIRED".equals(mapped.outcome())) {
            // 模型调用前或降级返回前再次检查当前归属与预期版本。
            transactions.check(sessionNo,owner,revision);
            // 不签发提案令牌，只返回降级原因和真实模板来源。
            return new Preview("SEARCH_FALLBACK",mapped.reason(),null,null,null,0,false,mapped.promptVersionId(),mapped.promptVersion(),updateMode,mapped.proposalSource());
        }
        // 读取已签发提案及剩余有效期，作为本轮后续校验和返回的依据。
        var issued=transactions.issue(sessionNo,owner,revision,mapped);var proposal=issued.proposal();
        // 返回已签发令牌、预期版本、偏好快照及剩余有效时间。
        return new Preview("REVIEW_REQUIRED",null,proposal.token(),proposal.expectedRevision(),proposal.slots(),
                issued.expiresInMillis(),true,proposal.promptVersionId(),proposal.promptVersion(),updateMode,proposal.source());
    }
    // 返回待确认偏好、令牌、预期版本、有效期与提案来源。
    public record Preview(String outcome,String reason,String proposalToken,String expectedRevision,GuideSlots proposedSlots,
            long expiresInMillis,boolean requiresConfirmation,Long promptVersionId,Integer promptVersion,String updateMode,String proposalSource) { }
}
