// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagIntent;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagRiskLevel;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagRouteDecision;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.ErrorCode;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Locale;
// 读取正则匹配到的商品编号或金额片段。
import java.util.regex.Matcher;
// 使用受限正则表达式识别字段格式或语义风险。
import java.util.regex.Pattern;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;

/**
 * Conservative, provider-independent intent router. It only selects a route;
 * authorization and tool input validation remain mandatory at the next boundary.
 */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 以保守规则选择知识、搜索、实时、订单或人工路由，并标记认证与实时工具需求。
public class RagIntentRouter {

    // 限制进入路由或提示词的用户消息长度。
    private static final int MAX_MESSAGE_LENGTH = 4_000;
    // 从明确商品编号句式中提取十进制 ID。
    private static final Pattern PRODUCT_ID_PATTERN = Pattern.compile(
            "(?:product\\s*id|商品(?:编号|ID|id|号))\\s*[=:：#]?\\s*(\\d+)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    // 只接受十进制数字形式的商品标识。
    private static final Pattern DECIMAL_ID = Pattern.compile("\\d+");

    // 规范化消息后按敏感操作、订单、物流、实时、搜索、知识的顺序判定路由。
    public RagRouteDecision route(String message, String explicitProductId, boolean authenticated) {
        // 读取规范化后的消息或字段值，作为本轮后续校验和返回的依据。
        String normalized = normalizeMessage(message);
        // 读取关联商品的数据库 ID，作为本轮后续校验和返回的依据。
        String productId = extractProductId(normalized, explicitProductId);
        // 识别订单查询关键词，标记需认证的私有业务问题。
        boolean order = containsAny(normalized, "订单", "订单号", "买了什么", "我的订单");
        // 识别物流与配送查询关键词。
        boolean delivery = containsAny(normalized, "物流", "配送", "快递", "到哪了", "什么时候到");
        // 识别价格、库存和促销等不能仅凭静态知识回答的实时问题。
        boolean realtime = containsAny(normalized, "当前", "现在", "实时", "库存", "有货", "现价", "价格多少",
                "多少钱", "促销", "优惠");
        // 记录问题是否命中搜索、推荐或比较类关键词，供后续组合路由判断。
        boolean search = containsAny(normalized, "搜索", "查找", "找", "推荐", "比较", "对比", "有哪些", "适合");
        // 识别使用、售后和参数等知识型问题。
        boolean knowledge = containsAny(normalized, "怎么用", "如何使用", "说明书", "参数", "规格", "保修", "退货", "售后",
                "区别", "是什么");
        // 识别购买、支付、退款等写操作或敏感请求。
        boolean writeOrSensitive = containsAny(normalized, "下单", "购买", "付款", "支付", "退款", "取消订单", "修改地址",
                "删除账号", "人工客服", "转人工", "投诉");

        // 明确要求人工客服或投诉的高风险请求走人工路由。
        if (writeOrSensitive && containsAny(normalized, "人工客服", "转人工", "投诉")) {
            // 人工服务路由要求认证，允许状态仍取决于当前认证事实。
            return decision(RagIntent.HUMAN, RagRiskLevel.HIGH, productId, true, false, authenticated);
        }
        // 其他写操作不由当前助手直接执行。
        if (writeOrSensitive) {
            // 把写操作导向人工并禁止本次自动处理。
            return decision(RagIntent.HUMAN, RagRiskLevel.HIGH, productId, true, false, false);
        }
        // 订单查询优先于后续实时和知识关键词。
        if (order) {
            // 订单路由要求认证及实时工具，未认证时禁止访问。
            return decision(RagIntent.ORDER, RagRiskLevel.AUTHENTICATED, productId, true, true, authenticated);
        }
        // 物流查询需要认证和实时读取。
        if (delivery) {
            // 物流路由按当前认证状态决定是否放行。
            return decision(RagIntent.DELIVERY, RagRiskLevel.AUTHENTICATED, productId, true, true, authenticated);
        }
        // 涉及当前价格、库存或促销时不能只走静态知识。
        if (realtime) {
            // 同时带知识或搜索诉求时选混合路由，否则选实时商品路由。
            return decision(knowledge || search ? RagIntent.MIXED : RagIntent.REALTIME_PRODUCT,
                    RagRiskLevel.AUTHENTICATED, productId, true, true, authenticated);
        }
        // 商品发现、推荐和比较请求走低风险搜索路由。
        if (search) {
            // 搜索路由允许公开访问，不要求本入口调用私有实时工具。
            return decision(RagIntent.SEARCH, RagRiskLevel.LOW, productId, false, false, true);
        }
        // 命中知识关键词时走低风险知识路由。
        if (knowledge) {
            // 静态知识问题允许公开访问。
            return decision(RagIntent.KNOWLEDGE, RagRiskLevel.LOW, productId, false, false, true);
        }
        // 无法命中其他规则时默认知识路由，避免推断敏感操作。
        return decision(RagIntent.KNOWLEDGE, RagRiskLevel.LOW, productId, false, false, true);
    }

    // 封装意图、风险、商品范围及认证和工具需求。
    private RagRouteDecision decision(RagIntent intent, RagRiskLevel risk, String productId,
            boolean requiresAuthentication, boolean requiresRealtimeTool, boolean allowed) {
        // 返回明确的路由、风险及认证与实时工具需求。
        return new RagRouteDecision(intent, risk, productId, requiresAuthentication, requiresRealtimeTool, allowed);
    }

    /** Explicit guide admission keeps short preference answers on the guide path; factual questions retain RAG. */
    // 显式导购请求中保留简短偏好回答，使用说明等事实问题继续走知识 RAG。
    public boolean plansGuide(String message,RagRouteDecision route) {
        // 路由已拒绝时不会转为导购而绕过门禁。
        if(!route.allowed())return false;
        // 商品搜索意图可直接进入已显式准入的导购路径。
        if(route.intent()==RagIntent.SEARCH)return true;
        // 其他私有或实时意图不在该导购路径中处理。
        if(route.intent()!=RagIntent.KNOWLEDGE)return false;
        // 读取规范化后的消息或字段值，作为本轮后续校验和返回的依据。
        String normalized=normalizeMessage(message);
        // 知识路由中排除使用说明与售后等事实问题，其余短偏好可继续导购。
        return !containsAny(normalized,"怎么用","如何使用","说明书","保修","退货","售后","区别","是什么");
    }

    // 限制消息长度并统一大小写，供确定规则匹配。
    private String normalizeMessage(String message) {
        // 拒绝空白或超过四千字符的问题。
        if (message == null || message.isBlank() || message.strip().length() > MAX_MESSAGE_LENGTH) {
            // 将当前校验、权限或依赖失败转换为统一接口错误。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "message must contain 1 to 4000 characters.");
        }
        // 统一去首尾空白并使用根区域的小写规则。
        return message.strip().toLowerCase(Locale.ROOT);
    }

    // 优先使用显式商品参数，否则从用户消息中提取商品编号。
    private String extractProductId(String message, String explicitProductId) {
        // 客户端显式指定商品时优先使用，并强制验证有效 ID。
        if (explicitProductId != null && !explicitProductId.isBlank()) {
            // 读取当前正在校验的证据或 ID 候选，作为本轮后续校验和返回的依据。
            String candidate = explicitProductId.strip();
            // 读取规范化后的消息或字段值，作为本轮后续校验和返回的依据。
            String normalized = normalizeExtractedId(candidate);
            // 无效显式商品编号直接报告输入错误，不回退猜测其他商品。
            if (normalized == null) {
                // 将当前校验、权限或依赖失败转换为统一接口错误。
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        "productId must be a positive decimal integer.");
            }
            // 返回规范化后的消息或字段值。
            return normalized;
        }
        // 从用户文本匹配显式商品编号，后续再做数值范围验证。
        Matcher matcher = PRODUCT_ID_PATTERN.matcher(message);
        // 消息中找到明确编号句式时解析数字组，否则保持无商品范围。
        return matcher.find() ? normalizeExtractedId(matcher.group(1)) : null;
    }

    // 去除无意义前导零并验证可表示的正整数商品编号。
    private String normalizeExtractedId(String value) {
        // 商品 ID 只允许十进制数字。
        if (!DECIMAL_ID.matcher(value).matches()) {
            // 返回空值表达该可选字段不存在或该识别路径未命中。
            return null;
        }
        // 移除商品编号的多余前导零，再校验能否表示合法正 long。
        String normalized = value.replaceFirst("^0+(?!$)", "");
        try {
            // 只有可解析且大于零的 long 编号才视为有效商品 ID。
            return Long.parseLong(normalized) > 0 ? normalized : null;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (NumberFormatException exception) {
            // 返回空值表达该可选字段不存在或该识别路径未命中。
            return null;
        }
    }

    // 逐个匹配给定关键词，命中任意一项即返回真。
    private boolean containsAny(String message, String... terms) {
        // 遍历当前类别允许的关键词。
        for (String term : terms) {
            // 忽略关键词大小写，任意词被消息包含即可命中该规则。
            if (message.contains(term.toLowerCase(Locale.ROOT))) {
                // 至少命中一个指定关键词，表明当前意图特征存在。
                return true;
            }
        }
        // 所有关键词都未命中，该意图特征不成立。
        return false;
    }
}
