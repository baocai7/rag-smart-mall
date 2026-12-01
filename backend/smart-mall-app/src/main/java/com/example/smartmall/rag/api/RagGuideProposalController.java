package com.example.smartmall.rag.api;

// 引入 CorsProperties，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.bootstrap.security.CorsProperties;
// 引入 *，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.application.*;
// 引入 ConversationOwner，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入 ApiPaths，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 AssistantEntryGate，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.model.AssistantEntryGate;
// 引入 AssistantRequestRateGate，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.model.AssistantRequestRateGate;
// 引入 ApiException，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 HttpServletRequest，提供时间、集合、数值或传输等基础类型。
import jakarta.servlet.http.HttpServletRequest;
// 引入 CacheControl，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.http.ResponseEntity;
// 引入 *，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.*;

// 注册 REST 控制器，方法返回值交由 Spring 写入 HTTP 响应。
@RestController
// 设置本控制器统一的 HTTP 路由前缀。
@RequestMapping(ApiPaths.BASE+"/assistant/sessions/{sessionId}/guide-proposals")
// 提供导购偏好预览与确认；预览消耗生成入口额度，确认应用服务端已有提案。
public class RagGuideProposalController {
    // 把用户消息转换成可确认提案，不直接覆盖状态。
    private final GuideProposalService service;
    // 在事务和所有权约束下确认已有提案。
    private final GuideProposalTransactionService transactions;
    // 从请求确定当前会话所有者。
    private final RagConversationOwnerResolver owners;
    // 为访客写入校验可信 Origin。
    private final CorsProperties cors;
    // 控制导购入口是否启用。
    private final AssistantEntryGate entries;
    // 预览提案可能使用模型，因此需要入口限流。
    private final AssistantRequestRateGate rates;
    // 注入预览、确认、所有者和入口约束；简化构造器适用于显式测试装配。
    public RagGuideProposalController(GuideProposalService service,GuideProposalTransactionService transactions,
            RagConversationOwnerResolver owners,CorsProperties cors) {
        // 简化装配默认允许导购入口。
        this(service,transactions,owners,cors,AssistantEntryGate.allowAll());
    }
    // 注入预览、确认、所有者和入口约束；简化构造器适用于显式测试装配。
    public RagGuideProposalController(GuideProposalService service,GuideProposalTransactionService transactions,
            RagConversationOwnerResolver owners,CorsProperties cors,AssistantEntryGate entries) {
        // 简化装配默认允许请求速率，正式构造器由 Spring 注入真实门禁。
        this(service,transactions,owners,cors,entries,AssistantRequestRateGate.allowAll());
    }
    // 标记 Spring 正式装配使用的构造器，注入受管理依赖。
    @org.springframework.beans.factory.annotation.Autowired
    // 注入预览、确认、所有者和入口约束；简化构造器适用于显式测试装配。
    public RagGuideProposalController(GuideProposalService service,GuideProposalTransactionService transactions,
            RagConversationOwnerResolver owners,CorsProperties cors,AssistantEntryGate entries,AssistantRequestRateGate rates) {
        // 保存预览、事务确认、所有者、来源与入口检查依赖。
        this.service=service;this.transactions=transactions;this.owners=owners;this.cors=cors;this.entries=entries;this.rates=rates;
    }
    // 创建预览提案；预期版本、消息及更新模式由请求体提供。
    @PostMapping public ResponseEntity<?> preview(@PathVariable String sessionId,@RequestBody PreviewRequest body,HttpServletRequest request) {
        // 保留 updateMode 的 JSON 类型，不能把数字或对象隐式转成模式文本。
        var mode=body.updateMode();
        // 模式非空时必须是字符串，合法模式值由后续服务校验。
        if(mode!=null && !mode.isNull() && !mode.isTextual())throw new ApiException(ErrorCode.VALIDATION_FAILED,"updateMode must be REPLACE or MERGE.");
        // 先验证写入身份与来源，再检查导购开关并消耗预览速率额度。
        var owner=writer(request);entries.check(true);rates.check(request.getRemoteAddr());
        // 把已验证模式或空默认值交给服务，返回待确认提案。
        return response(service.preview(sessionId,owner,body.expectedRevision(),body.message(),mode==null || mode.isNull()?null:mode.textValue()));
    }
    // 确认已有提案，必须携带提案令牌和预期状态版本。
    @PostMapping("/confirm") public ResponseEntity<?> confirm(@PathVariable String sessionId,@RequestBody ConfirmRequest body,HttpServletRequest request) {
        // 只有 JSON 布尔 true 才算明确确认，不接受字符串 true 等隐式转换。
        boolean confirmed=body.confirmed()!=null && body.confirmed().isBoolean() && body.confirmed().booleanValue();
        // 确认写操作仍要校验来源和导购入口；此处不重新触发模型预览。
        var owner=writer(request);entries.check(true);
        // 在业务事务中校验服务端提案并应用，返回确认后的状态。
        return response(transactions.confirm(sessionId,owner,body.proposalToken(),body.expectedRevision(),confirmed));
    }
    // 校验访客写请求的可信来源，并返回已有所有者身份。
    private ConversationOwner writer(HttpServletRequest request) {
        // 解析现有用户或访客身份，避免重新签发凭据。
        var owner=owners.resolveExisting(request);
        // 读取浏览器 Origin 用于防止不可信来源写入访客偏好。
        String origin=request.getHeader("Origin");
        // 访客缺少 Origin 或来源未在允许列表时，拒绝提案写入。
        if (owner.isGuest() && (origin==null || !cors.allowedOrigins().contains(origin))) throw new ApiException(ErrorCode.ACCESS_DENIED,"A trusted Origin is required for guest guide writes.");
        // 身份和来源已通过检查，交给业务层继续验证会话归属。
        return owner;
    }
    // 泛型包装提案或状态数据，并禁止中间缓存保存结果。
    private <T> ResponseEntity<ApiResponse<T>> response(T value) { return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(value)); }
    // 预览请求保存预期版本、用户原文及保持 JSON 类型的更新模式。
    // 字段 expectedRevision：客户端所见状态版本，防止覆盖较新的导购状态。
    public record PreviewRequest(String expectedRevision,String message,com.fasterxml.jackson.databind.JsonNode updateMode) { }
    // 确认请求包含服务端令牌、预期版本和显式 JSON 确认值。
    // 字段 expectedRevision：客户端所见状态版本，防止覆盖较新的导购状态。
    public record ConfirmRequest(String proposalToken,String expectedRevision,com.fasterxml.jackson.databind.JsonNode confirmed) { }
}
