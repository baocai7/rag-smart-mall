// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 when，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.when;

// 引入被测 RAG 协作者或数据模型 RagConversationOwnerResolver。
import com.example.smartmall.rag.application.RagConversationOwnerResolver;
// 引入被测 RAG 协作者或数据模型 ConversationOwner。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入 AuthTokenProperties，供当前测试构造依赖、输入或读取结果。
import com.example.smartmall.auth.application.AuthTokenProperties;
// 引入 HTTP 测试类型 Cookie，验证请求、Cookie 或 SSE 响应。
import jakarta.servlet.http.Cookie;
// 引入时间类型 Duration，固定测试时钟或计算超时边界。
import java.time.Duration;
// 引入 SecureRandom，供当前测试构造依赖、输入或读取结果。
import java.security.SecureRandom;
// 引入共享类型 ApiException，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.ApiException;
// 引入共享类型 ErrorCode，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.ErrorCode;
// 引入共享类型 CurrentPrincipal，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入共享类型 CurrentPrincipalProvider，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入集合或工具类型 Optional，构造有界测试输入与结果。
import java.util.Optional;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 JUnit 的 ExtendWith，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.extension.ExtendWith;
// 引入 Mockito 的 Mock，用于模拟依赖行为或核对调用边界。
import org.mockito.Mock;
// 引入 Mockito 的 MockitoExtension，用于模拟依赖行为或核对调用边界。
import org.mockito.junit.jupiter.MockitoExtension;
// 引入 HTTP 测试类型 MockHttpServletRequest，验证请求、Cookie 或 SSE 响应。
import org.springframework.mock.web.MockHttpServletRequest;
// 引入 HTTP 测试类型 MockHttpServletResponse，验证请求、Cookie 或 SSE 响应。
import org.springframework.mock.web.MockHttpServletResponse;

// 启用 Mockito 的 JUnit 扩展，初始化模拟对象并检查桩配置。
@ExtendWith(MockitoExtension.class)
// 认证用户与游客 Cookie 的会话归属解析测试。
class RagConversationOwnerResolverTests {

    // 由 Mockito 注入独立模拟对象，隔离真实外部依赖。
    @Mock
    // 保留当前登录主体提供器，用于模拟缺失身份或执行中换号，由初始化方法重新创建。
    private CurrentPrincipalProvider principalProvider;

    // 构造测试认证 Cookie 配置；这里只使用固定合成标识和有效期。
    private AuthTokenProperties tokenProperties() {
        // 返回本辅助方法构造或捕获的业务结果，供调用方断言使用。
        return new AuthTokenProperties("issuer", "audience", "kid", Duration.ofMinutes(15),
                Duration.ofDays(30), "refresh", "csrf", false);
    }

    @Test
    // 验证已登录主体直接转换为用户所有者，不混入游客摘要。
    void convertsAuthenticatedPrincipalToUserOwnerWithoutGuestHash() {
        // 设置读取当前登录主体，以便复核身份是否改变时返回 Optional.of(。
        when(principalProvider.current()).thenReturn(Optional.of(
                new CurrentPrincipal(42L, java.util.Set.of("CUSTOMER"), java.util.Set.of())));

        // 创建会话身份解析器，区分登录账号与游客 Cookie，注入当前测试的模拟协作者。
        ConversationOwner owner = new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom())
                .requireAuthenticatedOwner();

