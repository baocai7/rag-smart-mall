package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.RagIntent;
import com.example.smartmall.rag.domain.RagRiskLevel;
import com.example.smartmall.rag.domain.RagRouteDecision;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * Conservative, provider-independent intent router. It only selects a route;
 * authorization and tool input validation remain mandatory at the next boundary.
 */
@Service
public class RagIntentRouter {

    private static final int MAX_MESSAGE_LENGTH = 4_000;
    private static final Pattern PRODUCT_ID_PATTERN = Pattern.compile(
            "(?:product\\s*id|商品(?:编号|ID|id|号))\\s*[=:：#]?\\s*(\\d+)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern DECIMAL_ID = Pattern.compile("\\d+");

    public RagRouteDecision route(String message, String explicitProductId, boolean authenticated) {
        String normalized = normalizeMessage(message);
        String productId = extractProductId(normalized, explicitProductId);
        boolean order = containsAny(normalized, "订单", "订单号", "买了什么", "我的订单");
        boolean delivery = containsAny(normalized, "物流", "配送", "快递", "到哪了", "什么时候到");
        boolean realtime = containsAny(normalized, "当前", "现在", "实时", "库存", "有货", "现价", "价格多少",
                "多少钱", "促销", "优惠");
        boolean search = containsAny(normalized, "搜索", "查找", "找", "推荐", "比较", "对比", "有哪些", "适合");
        boolean knowledge = containsAny(normalized, "怎么用", "如何使用", "说明书", "参数", "规格", "保修", "退货", "售后",
                "区别", "是什么");
        boolean writeOrSensitive = containsAny(normalized, "下单", "购买", "付款", "支付", "退款", "取消订单", "修改地址",
                "删除账号", "人工客服", "转人工", "投诉");

        if (writeOrSensitive && containsAny(normalized, "人工客服", "转人工", "投诉")) {
            return decision(RagIntent.HUMAN, RagRiskLevel.HIGH, productId, true, false, authenticated);
        }
        if (writeOrSensitive) {
            return decision(RagIntent.HUMAN, RagRiskLevel.HIGH, productId, true, false, false);
        }
        if (order) {
            return decision(RagIntent.ORDER, RagRiskLevel.AUTHENTICATED, productId, true, true, authenticated);
        }
        if (delivery) {
            return decision(RagIntent.DELIVERY, RagRiskLevel.AUTHENTICATED, productId, true, true, authenticated);
        }
        if (realtime) {
            return decision(knowledge || search ? RagIntent.MIXED : RagIntent.REALTIME_PRODUCT,
                    RagRiskLevel.AUTHENTICATED, productId, true, true, authenticated);
        }
        if (search) {
            return decision(RagIntent.SEARCH, RagRiskLevel.LOW, productId, false, false, true);
        }
        if (knowledge) {
            return decision(RagIntent.KNOWLEDGE, RagRiskLevel.LOW, productId, false, false, true);
        }
        return decision(RagIntent.KNOWLEDGE, RagRiskLevel.LOW, productId, false, false, true);
    }

    private RagRouteDecision decision(RagIntent intent, RagRiskLevel risk, String productId,
            boolean requiresAuthentication, boolean requiresRealtimeTool, boolean allowed) {
        return new RagRouteDecision(intent, risk, productId, requiresAuthentication, requiresRealtimeTool, allowed);
    }

    /** Explicit guide admission keeps short preference answers on the guide path; factual questions retain RAG. */
    public boolean plansGuide(String message,RagRouteDecision route) {
        if(!route.allowed())return false;
        if(route.intent()==RagIntent.SEARCH)return true;
        if(route.intent()!=RagIntent.KNOWLEDGE)return false;
        String normalized=normalizeMessage(message);
        return !containsAny(normalized,"怎么用","如何使用","说明书","保修","退货","售后","区别","是什么");
    }

    private String normalizeMessage(String message) {
        if (message == null || message.isBlank() || message.strip().length() > MAX_MESSAGE_LENGTH) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "message must contain 1 to 4000 characters.");
        }
        return message.strip().toLowerCase(Locale.ROOT);
    }

    private String extractProductId(String message, String explicitProductId) {
        if (explicitProductId != null && !explicitProductId.isBlank()) {
            String candidate = explicitProductId.strip();
            String normalized = normalizeExtractedId(candidate);
            if (normalized == null) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        "productId must be a positive decimal integer.");
            }
            return normalized;
        }
        Matcher matcher = PRODUCT_ID_PATTERN.matcher(message);
        return matcher.find() ? normalizeExtractedId(matcher.group(1)) : null;
    }

    private String normalizeExtractedId(String value) {
        if (!DECIMAL_ID.matcher(value).matches()) {
            return null;
        }
        String normalized = value.replaceFirst("^0+(?!$)", "");
        try {
            return Long.parseLong(normalized) > 0 ? normalized : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private boolean containsAny(String message, String... terms) {
        for (String term : terms) {
            if (message.contains(term.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }
}
