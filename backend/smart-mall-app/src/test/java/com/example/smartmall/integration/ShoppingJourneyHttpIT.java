// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.assertThat;

// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.test.JwtTestKeys;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Java 接口与签名地址构造工具。
import java.net.URI;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.*;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.*;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Duration;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Instant;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.Test;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.Timeout;
// 引入 Spring 测试依赖注入支持。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Spring 应用上下文及 HTTP 测试支持。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 Spring 随机端口读取支持。
import org.springframework.boot.test.web.server.LocalServerPort;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 认证与权限支持。
import org.springframework.security.crypto.password.PasswordEncoder;
// 引入 Spring 测试上下文生命周期隔离支持。
import org.springframework.test.annotation.DirtiesContext;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 Spring 容器参数动态注册支持。
import org.springframework.test.context.DynamicPropertySource;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.GenericContainer;
// 引入容器化依赖工具，提供真实隔离的基础设施测试环境。
import org.testcontainers.containers.MySQLContainer;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Container;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.junit.jupiter.Testcontainers;

// 使用实际本机 HTTP 覆盖一个买家、一个订单从注册到收货的链路，不使用业务替身。
/** One buyer and one order from registration through receipt over actual loopback HTTP; no mocks. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // 关闭测试启动横幅；限制测试日志级别。
        "spring.main.banner-mode=off", "logging.level.root=WARN",
        // 关闭RAG 恢复任务；关闭知识索引工作线程。
        "smart-mall.rag.recovery.enabled=false", "smart-mall.knowledge.index-worker.enabled=false",
        // 关闭商品增量工作线程；关闭订单超时任务。
        "smart-mall.search.product-worker.enabled=false", "smart-mall.trade.order-timeout.enabled=false",
        // 限定测试浏览器来源以验证 CORS。
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        // 配置合成的个人信息加密密钥。
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        // 配置合成的个人信息摘要密钥。
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        // 关闭ES 健康检查；关闭Redis 仓储扫描。
        "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 验证购物车、结算、支付与多仓发货全链路的集成行为。
class ShoppingJourneyHttpIT {
    // 创建 JSON 编解码器。
    private static final ObjectMapper JSON = new ObjectMapper();
    // 保存 测试登录口令，供本类场景共享。
    private static final String PASSWORD = "SyntheticJourney123!";
    // 保存 STAFF_A、STAFF_B、CATEGORY，供本类场景共享。
    private static final long STAFF_A = 919_001L, STAFF_B = 919_002L, CATEGORY = 919_003L,
            // 保存 商品主键起点、SKU、WAREHOUSE_A、WAREHOUSE_B，供后续测试步骤使用。
            PRODUCT = 919_004L, SKU = 919_005L, WAREHOUSE_A = 919_010L, WAREHOUSE_B = 919_011L;
    // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 隔离测试数据库名称；设置合成数据库用户名；设置合成测试口令。
            .withDatabaseName("smart_mall_shopping_journey_it").withUsername("test").withPassword("synthetic-test");
    // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    // 将下面的方法作为容器连接参数的动态配置来源。
    @DynamicPropertySource
    // 注册测试依赖的动态地址及合成安全配置。
    // 参数 r：动态配置注册器或当前响应。
    static void properties(DynamicPropertyRegistry r) {
        // 使用测试 MySQL 容器的 JDBC 地址。
        r.add("spring.datasource.url", MYSQL::getJdbcUrl);
        // 使用测试数据库用户名。
        r.add("spring.datasource.username", MYSQL::getUsername);
        // 使用容器合成数据库口令。
        r.add("spring.datasource.password", MYSQL::getPassword);
        // 使用 Redis 容器实际宿主地址。
        r.add("spring.data.redis.host", REDIS::getHost);
        // 使用 Redis 映射到宿主机的端口。
        r.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        // 配置测试 Redis 认证参数。
        r.add("spring.data.redis.password", () -> "");
        // 使用测试专用 JWT 私钥进行签名。
        r.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 使用测试专用 JWT 公钥验证令牌。
        r.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }
    // 注入测试应用实际端口，后续 HTTP 请求据此定位当前实例。
    @LocalServerPort int port;
    // 从测试上下文注入直接核对数据库事实的 JDBC 模板。
    @Autowired JdbcTemplate jdbc;
    // 从测试上下文注入测试用户密码编码器。
    @Autowired PasswordEncoder passwords;
    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建可追加的场景结果集合。
    private final List<Map<String, Object>> observations = new ArrayList<>();

    // 将下面的方法注册为独立测试用例。
    @Test
    // 为测试设置整体执行期限，防止并发或流式等待永久阻塞。
    @Timeout(90)
    // 验证买家结算、支付、两个仓库发货和确认收货的全链路，重放请求不产生重复事实。
    void registeredBuyerChecksOutPaysReceivesTwoWarehousesAndReplaysWithoutDuplicateFacts() throws Exception {
        // 准备双仓库存、商品和履约角色。
        seedCatalogAndStaff();
        // 场景 buyer-register：发送该步骤的真实业务请求并保留响应供后续核对。
        var registered = call("buyer-register", "POST", "/auth/register", null,
                // 绑定当前请求的明确业务字段，包括用户资料、收货地址或操作参数。
                Map.of("username", "journey_buyer", "phone", "13800138000", "password", PASSWORD, "agree", true), null, 201);
        // 计算当前配置项对应的接口路径。
        long buyerId = Long.parseLong(registered.path("user").path("id").asText());
        // 选取用户账户的 password_hash 查询值作为断言对象，后续检查其值、状态或可见性。
        assertThat(jdbc.queryForObject("SELECT password_hash FROM sys_user WHERE id = ?", String.class, buyerId)).startsWith("$2");
        // 场景 other-register：发送该步骤的真实业务请求并保留响应供后续核对。
        call("other-register", "POST", "/auth/register", null,
                // 绑定当前请求的明确业务字段，包括用户资料、收货地址或操作参数。
                Map.of("username", "journey_other", "phone", "13900139000", "password", PASSWORD, "agree", true), null, 201);
        // 通过登录接口取得对应角色的访问令牌，后续沿用该令牌验证权限变化。
        String buyer = login("journey_buyer"), other = login("journey_other"), staffA = login("journey_staff_a"), staffB = login("journey_staff_b");
        // 场景 buyer-me：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var me = call("buyer-me", "GET", "/auth/me", buyer, null, null, 200);
        // 断言 me中的 roles等于 "[\"CUSTOMER\"]"。
        assertThat(me.path("roles").toString()).isEqualTo("[\"CUSTOMER\"]");
        // 场景 public-product：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        call("public-product", "GET", "/products/" + PRODUCT, null, null, null, 200);
        // 场景 guest-orders-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 401（未认证拒绝）。
        call("guest-orders-denied", "GET", "/orders", null, null, null, 401);
        // 场景 cart-add：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        call("cart-add", "POST", "/cart/items", buyer, Map.of("skuId", SKU, "quantity", 3), null, 201);
        // 场景 address-create：发送该步骤的真实业务请求并保留响应供后续核对。
        var address = call("address-create", "POST", "/users/me/addresses", buyer,
                // 绑定当前请求的明确业务字段，包括用户资料、收货地址或操作参数。
                Map.of("receiver", "Synthetic buyer", "phone", "13800138000", "provinceCode", "110000",
                        // 设置cityCode、districtCode、detail、默认地址标记等结构化参数或证据字段。
                        "cityCode", "110100", "districtCode", "110105", "detail", "Synthetic road 1", "isDefault", true), null, 201);
        // 计算当前配置项对应的接口路径。
        String addressId = address.path("id").asText();
        // 场景 other-address-preview-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        call("other-address-preview-denied", "POST", "/checkout-previews", other, Map.of("addressId", addressId), null, 404);
        // 场景 checkout-preview：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var preview = call("checkout-preview", "POST", "/checkout-previews", buyer, Map.of("addressId", addressId), null, 200);
        // 断言 操作前的预览快照中的 ready为真。
        assertThat(preview.path("ready").asBoolean()).isTrue();
        // 断言 操作前的预览快照中的 结果列表等于 1。
        assertThat(preview.path("items").size()).isEqualTo(1);
        // 断言 操作前的预览快照中的 payAmount等于 "89.70"。
        assertThat(preview.path("payAmount").asText()).isEqualTo("89.70");
        // 计算当前配置项对应的接口路径。
        var request = Map.of("addressId", addressId, "previewToken", preview.path("previewToken").asText());
        // 场景 order-create：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        var order = call("order-create", "POST", "/orders", buyer, request, "journey-order", 201);
        // 计算当前配置项对应的接口路径。
        String orderId = order.path("id").asText();
        // 场景 order-replay-consumed-preview：重复提交以检验幂等重放或冲突处理，预期 200（成功响应）。
        var replay = call("order-replay-consumed-preview", "POST", "/orders", buyer, request, "journey-order", 200);
        // 断言 replay中的 主键等于 orderId。
        assertThat(replay.path("id").asText()).isEqualTo(orderId);
        // 断言 order中的 payAmount等于 "89.70"。
        assertThat(order.path("payAmount").asText()).isEqualTo("89.70");
        // 断言 mall_cart_item 表记录数为零。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mall_cart_item ci JOIN mall_cart c ON c.id = ci.cart_id WHERE c.user_id = ?", Integer.class, buyerId)).isZero();
        // 断言 库存的 SUM(reserved_qty) 查询值等于 3。
        assertThat(jdbc.queryForObject("SELECT SUM(reserved_qty) FROM mall_inventory WHERE sku_id = ?", Integer.class, SKU)).isEqualTo(3);
        // 场景 other-order-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        call("other-order-denied", "GET", "/orders/" + orderId, other, null, null, 404);
        // 保存 payment，供后续测试步骤使用。
        var payment = Map.of("orderId", orderId, "result", "SUCCESS");
        // 场景 other-payment-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        call("other-payment-denied", "POST", "/payments/mock-pay", other, payment, "journey-foreign-pay", 404);
        // 场景 buyer-payment：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        call("buyer-payment", "POST", "/payments/mock-pay", buyer, payment, "journey-pay", 201);
        // 场景 buyer-payment-replay：重复提交以检验幂等重放或冲突处理，预期 200（成功响应）。
        call("buyer-payment-replay", "POST", "/payments/mock-pay", buyer, payment, "journey-pay", 200);
        // 场景 buyer-staff-endpoint-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        call("buyer-staff-endpoint-denied", "GET", "/admin/fulfillment/orders", buyer, null, null, 403);
        // 保存 claimA，供后续测试步骤使用。
        String claimA = "/admin/fulfillment/orders/" + orderId + "/warehouses/" + WAREHOUSE_A + "/claim";
        // 保存 claimB，供后续测试步骤使用。
        String claimB = "/admin/fulfillment/orders/" + orderId + "/warehouses/" + WAREHOUSE_B + "/claim";
        // 场景 staff-wrong-warehouse-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        call("staff-wrong-warehouse-denied", "POST", claimB, staffA, null, null, 403);
        // 场景 staff-a-claim：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        var shipmentA = call("staff-a-claim", "POST", claimA, staffA, null, null, 201);
        // 计算当前配置项对应的接口路径。
        String idA = shipmentA.path("shipmentId").asText();
        // 场景 staff-a-ship：发送该步骤的真实业务请求并保留响应供后续核对。
        var first = call("staff-a-ship", "POST", "/admin/fulfillment/shipments/" + idA + "/ship", staffA,
                // 构造指定运单号的发货请求。
                shipBody("JOURNEY-HTTP-A"), null, 200);
        // 断言 first中的 orderStatus等于 "PICKING"。
        assertThat(first.path("orderStatus").asText()).isEqualTo("PICKING");
        // 场景 early-receipt-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        call("early-receipt-denied", "POST", "/orders/" + orderId + "/confirm", buyer, null, null, 409);
        // 场景 staff-b-claim：发送该步骤的真实业务请求并保留响应供后续核对，预期 201（创建成功）。
        var shipmentB = call("staff-b-claim", "POST", claimB, staffB, null, null, 201);
        // 计算当前配置项对应的接口路径。
        String idB = shipmentB.path("shipmentId").asText();
        // 场景 staff-other-shipment-denied：发送该步骤的真实业务请求并保留响应供后续核对。
        call("staff-other-shipment-denied", "POST", "/admin/fulfillment/shipments/" + idB + "/ship", staffA,
                // 构造指定运单号的发货请求。
                shipBody("JOURNEY-HTTP-B"), null, 403);
        // 场景 staff-b-ship：发送该步骤的真实业务请求并保留响应供后续核对。
        var second = call("staff-b-ship", "POST", "/admin/fulfillment/shipments/" + idB + "/ship", staffB,
                // 构造指定运单号的发货请求。
                shipBody("JOURNEY-HTTP-B"), null, 200);
        // 断言 second中的 orderStatus等于 "SHIPPED"。
        assertThat(second.path("orderStatus").asText()).isEqualTo("SHIPPED");
        // 场景 duplicate-shipping-denied：发送该步骤的真实业务请求并保留响应供后续核对。
        call("duplicate-shipping-denied", "POST", "/admin/fulfillment/shipments/" + idB + "/ship", staffB,
                // 构造指定运单号的发货请求。
                shipBody("JOURNEY-HTTP-B"), null, 409);
        // 场景 other-receipt-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        call("other-receipt-denied", "POST", "/orders/" + orderId + "/confirm", other, null, null, 404);
        // 场景 buyer-receipt：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        call("buyer-receipt", "POST", "/orders/" + orderId + "/confirm", buyer, null, null, 200);
        // 场景 buyer-receipt-replay：重复提交以检验幂等重放或冲突处理，预期 200（成功响应）。
        call("buyer-receipt-replay", "POST", "/orders/" + orderId + "/confirm", buyer, null, null, 200);
        // 场景 buyer-final-order：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var finalOrder = call("buyer-final-order", "GET", "/orders/" + orderId, buyer, null, null, 200);
        // 断言 finalOrder中的 状态等于 "COMPLETED"。
        assertThat(finalOrder.path("status").asText()).isEqualTo("COMPLETED");
        // 断言 finalOrder中的 payAmount等于 "89.70"。
        assertThat(finalOrder.path("payAmount").asText()).isEqualTo("89.70");
        // 断言 finalOrder中的 addressSnapshot、detail等于 "Synthetic road 1"。
        assertThat(finalOrder.path("addressSnapshot").path("detail").asText()).isEqualTo("Synthetic road 1");
        // 断言 count("SELECT COUNT(*) FROM mall_order")等于 1。
        assertThat(count("SELECT COUNT(*) FROM mall_order")).isEqualTo(1);
        // 断言 count("SELECT COUNT(*) FROM mall_payment WHERE status = 'SUCCESS'")等于 1。
        assertThat(count("SELECT COUNT(*) FROM mall_payment WHERE status = 'SUCCESS'")).isEqualTo(1);
        // 断言 count("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type = 'RESERVE'")等于 2。
        assertThat(count("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type = 'RESERVE'")).isEqualTo(2);
        // 断言 count("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type = 'SHIP_DEDUCT'")等于 2。
        assertThat(count("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type = 'SHIP_DEDUCT'")).isEqualTo(2);
        // 断言 count("SELECT SUM(reserved_qty) FROM mall_inventory")为零。
        assertThat(count("SELECT SUM(reserved_qty) FROM mall_inventory")).isZero();
        // 断言 count("SELECT SUM(on_hand_qty) FROM mall_inventory")等于 4。
        assertThat(count("SELECT SUM(on_hand_qty) FROM mall_inventory")).isEqualTo(4);
        // 断言 count("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type = 'ORDER'")等于 1。
        assertThat(count("SELECT COUNT(*) FROM ops_outbox_event WHERE aggregate_type = 'ORDER'")).isEqualTo(1);
        // 断言 count("SELECT SUM(shipped_qty) FROM mall_order_item")等于 3。
        assertThat(count("SELECT SUM(shipped_qty) FROM mall_order_item")).isEqualTo(3);
        // 断言 count("SELECT COUNT(*) FROM mall_order_status_log WHERE to_status = 'COMPLETED' AND accepted =…等于 1。
        assertThat(count("SELECT COUNT(*) FROM mall_order_status_log WHERE to_status = 'COMPLETED' AND accepted = 1")).isEqualTo(1);
        // 断言 count("SELECT COUNT(*) FROM mall_shipment_event WHERE event_type = 'SHIPPED'")等于 2。
        assertThat(count("SELECT COUNT(*) FROM mall_shipment_event WHERE event_type = 'SHIPPED'")).isEqualTo(2);
        // 确定当前场景的验收证据或合成资源文件路径。
        Path output = Path.of(System.getProperty("smartmall.gate.shopping-output", "target/gates/shopping-http.json"));
        // 创建本次验收证据的父目录，供结果写出。
        Files.createDirectories(output.toAbsolutePath().getParent());
        // 将请求与业务事实以可读 JSON 归档到测试输出目录。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(), Map.of("generatedAt", Instant.now().toString(),
                // 设置验证范围等结构化参数或证据字段。
                "scope", "Actual HTTP registration/login/cart/address/preview/order/mock payment/two warehouse shipment/receipt; no mocks or seeded order/payment/reservations",
                // 设置验证边界等结构化参数或证据字段。
                "limitations", "Synthetic catalog, stock and staff assignments; no real gateway, carrier callback, ES, provider or production capacity acceptance",
                // 设置HTTP 请求记录、业务事实、orders、successfulPayments、reserveLogs等结构化参数或证据字段。
                "requests", observations, "facts", Map.of("orders", 1, "successfulPayments", 1, "reserveLogs", 2,
                        // 设置shipDeductLogs、remainingOnHand、remainingReserved、shippedQuantity、orderOutbox等结构化参数或证据字段。
                        "shipDeductLogs", 2, "remainingOnHand", 4, "remainingReserved", 0, "shippedQuantity", 3, "orderOutbox", 1)));
    }

    // 构造指定运单号的发货请求。
    // 参数 tracking：本次合成运单号。
    private Map<String, Object> shipBody(String tracking) {
        // 返回Map.of("carrierCode", "SF", "carrierName", "Synthetic carrier", "trackingNo", tracking, "versi…，供场景后续操作或断言复用。
        return Map.of("carrierCode", "SF", "carrierName", "Synthetic carrier", "trackingNo", tracking, "version", 0);
    }
    // 通过实际登录接口换取访问令牌，后续请求沿用同一身份凭据。
    // 参数 account：合成登录账号。
    private String login(String account) throws Exception {
        // 场景 login-：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var data = call("login-" + account, "POST", "/auth/login", null, Map.of("account", account, "password", PASSWORD), null, 200);
        // 计算当前配置项对应的接口路径。
        String token = data.path("accessToken").asText();
        // 断言 token.isBlank()为假。
        assertThat(token.isBlank()).isFalse();
        // 返回身份访问令牌，供场景后续操作或断言复用。
        return token;
    }
    // 按给定名称、身份和预期状态发送请求，并检查响应，保留可核对的验收结果。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；key：幂等键、存储对象键或缓存键；status：预期 HTTP 状态码。
    private JsonNode call(String name, String method, String path, String token, Object body, String key, int status) throws Exception {
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path)).timeout(Duration.ofSeconds(10));
        // 仅在提供身份令牌时添加 Bearer 认证头。
        if (token != null) builder.header("Authorization", "Bearer " + token);
        // 按 (key != null) 条件决定是否处理当前请求或退出等待。
        if (key != null) builder.header("Idempotency-Key", key);
        // 仅在携带请求体时声明 JSON 内容类型，并按指定方法发送内容。
        if (body != null) builder.header("Content-Type", "application/json");
        // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
        var response = http.send(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                // 将显式参数序列化为 JSON 请求体，保持真实接口字段校验。
                : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(), HttpResponse.BodyHandlers.ofString());
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        observations.add(Map.of("case", name, "status", response.statusCode()));
        // 断言 HTTP 响应状态码等于 status。
        assertThat(response.statusCode()).as(name).isEqualTo(status);
        // 解析 HTTP 返回的 JSON，提取当前步骤的业务数据。
        var root = JSON.readTree(response.body());
        // 断言 响应 JSON 根节点中的 code等于 status < 400 ? "0"。
        assertThat(root.path("code").asText()).as(name + " code").isEqualTo(status < 400 ? "0"
                // 补充当前表达式的条件或值，使该测试分支与前面的业务状态对应。
                : Map.of(401, "ERR-004", 403, "ERR-003", 404, "ERR-005", 409, "ERR-006").get(status));
        // 解析统一响应并返回业务数据或登录令牌，供后续请求与断言使用。
        return root.path("data");
    }
    // 执行给定统计 SQL，作为接口外的数据库事实依据。
    // 参数 sql：用于直接核对数据库事实的 SQL。
    private int count(String sql) { return jdbc.queryForObject(sql, Integer.class); }
    // 写入商品、库存与两个仓库的履约人员。
    private void seedCatalogAndStaff() {
        // 按应用密码编码器生成合成用户的口令散列，以走真实登录校验。
        String encoded = passwords.encode(PASSWORD);
        // 逐个处理 new long[] {STAFF_A, STAFF_B}，验证每条记录或等待每个并发结果。
        for (long staff : new long[] {STAFF_A, STAFF_B}) {
            // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
            jdbc.update("INSERT INTO sys_user (id, username, password_hash, nickname, status) VALUES (?, ?, ?, 'Synthetic staff', 'ACTIVE')",
                    // 保存 staff、staff，供后续测试步骤使用。
                    staff, staff == STAFF_A ? "journey_staff_a" : "journey_staff_b", encoded);
            // 向用户角色关联授予 场景指定角色，使当前数据库角色成为权限校验依据。
            jdbc.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = 'FULFILLMENT_OPERATOR'", staff);
        }
        // 向商品分类写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_category (id, category_code, name, level, path, status) VALUES (?, 'JOURNEY', 'Synthetic category', 1, '/', 'ENABLED')", CATEGORY);
        // 向商品写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_product (id, product_no, category_id, title, status, created_by, updated_by) VALUES (?, 'JOURNEY-P', ?, 'Synthetic product', 'ON_SALE', ?, ?)", PRODUCT, CATEGORY, STAFF_A, STAFF_A);
        // 向SKU写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_sku (id, product_id, sku_code, spec_json, spec_hash, sale_price, status) VALUES (?, ?, 'JOURNEY-S', JSON_OBJECT('color','black'), UNHEX(SHA2('synthetic',256)), 29.90, 'ENABLED')", SKU, PRODUCT);
        // 向仓库写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_warehouse (id, warehouse_code, name, status) VALUES (?, 'JOURNEY-A', 'Synthetic A', 'ENABLED'), (?, 'JOURNEY-B', 'Synthetic B', 'ENABLED')", WAREHOUSE_A, WAREHOUSE_B);
        // 向库存写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO mall_inventory (id, warehouse_id, sku_id, on_hand_qty, reserved_qty) VALUES (919020, ?, ?, 2, 0), (919021, ?, ?, 5, 0)", WAREHOUSE_A, SKU, WAREHOUSE_B, SKU);
        // 向sys_user_warehouse 表写入合成前置记录，固定后续接口与事务断言的起点。
        jdbc.update("INSERT INTO sys_user_warehouse (user_id, warehouse_id, assigned_by) VALUES (?, ?, ?), (?, ?, ?)", STAFF_A, WAREHOUSE_A, STAFF_A, STAFF_B, WAREHOUSE_B, STAFF_A);
    }
}