        // 检查登录账号编号应等于 42L。
        assertThat(owner.userId()).isEqualTo(42L);
        // 检查是否为游客所有者应为假。
        assertThat(owner.isGuest()).isFalse();
        // 检查仅供游客归属校验的凭证摘要应为空。
        assertThat(owner.guestKeyHash()).isNull();
    }

    @Test
    // 验证必须登录的入口缺少主体时返回未认证，不能自动转为游客。
    void rejectsMissingPrincipalWithoutCreatingGuestFallback() {
        // 设置读取当前登录主体，以便复核身份是否改变时返回空值，模拟身份、会话或活动提示词缺失。
        when(principalProvider.current()).thenReturn(Optional.empty());

        // 验证非法参数不能构造领域类型 RagConversationOwnerResolver；后续核对具体拒绝类型。
        assertThatThrownBy(() -> new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom())
                .requireAuthenticatedOwner())
                // 要求前述实际结果异常类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((ApiException) error).errorCode())
                // 要求前述实际结果等于 ErrorCode.UNAUTHORIZED。
                .isEqualTo(ErrorCode.UNAUTHORIZED);
    }

    @Test
    // 验证游客凭证使用 HttpOnly、Strict 同站和限定路径 Cookie，后续请求复用同一摘要身份。
    void createsHttpOnlyGuestCookieAndReusesItsHash() {
        // 设置读取当前登录主体，以便复核身份是否改变时返回空值，模拟身份、会话或活动提示词缺失。
        when(principalProvider.current()).thenReturn(Optional.empty());
        // 创建会话身份解析器，区分登录账号与游客 Cookie，注入当前测试的模拟协作者。
        var resolver = new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom());
        // 准备第一次不带游客 Cookie 的模拟请求。
        var firstRequest = new MockHttpServletRequest();
        // 准备首次请求的响应，用于提取服务器颁发的游客 Cookie。
        var firstResponse = new MockHttpServletResponse();
        // 准备第一次结果或首次注册的取消回调计数。
        ConversationOwner first = resolver.resolve(firstRequest, firstResponse);

        // 检查是否为游客所有者应为真。
        assertThat(first.isGuest()).isTrue();
        // 准备服务端实际写出的 Set-Cookie 响应头。
        String setCookie = firstResponse.getHeader("Set-Cookie");
        // 检查服务端实际写出的 Set-Cookie 响应头应包含 "HttpOnly"。
        assertThat(setCookie).startsWith("rag_guest_key=").contains("HttpOnly").contains("SameSite=Strict")
                // 要求前述实际结果包含 "Path=/api/v1/assistant"。
                .contains("Path=/api/v1/assistant");
        // 准备从响应头中提取的游客 Cookie 值，或当前生成取消令牌。
        String token = setCookie.substring("rag_guest_key=".length(), setCookie.indexOf(';'));

        // 准备携带首次颁发游客 Cookie 的后续模拟请求。
        var secondRequest = new MockHttpServletRequest();
        // 向模拟请求放入游客 Cookie，验证后续请求的归属复用或非法凭证拒绝。
        secondRequest.setCookies(new Cookie("rag_guest_key", token));
        // 准备第二次请求或第二个事件，用于检查重用和增量边界。
        ConversationOwner second = resolver.resolve(secondRequest, new MockHttpServletResponse());
        // 检查第二次请求或第二个事件，用于检查重用和增量边界应等于 first。
        assertThat(second).isEqualTo(first);
    }

    @Test
    // 验证允许创建游客身份的入口遇到非法旧 Cookie 时生成新凭证。
    void rotatesMalformedGuestCookie() {
        // 设置读取当前登录主体，以便复核身份是否改变时返回空值，模拟身份、会话或活动提示词缺失。
        when(principalProvider.current()).thenReturn(Optional.empty());
        // 创建会话身份解析器，区分登录账号与游客 Cookie，注入当前测试的模拟协作者。
        var resolver = new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom());
        // 准备具有明确消息、会话和可选导购版本的请求。
        var request = new MockHttpServletRequest();
        // 向模拟请求放入游客 Cookie，验证后续请求的归属复用或非法凭证拒绝。
        request.setCookies(new Cookie("rag_guest_key", "bad"));
        // 准备业务返回值或模拟 HTTP 响应，供状态与响应头断言。
        var response = new MockHttpServletResponse();

        // 准备本次测试会话的归属身份。
        ConversationOwner owner = resolver.resolve(request, response);

        // 检查是否为游客所有者应为真。
        assertThat(owner.isGuest()).isTrue();
        // 检查实际写入的 HTTP 响应头；接下来的断言核对精确值、顺序或可用性。
        assertThat(response.getHeader("Set-Cookie")).startsWith("rag_guest_key=");
    }

    @Test
    // 验证同时存在登录主体与游客 Cookie 时以登录账号作为会话所有者。
    void authenticatedOwnerTakesPrecedenceOverGuestCookie() {
        // 设置读取当前登录主体，以便复核身份是否改变时返回 Optional.of(。
        when(principalProvider.current()).thenReturn(Optional.of(
                new CurrentPrincipal(42L, java.util.Set.of("CUSTOMER"), java.util.Set.of())));
        // 创建会话身份解析器，区分登录账号与游客 Cookie，注入当前测试的模拟协作者。
        var resolver = new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom());
        // 准备具有明确消息、会话和可选导购版本的请求。
        var request = new MockHttpServletRequest();
        // 向模拟请求放入游客 Cookie，验证后续请求的归属复用或非法凭证拒绝。
        request.setCookies(new Cookie("rag_guest_key", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"));

        // 准备本次测试会话的归属身份。
        ConversationOwner owner = resolver.resolve(request, new MockHttpServletResponse());

        // 检查登录账号编号应等于 42L。
        assertThat(owner.userId()).isEqualTo(42L);
        // 检查是否为游客所有者应为假。
        assertThat(owner.isGuest()).isFalse();
    }

    @Test
    // 验证解析既有会话身份时拒绝缺失或非法游客 Cookie，不能签发新凭证冒充原身份。
    void existingOwnerResolutionRejectsMissingGuestCookieWithoutMintingOne() {
        // 设置读取当前登录主体，以便复核身份是否改变时返回空值，模拟身份、会话或活动提示词缺失。
        when(principalProvider.current()).thenReturn(Optional.empty());
        // 创建会话身份解析器，区分登录账号与游客 Cookie，注入当前测试的模拟协作者。
        var resolver = new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom());

        // 验证只解析已有的登录身份或游客 Cookie，不创建新游客凭证必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> resolver.resolveExisting(new MockHttpServletRequest()))
                // 要求前述实际结果异常类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((ApiException) error).errorCode())
                // 要求前述实际结果等于 ErrorCode.UNAUTHORIZED。
                .isEqualTo(ErrorCode.UNAUTHORIZED);
        // 准备携带无效游客凭证的模拟 HTTP 请求。
        var malformed = new MockHttpServletRequest();
        // 向模拟请求放入游客 Cookie，验证后续请求的归属复用或非法凭证拒绝。
        malformed.setCookies(new Cookie("rag_guest_key", "invalid"));
        // 验证只解析已有的登录身份或游客 Cookie，不创建新游客凭证必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> resolver.resolveExisting(malformed))
                // 要求前述实际结果异常类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 从前述结果提取业务字段，再比较其值、顺序或错误码。
                .extracting(error -> ((ApiException) error).errorCode())
                // 要求前述实际结果等于 ErrorCode.UNAUTHORIZED。
                .isEqualTo(ErrorCode.UNAUTHORIZED);
    }

    @Test
    // 验证合法游客 Cookie 在只读身份解析中恢复原所有者。
    void existingOwnerResolutionReusesValidGuestCookie() {
        // 设置读取当前登录主体，以便复核身份是否改变时返回空值，模拟身份、会话或活动提示词缺失。
        when(principalProvider.current()).thenReturn(Optional.empty());
        // 创建会话身份解析器，区分登录账号与游客 Cookie，注入当前测试的模拟协作者。
        var resolver = new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom());
        // 准备首次请求的响应，用于提取服务器颁发的游客 Cookie。
        var firstResponse = new MockHttpServletResponse();
        // 准备仓储创建完成后应原样返回的实体。
        ConversationOwner created = resolver.resolve(new MockHttpServletRequest(), firstResponse);
        // 准备服务端实际写出的 Set-Cookie 响应头。
        String setCookie = firstResponse.getHeader("Set-Cookie");
        // 准备从响应头中提取的游客 Cookie 值，或当前生成取消令牌。
        String token = setCookie.substring("rag_guest_key=".length(), setCookie.indexOf(';'));
        // 准备具有明确消息、会话和可选导购版本的请求。
        var request = new MockHttpServletRequest();
        // 向模拟请求放入游客 Cookie，验证后续请求的归属复用或非法凭证拒绝。
        request.setCookies(new Cookie("rag_guest_key", token));

        // 检查只解析已有的登录身份或游客 Cookie，不创建新游客凭证后的结果应等于 created。
        assertThat(resolver.resolveExisting(request)).isEqualTo(created);
    }

    @Test
    // 验证游客身份解析必须持有合法游客 Cookie，且不带用户编号。
    void guestOwnerResolutionRequiresGuestCookie() {
        // 创建会话身份解析器，区分登录账号与游客 Cookie，注入当前测试的模拟协作者。
        var resolver = new RagConversationOwnerResolver(principalProvider, tokenProperties(), new SecureRandom());
        // 准备首次请求的响应，用于提取服务器颁发的游客 Cookie。
        var firstResponse = new MockHttpServletResponse();
        // 设置读取当前登录主体，以便复核身份是否改变时返回空值，模拟身份、会话或活动提示词缺失。
        when(principalProvider.current()).thenReturn(Optional.empty());
        // 解析登录主体或按需创建合法游客 Cookie 身份。
        resolver.resolve(new MockHttpServletRequest(), firstResponse);
        // 准备服务端实际写出的 Set-Cookie 响应头。
        String setCookie = firstResponse.getHeader("Set-Cookie");
        // 准备从响应头中提取的游客 Cookie 值，或当前生成取消令牌。
        String token = setCookie.substring("rag_guest_key=".length(), setCookie.indexOf(';'));
        // 准备具有明确消息、会话和可选导购版本的请求。
        var request = new MockHttpServletRequest();
        // 向模拟请求放入游客 Cookie，验证后续请求的归属复用或非法凭证拒绝。
        request.setCookies(new Cookie("rag_guest_key", token));

        // 准备本次测试会话的归属身份。
        ConversationOwner owner = resolver.resolveGuestOwner(request);

        // 检查是否为游客所有者应为真。
        assertThat(owner.isGuest()).isTrue();
        // 检查登录账号编号应为空。
        assertThat(owner.userId()).isNull();
    }
}
