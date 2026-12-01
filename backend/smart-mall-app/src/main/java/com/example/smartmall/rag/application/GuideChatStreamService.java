// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import com.example.smartmall.bootstrap.security.CorsProperties;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import com.example.smartmall.rag.api.ChatStreamRequest;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.*;
// 读取请求中的归属凭据及来源头。
import jakarta.servlet.http.HttpServletRequest;
// 向响应写入 Cookie 或本轮消息关联头。
import jakarta.servlet.http.HttpServletResponse;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 使用 Spring MVC 的 SSE 发射器维持流式 HTTP 响应。
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Optional guide admission on the existing chat transport; duplicate admission never starts another worker. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 衔接导购请求的幂等提交、生成领取和 SSE 传输；重复请求只尝试回放。
public class GuideChatStreamService {
    // 保存当前会话归属解析器。
    private final RagConversationOwnerResolver owners;
    // 保存可信来源配置。
    private final CorsProperties cors;
    // 保存导购轮次提交仓储。
    private final GuideTurnCommitService commits;
    // 保存导购事务边界。
    private final GuideTurnTransactionService transactions;
    // 保存有界流任务或传输入口。
    private final RagChatStreamService streams;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideChatStreamService(RagConversationOwnerResolver owners,CorsProperties cors,GuideTurnCommitService commits,
            GuideTurnTransactionService transactions,RagChatStreamService streams) {
        // 装配当前会话归属解析器、可信来源配置、导购轮次提交仓储、导购事务边界、有界流任务或传输入口。
        this.owners=owners;this.cors=cors;this.commits=commits;this.transactions=transactions;this.streams=streams;
    }
    // 创建或接入当前 SSE 流；请求入口先保存消息并领取生成权。
    public SseEmitter open(ChatStreamRequest request,HttpServletRequest httpRequest,HttpServletResponse response) {
        // 读取本次会话归属凭据，作为本轮后续校验和返回的依据。
        var owner=owners.resolveExisting(httpRequest);
        // 读取浏览器请求的来源头，作为本轮后续校验和返回的依据。
        String origin=httpRequest.getHeader("Origin");
        // 游客导购写请求必须带可信 Origin，防止跨站借用游客 Cookie 改变偏好。
        if (owner.isGuest() && (origin==null || !cors.allowedOrigins().contains(origin))) {
            // 将当前校验、权限或依赖失败转换为统一接口错误。
            throw new ApiException(ErrorCode.ACCESS_DENIED,"A trusted Origin is required for guest guide writes.");
        }
        // 取出请求携带的导购轮次信息，读取幂等请求号和客户端预期版本。
        var guide=request.guideTurn();
        // 将当前校验、权限或依赖失败转换为统一接口错误。
        if (guide==null) throw new ApiException(ErrorCode.VALIDATION_FAILED,"guideTurn is required.");
        // 先幂等提交带范围的用户与助手消息，再投影本轮确认状态。
        commits.commitChat(request.sessionId(),owner,guide.requestId(),guide.expectedRevision(),request.message(),request.productId(),request.constraints());
        // 读取本轮生成权领取结果，作为本轮后续校验和返回的依据。
        var start=transactions.claimGeneration(request.sessionId(),owner,guide.requestId());
        // 读取已落库的助手消息，作为本轮后续校验和返回的依据。
        var assistant=start.assistant();
        // 写入无缓存策略或助手消息、追踪身份，供前端恢复本轮流。
        response.setHeader("Cache-Control","no-store");
        // 写入无缓存策略或助手消息、追踪身份，供前端恢复本轮流。
        response.setHeader("X-Assistant-Message-Id",assistant.messageNo());
        // 写入无缓存策略或助手消息、追踪身份，供前端恢复本轮流。
        response.setHeader("X-Assistant-Trace-Id",assistant.traceId());
        // 没有首次领取生成权时只尝试回放，不重复创建后台任务。
        if (!start.claimed()) return streams.replayAdmitted(assistant.traceId(),owner);
        // 首次领取成功才建立 SSE，并把本轮生成有效性校验传入工作线程。
        return streams.openAdmitted(request,owner,assistant,
                ()->transactions.checkGeneration(assistant,owner,guide.requestId()));
    }
}
