// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import com.example.smartmall.auth.application.AuthTokenProperties;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.ErrorCode;
// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import jakarta.servlet.http.Cookie;
// 读取请求中的归属凭据及来源头。
import jakarta.servlet.http.HttpServletRequest;
// 向响应写入 Cookie 或本轮消息关联头。
import jakarta.servlet.http.HttpServletResponse;
// 固定摘要输入编码，保证跨环境哈希一致。
import java.nio.charset.StandardCharsets;
// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import java.security.MessageDigest;
// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import java.security.SecureRandom;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.Duration;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Arrays;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Base64;
// 显式表达不存在的模板或归属信息。
import java.util.Optional;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import org.springframework.http.HttpHeaders;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import org.springframework.http.ResponseCookie;
// 将组件注册到 Spring 容器以便依赖注入。
import org.springframework.stereotype.Component;

/** Converts the authenticated application principal into the RAG ownership proof. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Component
// 从当前登录主体或游客 Cookie 派生会话归属，持久化端只使用游客令牌哈希。
public class RagConversationOwnerResolver {

    // 保存当前登录主体提供器。
    private final CurrentPrincipalProvider principalProvider;
    // 保存认证 Cookie 的安全配置。
    private final AuthTokenProperties tokenProperties;
    // 保存游客凭据的安全随机源。
    private final SecureRandom secureRandom;

    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public RagConversationOwnerResolver(CurrentPrincipalProvider principalProvider,
            AuthTokenProperties tokenProperties, SecureRandom secureRandom) {
        // 装配当前登录主体提供器。
        this.principalProvider = principalProvider;
        // 装配认证 Cookie 的安全配置。
        this.tokenProperties = tokenProperties;
        // 装配游客凭据的安全随机源。
        this.secureRandom = secureRandom;
    }

    // 只允许当前已认证主体创建持久化用户会话归属。
    public ConversationOwner requireAuthenticatedOwner() {
        // 从认证上下文读取当前登录主体，映射为用户会话归属。
        return principalProvider.current()
                .map(principal -> new ConversationOwner(principal.userId(), null))
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED,
                        "Authentication is required for a persistent assistant session."));
    }

    // 优先使用登录归属；游客缺少有效凭据时生成随机 Cookie，并只返回其哈希。
    public ConversationOwner resolve(HttpServletRequest request, HttpServletResponse response) {
        // 把当前认证主体映射为用户归属，可空结果留给游客分支。
        Optional<ConversationOwner> authenticated = authenticatedOwner();
        // 存在有效登录身份时优先采用用户归属，不创建游客令牌。
        if (authenticated.isPresent()) {
            // 返回当前登录主体的归属，优先于游客 Cookie。
            return authenticated.get();
        }
        // 读取现有访客 Cookie 中的随机令牌，用其摘要验证会话归属。
        String token = cookieValue(request).orElse(null);
        // 已有游客令牌无效或不存在时创建新的三十二字节安全随机凭据。
        if (!isValidGuestToken(token)) {
            // 构造用于生成游客凭据的三十二字节随机数据，固定当前处理阶段所需的字段。
            byte[] raw = new byte[32];
            // 生成不可预测的游客归属随机凭据。
            secureRandom.nextBytes(raw);
            // 把新生成的随机字节编码为 URL 安全访客令牌，写入 Cookie 后仅保存其摘要。
            token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
            // 通过响应设置游客归属 Cookie，原始令牌不进入数据库归属对象。
            response.addHeader(HttpHeaders.SET_COOKIE, guestCookie(token).toString());
        }
        // 以游客令牌 SHA-256 作为归属证明，避免持久化原始随机凭据。
        return new ConversationOwner(null, sha256(token));
    }

    /** Resolves an existing owner proof without minting a new guest cookie. */
    // 只解析已有登录或游客凭据，不为状态写入临时创建新的游客身份。
    public ConversationOwner resolveExisting(HttpServletRequest request) {
        // 把当前认证主体映射为用户归属，可空结果留给游客分支。
        Optional<ConversationOwner> authenticated = authenticatedOwner();
        // 存在有效登录身份时优先采用用户归属，不创建游客令牌。
        if (authenticated.isPresent()) {
            // 返回当前登录主体的归属，优先于游客 Cookie。
            return authenticated.get();
        }
        // 读取现有访客 Cookie 中的随机令牌，用其摘要验证会话归属。
        String token = cookieValue(request).orElseThrow(() ->
                new ApiException(ErrorCode.UNAUTHORIZED, "A valid conversation owner is required."));
        // 以游客令牌 SHA-256 作为归属证明，避免持久化原始随机凭据。
        return new ConversationOwner(null, sha256(token));
    }

    /** Extracts the current guest proof even when a JWT is also present for an ownership claim. */
    // 即使当前同时有登录身份，也读取游客凭据用于认领原游客会话。
    public ConversationOwner resolveGuestOwner(HttpServletRequest request) {
        // 读取现有访客 Cookie 中的随机令牌，用其摘要验证会话归属。
        String token = cookieValue(request).orElseThrow(() ->
                new ApiException(ErrorCode.UNAUTHORIZED, "A valid guest conversation owner is required."));
        // 以游客令牌 SHA-256 作为归属证明，避免持久化原始随机凭据。
        return new ConversationOwner(null, sha256(token));
    }

    // 把当前认证主体映射为用户归属，可空结果留给游客分支。
    private Optional<ConversationOwner> authenticatedOwner() {
        // 从认证上下文读取当前登录主体，映射为用户会话归属。
        return principalProvider.current()
                .map(principal -> new ConversationOwner(principal.userId(), null));
    }

    // 只查找名称正确且通过格式验证的游客 Cookie。
    private Optional<String> cookieValue(HttpServletRequest request) {
        // 根据当前是否提供有效值选择当前 HTTP 请求携带的 Cookie，保留缺省或降级语义。
        Cookie[] cookies = request == null ? null : request.getCookies();
        // 请求没有 Cookie 时明确返回没有游客归属凭据。
        if (cookies == null) {
            // 当前请求未携带 Cookie，因此没有可复用的访客身份令牌。
            return Optional.empty();
        }
        // 只挑选名称和令牌格式均有效的游客 Cookie。
        return Arrays.stream(cookies)
                .filter(cookie -> "rag_guest_key".equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(this::isValidGuestToken)
                .findFirst();
    }

    // 要求 URL 安全的无填充令牌可还原为 32 字节随机值。
    private boolean isValidGuestToken(String token) {
        // 游客令牌要求恰好四十三个 URL 安全字符，随后还须验证解码长度。
        if (token == null || token.length() != 43 || !token.matches("[A-Za-z0-9_-]{43}")) {
            // 长度或字符范围不符合访客令牌格式，不尝试解码。
            return false;
        }
        try {
            // 确认令牌按 URL 安全 Base64 解码后恰为三十二字节。
            return Base64.getUrlDecoder().decode(token).length == 32;
        // 将无效结构或参数视为不可靠输出，停止继续使用该结果。
        } catch (IllegalArgumentException exception) {
            // Base64 无法解码，视为非法访客令牌而不传播解析异常。
            return false;
        }
    }

    // 构建仅助手接口可用的 HttpOnly、Strict Cookie，安全标记来自服务配置。
    private ResponseCookie guestCookie(String token) {
        // 构建仅助手路径可用的严格同站 Cookie，禁止脚本直接读取。
        return ResponseCookie.from("rag_guest_key", token)
                .httpOnly(true)
                .secure(tokenProperties.secureCookies())
                .sameSite("Strict")
                .path("/api/v1/assistant")
                .maxAge(Duration.ofDays(30))
                .build();
    }

    // 使用确定字符编码计算 SHA-256 摘要，供身份、内容或追踪校验使用。
    private byte[] sha256(String value) {
        try {
            // 对确定编码计算 SHA-256，用于内容身份或幂等一致性检查。
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (java.security.NoSuchAlgorithmException exception) {
            // 报告系统依赖或内部事实不完整，阻止输出伪成功结果。
            throw new IllegalStateException("SHA-256 is required.", exception);
        }
    }
}
