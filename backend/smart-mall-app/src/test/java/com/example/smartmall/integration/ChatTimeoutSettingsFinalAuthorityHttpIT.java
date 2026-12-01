package com.example.smartmall.integration;

// 提供可读的结果断言，用于检查业务字段与持久化事实。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AccessTokenIssuer 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.auth.domain.AccessTokenIssuer;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 按字段读取响应 JSON，避免把接口载荷转换成生产 DTO。
import com.fasterxml.jackson.databind.JsonNode;
// 编解码请求、响应、事件载荷和测试报告 JSON。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 HikariDataSource，为本场景提供所需的运行或测试能力。
import com.zaxxer.hikari.HikariDataSource;
// 构造指向随机端口的本地 HTTP 地址。
import java.net.URI;
// 使用 JDK HTTP 客户端发送真实请求并读取响应。
import java.net.http.*;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 表达连接、执行、租约或缓存的时间限制。
import java.time.Duration;
// 记录 UTC 时间点和校验报告生成时间。
import java.time.Instant;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 使用 JUnit 测试与生命周期注解，编排场景和资源释放。
import org.junit.jupiter.api.*;
// 注入应用的真实组件，验证实际业务实现。
import org.springframework.beans.factory.annotation.Autowired;
// 启动 Spring 应用上下文，验证真实组件协作。
import org.springframework.boot.test.context.SpringBootTest;
// 获取测试应用随机分配的 HTTP 端口。
import org.springframework.boot.test.web.server.LocalServerPort;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 为合成用户生成与真实认证兼容的密码摘要。
import org.springframework.security.crypto.password.PasswordEncoder;
// 在测试类结束后关闭并丢弃上下文，隔离探针与容器配置。
import org.springframework.test.annotation.DirtiesContext;
// 把动态容器地址注册为 Spring 属性。
import org.springframework.test.context.DynamicPropertyRegistry;
// 标记动态属性注册入口。
import org.springframework.test.context.DynamicPropertySource;
// 使用测试容器启动真实数据库、Redis、搜索或对象存储依赖。
import org.testcontainers.containers.*;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "smart-mall.model.daily-budget.chat-calls=100", "smart-mall.model.daily-budget.embedding-calls=1000", "smart-mall.chat.request-timeout=6s", "smart-mall.chat.max-retries=0", "spring.main.banner-mode=off", "spring.datasource.hikari.connection-timeout=500", "logging.level.root=WARN", "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=1", "smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false", "smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false", "smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.base-url=", "smart-mall.chat.api-key=", "smart-mall.embedding.base-url=", "smart-mall.embedding.api-key=", "management.health.elasticsearch.enabled=false", "spring.data.redis.repositories.enabled=false"
})
// 本集成测试发布超时配置后调用真实 HTTP 客户端，验证配置对实际调用耗时与失败边界的影响。
class ChatTimeoutSettingsFinalAuthorityHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON = new ObjectMapper();
    // 定义合成测试账号的固定密码，仅用于本测试创建和登录的账号。
    static final String PASSWORD = "SyntheticChatTimeoutFence123!";
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("chat_timeout_settings_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name -> false).withExposedPorts(6379);
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        // 绑定合成容器数据库账号；绑定 Redis 的实际主机与映射端口。
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("spring.data.redis.host",REDIS::getHost);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379)); r.add("spring.data.redis.password",()->"");
        // 将数据源指向当前 MySQL 容器。
        r.add("smart-mall.chat.base-url",ChatTimeoutSettingsFinalAuthorityHttpIT::providerUrl);
        // 注册 smart-mall.chat.api-key 的测试值；注册 synthetic-timeout-placeholder 的测试值。
        r.add("smart-mall.chat.api-key",()->"synthetic-timeout-placeholder");
        // 注册 smart-mall.chat.model-name 的测试值；注册 synthetic-timeout-model 的测试值。
        r.add("smart-mall.chat.model-name",()->"synthetic-timeout-model");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入测试应用随机监听端口，供本地 HTTP 请求拼接地址。
    @LocalServerPort int port;
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 passwords 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired PasswordEncoder passwords;
    // 注入 pool 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired HikariDataSource pool;
    // 注入 issuer 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired AccessTokenIssuer issuer;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> observations=new ArrayList<>();
    // 注入 client 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired com.example.smartmall.rag.domain.ChatClient client;
    // 注入 budget 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired com.example.smartmall.bootstrap.model.RedisModelCallBudget budget;
    // 保存服务商，供后续步骤读取、传递或核对本次业务结果。
    static com.sun.net.httpserver.HttpServer provider;
    // 保存服务商Threads，供后续步骤读取、传递或核对本次业务结果。
    static java.util.concurrent.ExecutorService providerThreads;
    // 定义MODE场景常量，为后续业务输入与断言提供稳定基准。
    static final java.util.concurrent.atomic.AtomicReference<String> MODE=new java.util.concurrent.atomic.AtomicReference<>("FAST");
    // 定义服务商调用计数场景常量，为后续业务输入与断言提供稳定基准。
    static final java.util.concurrent.atomic.AtomicInteger CALLS=new java.util.concurrent.atomic.AtomicInteger();
    // 定义认证有效场景常量，为后续业务输入与断言提供稳定基准。
    static final java.util.concurrent.atomic.AtomicBoolean AUTH_VALID=new java.util.concurrent.atomic.AtomicBoolean(true);
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> transport=new ArrayList<>();
    // 定义配置键场景常量，为后续业务输入与断言提供稳定基准。
    static final String KEY="model.chat-request-timeout";
    // 定义消息场景常量，为后续业务输入与断言提供稳定基准。
    static final com.example.smartmall.rag.domain.ChatClient.ChatRequest MESSAGE=new com.example.smartmall.rag.domain.ChatClient.ChatRequest(
            List.of(new com.example.smartmall.rag.domain.ChatClient.Message("user","synthetic timeout question")),64,0);
    // 返回本地模拟服务商地址，使应用的真实 HTTP 客户端访问可控端点。
    static synchronized String providerUrl() {
        // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
        if(provider==null)try {
            // 在本地回环地址的随机端口创建合成服务商，避免占用固定端口。
            provider=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
            // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
            providerThreads=java.util.concurrent.Executors.newCachedThreadPool(r->{Thread t=new Thread(r,"synthetic-timeout-provider");t.setDaemon(true);return t;});
            // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
            provider.setExecutor(providerThreads);provider.createContext("/v1/chat/completions",exchange->{
                // 原子累计实际调用或预算次数，让并发与重试断言使用可靠计数。
                CALLS.incrementAndGet();String mode=MODE.get();
                // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
                if(!"Bearer synthetic-timeout-placeholder".equals(exchange.getRequestHeaders().getFirst("Authorization")))AUTH_VALID.set(false);
                // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
                try {
                    // 读取模拟服务实际收到的请求体，校验客户端载荷或记录提示词。
                    exchange.getRequestBody().readAllBytes();
                    // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
                    if(mode.equals("STREAM_BODY_DELAY")) {
                        // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
                        exchange.getResponseHeaders().set("Content-Type","text/event-stream");exchange.sendResponseHeaders(200,0);
                        // 向真实 HTTP 响应流写出合成字节，验证客户端实际读取行为。
                        var out=exchange.getResponseBody();out.write(": ready\n\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));out.flush();
                        // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
                        Thread.sleep(3300);
                        // 向真实 HTTP 响应流写出合成字节，验证客户端实际读取行为。
                        out.write("data: {\"choices\":[{\"delta\":{\"content\":\"synthetic-stream\"}}]}\n\ndata: [DONE]\n\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));out.flush();
                    // 进入与前一条件相反的路径，验证另一组业务状态或故障结果。
                    } else {
                        // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
                        if(mode.equals("HEADERS_DELAY"))Thread.sleep(3400);
                        // 把合成正文编码为指定字符集的字节，用于真实 HTTP 或对象存储读写。
                        byte[] bytes="{\"choices\":[{\"message\":{\"content\":\"synthetic-completion\"},\"finish_reason\":\"stop\"}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                        // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
                        exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(200,bytes.length);exchange.getResponseBody().write(bytes);
                    }
                // 捕获等待中断并恢复中断标志，使取消信号不会被测试代码吞掉。
                } catch(InterruptedException e){Thread.currentThread().interrupt();}
                // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
                catch(java.io.IOException e){/* Timed-out synthetic requests can close before the delayed write. */}
                // 在异常与正常结束时都执行必要的资源释放或状态复位。
                finally {exchange.close();}
            // 启动本地合成服务商，让生产 HTTP 客户端访问可控响应。
            });provider.start();
        // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
        } catch(java.io.IOException e){throw new IllegalStateException("Synthetic provider could not start",e);}
        // 返回当前计算结果，供调用方继续业务验证。
        return "http://127.0.0.1:"+provider.getAddress().getPort()+"/v1";
    }
    // 停止模拟服务商，释放本地监听与执行线程。
    @AfterAll static void stopProvider(){if(provider!=null)provider.stop(0);if(providerThreads!=null)providerThreads.shutdownNow();}
    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(180)
    // 发布超时配置后调用真实 HTTP 客户端，验证配置对实际调用耗时与失败边界的影响。
    void publishesTimeoutAndDemonstratesTheActualHttpBoundary()throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        fixtures();String admin=login(1),customer=login(2),operator=login(3),secondAdmin=login(4);
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        request("anonymous",null,"GET",path(),null,401);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        request("customer-denied",customer,"GET",path(),null,403);
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 403（当前权限不足）。
        request("operator-publish-denied",operator,"POST",path(),body(0,3),403);
        // 保存携带伪角色的身份，供后续步骤读取、传递或核对本次业务结果。
        String forged=issuer.issue(950002,"synthetic-timeout-forged",List.of("PLATFORM_ADMIN")).value();
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 403（当前权限不足）。
        request("high-jwt-claim-denied",forged,"POST",path(),body(0,3),403);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var initial=data(request("deployment-timeout",admin,"GET",path(),null,200));
        // 核对 JSON 中的effective / 版本号，确认实际业务数据符合本场景的期望值。
        assertThat(initial.path("effective").path("version").asInt()).isZero();
        // 核对 JSON 中的effective / HTTP 请求超时，确认实际业务数据符合本场景的期望值。
        assertThat(initial.path("effective").path("requestTimeout").asText()).isEqualTo("PT6S");
        // 核对 JSON 中的历史，确认实际业务数据符合本场景的期望值。
        assertThat(initial.path("history").size()).isZero();
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        MODE.set("HEADERS_DELAY");long started=System.nanoTime();
        // 核对依赖客户端与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(client.complete(MESSAGE).text()).isEqualTo("synthetic-completion");
        // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
        transport.add(Map.of("case","deployment-6s-accepts-3.4s-header-delay","elapsedMillis",elapsed(started),"result","SUCCESS"));
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var first=request("publish-3s",admin,"POST",path(),body(0,3),200);assertAudit(1,first);
        // 核对 JSON 中的HTTP 请求超时，确认实际业务数据符合本场景的期望值。
        assertThat(data(first).path("requestTimeout").asText()).isEqualTo("PT3S");
        // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
        started=System.nanoTime();
        // 断言该操作被拒绝或失败并抛出 ChatProviderUnavailableException，验证异常路径不会按成功处理。
        org.assertj.core.api.Assertions.assertThatThrownBy(()->client.complete(MESSAGE)).isInstanceOf(com.example.smartmall.rag.domain.ChatProviderUnavailableException.class);
        // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
        transport.add(Map.of("case","published-3s-rejects-3.4s-header-delay","elapsedMillis",elapsed(started),"result","TYPED_UNAVAILABLE"));
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(CALLS.get()).isEqualTo(2);assertThat(budget.snapshot().chatUsed()).isEqualTo(2);
        // 提交过期版本或冲突输入，验证乐观锁及幂等约束，预期 409（状态或版本冲突）。
        request("stale-version",admin,"POST",path(),body(0,4),409);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(String invalid:List.of("{}","null",body(1,3)+" {}",body(1,3).replace("true","false"),body(1,3).replace("true","\"true\""),
                // 构造场景请求数据，提供业务接口要求的字段与版本前提。
                body(1,3).replace("\"requestTimeoutSeconds\":3","\"requestTimeoutSeconds\":3.0"),body(1,2),body(1,61),
                // 构造场景请求数据，提供业务接口要求的字段与版本前提。
                body(1,3).replace("{","{\"url\":\"other\","),body(1,3).replace("{","{\"confirmed\":true,")))
            // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
            request("strict-body-"+observations.size(),admin,"POST",path(),invalid,400);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        request("read-query",admin,"GET",path()+"?configKey=other",null,400);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        request("publish-query",admin,"POST",path()+"?role=PLATFORM_ADMIN",body(1,4),400);
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var a=http.sendAsync(build(admin,"POST",path(),body(1,4)),HttpResponse.BodyHandlers.ofString());
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var b=http.sendAsync(build(secondAdmin,"POST",path(),body(1,5)),HttpResponse.BodyHandlers.ofString());
        // 在限定时间内等待异步结果，使权限撤销或并发提交完成后再继续断言。
        var one=a.get(10,java.util.concurrent.TimeUnit.SECONDS);var two=b.get(10,java.util.concurrent.TimeUnit.SECONDS);
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case","concurrent-publication-a","status",one.statusCode()));observations.add(Map.of("case","concurrent-publication-b","status",two.statusCode()));
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        assertThat(List.of(one.statusCode(),two.statusCode())).containsExactlyInAnyOrder(200,409);assertThat(versions()).isEqualTo(2);assertThat(audits()).isEqualTo(2);
        // 核对依赖客户端与预期一致，检查业务状态或持久化结果是否按约定变化。
        started=System.nanoTime();assertThat(client.complete(MESSAGE).text()).isEqualTo("synthetic-completion");
        // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
        transport.add(Map.of("case","published-4-or-5s-accepts-same-3.4s-header-delay","elapsedMillis",elapsed(started),"result","SUCCESS"));
        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE synthetic_timeout_fault SET enabled=1 WHERE id=1");
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("audit-refusal-rolls-back-publication",admin,"POST",path(),body(2,3),503);
        // 核对versions与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(versions()).isEqualTo(2);assertThat(audits()).isEqualTo(2);
        // 断言数据库事实：查询sys_config的实际数据，供接口结果或业务状态断言使用。
        assertThat(jdbc.queryForObject("SELECT version_no FROM sys_config WHERE config_key=? AND status='ACTIVE'",Integer.class,KEY)).isEqualTo(2);
        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE synthetic_timeout_fault SET enabled=0 WHERE id=1");
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var recovered=request("audit-recovery",admin,"POST",path(),body(2,3),200);assertAudit(3,recovered);
        // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
        MODE.set("STREAM_BODY_DELAY");var deltas=new ArrayList<com.example.smartmall.rag.domain.ChatClient.ChatDelta>();started=System.nanoTime();
        // 调用场景业务接口并保存结果供后续验证。
        client.stream(MESSAGE,deltas::add);long streamMillis=elapsed(started);
        // 核对响应或文件输入流Millis的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(streamMillis).isGreaterThanOrEqualTo(3000);assertThat(deltas).anyMatch(d->"synthetic-stream".equals(d.text()));assertThat(deltas.getLast().done()).isTrue();
        // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
        transport.add(Map.of("case","headers-immediate-body-after-3.3s-is-not-cut-off-by-request-timeout","elapsedMillis",streamMillis,"result","STREAM_DONE","notWholeSseDeadline",true));
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(CALLS.get()).isEqualTo(4);assertThat(budget.snapshot().chatUsed()).isEqualTo(4);
        // 断言数据库事实：撤销数据库中的用户角色或角色权限，验证旧令牌不再拥有原授权。
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 950001)).isEqualTo(1);
        // 复用撤权前取得的令牌调用，确认当前权限检查生效，预期 403（当前权限不足）。
        try {request("same-jwt-actor-role-revoked-read",admin,"GET",path(),null,403);request("same-jwt-actor-role-revoked-publish",admin,"POST",path(),body(3,4),403);}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally {jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", 950001);}
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        request("actor-role-restored",admin,"GET",path(),null,200);
        // 直接改变sys_config的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('requestTimeoutSeconds',0) WHERE config_key=? AND status='ACTIVE'",KEY);
        // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
        request("corrupt-settings",admin,"GET",path(),null,503);
        // 断言该操作被拒绝或失败并抛出 ApiException，验证异常路径不会按成功处理。
        org.assertj.core.api.Assertions.assertThatThrownBy(()->client.complete(MESSAGE)).isInstanceOf(com.example.smartmall.shared.error.ApiException.class);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(CALLS.get()).isEqualTo(4);assertThat(budget.snapshot().chatUsed()).isEqualTo(4);
        // 直接改变sys_config的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('requestTimeoutSeconds',3) WHERE config_key=? AND status='ACTIVE'",KEY);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        request("corrupt-settings-repair",admin,"GET",path(),null,200);
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var holdOne=pool.getConnection();var holdTwo=pool.getConnection()){request("database-pool-unavailable",admin,"POST",path(),body(3,4),503);}
        // 核对 JSON 中的历史，确认实际业务数据符合本场景的期望值。
        var finalRead=data(request("database-recovery-history",admin,"GET",path(),null,200));assertThat(finalRead.path("history").size()).isEqualTo(3);
        // 核对 JSON 中的历史 / 版本号，确认实际业务数据符合本场景的期望值。
        assertThat(finalRead.path("history").get(0).path("version").asInt()).isEqualTo(3);assertThat(versions()).isEqualTo(3);assertThat(audits()).isEqualTo(3);
        // 断言数据库事实：统计sys_config的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=? AND status='ACTIVE'",Integer.class,KEY)).isEqualTo(1);
        // 断言认证有效为零，确认失败或拒绝路径没有额外副作用。
        assertThat(AUTH_VALID.get()).isTrue();assertThat(budget.snapshot().embeddingUsed()).isZero();
        // 断言数据库事实：统计场景数据的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        for(String table:List.of("ai_chat_message","ai_trace","ops_index_job"))assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)).isZero();
    }
    // 提取或构造elapsed，供后续业务断言准确定位当前场景数据。
    long elapsed(long start){return java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);}
    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    void fixtures(){
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        for(int n=1;n<=4;n++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic timeout settings','ACTIVE')",950000+n,"chat_timeout_"+n,passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",950000+n,List.of("PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR","PLATFORM_ADMIN").get(n-1));}
        // 建立测试故障控制表，通过开关控制后续 SQL 失败时机。
        jdbc.execute("CREATE TABLE synthetic_timeout_fault (id INT PRIMARY KEY,enabled INT NOT NULL)");jdbc.update("INSERT INTO synthetic_timeout_fault VALUES(1,0)");
        // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
        jdbc.execute("""
                CREATE TRIGGER reject_synthetic_timeout_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW
                BEGIN
                  IF NEW.action_code='SYS_CONFIG_UPDATE' AND NEW.target_type='CHAT_REQUEST_TIMEOUT_SETTINGS'
                    AND NEW.actor_user_id IN (950001,950004) AND (SELECT enabled FROM synthetic_timeout_fault WHERE id=1)=1 THEN
                    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic chat timeout audit rejection';
                  END IF;
                END
                """);
    }
    // 构造业务接口路径，让本场景请求或 Redis 检查绑定到指定业务对象。
    String path(){return "/api/v1/admin/platform/chat-timeout-settings";}
    // 构造场景请求数据，提供业务接口要求的字段与版本前提。
    String body(int version,int seconds){return "{\"confirmed\":true,\"expectedVersion\":"+version+",\"requestTimeoutSeconds\":"+seconds+"}";}
    // 查询versions的当前事实，验证拒绝、回滚或幂等处理没有产生额外副作用。
    int versions(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,KEY);}
    // 统计或读取本场景审计记录，验证动作与审计原子提交。
    int audits(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='SYS_CONFIG_UPDATE' AND target_type='CHAT_REQUEST_TIMEOUT_SETTINGS'",Integer.class);}
    // 核对审计动作、角色及目标字段，确认业务成功后留下正确责任记录。
    void assertAudit(int version,HttpResponse<String> response){var rows=jdbc.queryForList("SELECT a.trace_id,a.actor_user_id,a.actor_role_code FROM sys_audit_log a JOIN sys_config c ON a.target_id=CAST(c.id AS CHAR) WHERE a.target_type='CHAT_REQUEST_TIMEOUT_SETTINGS' AND c.config_key=? AND c.version_no=?",KEY,version);assertThat(rows).hasSize(1);assertThat(((Number)rows.getFirst().get("actor_user_id")).longValue()).isEqualTo(950001);assertThat(rows.getFirst()).containsEntry("actor_role_code","PLATFORM_ADMIN").containsEntry("trace_id",response.headers().firstValue("X-Trace-Id").orElseThrow());}
    // 归档本场景的 HTTP 观测结果和事实，保留自动检查的证据。
    @AfterEach void archive()throws Exception{Path out=Path.of(System.getProperty("smartmall.gate.chat-timeout-settings-actor-final-authority-output","target/gates/chat-timeout-settings-actor-final-authority.json"));Files.createDirectories(out.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"transport",transport,"syntheticChatHttpCount",CALLS.get(),"scope","Real local application settings HTTP, MySQL/Redis and production Chat adapter against local synthetic HTTP/SSE server","limitations","No formal provider, fees, UI or whole-stream deadline; startup connect timeout unchanged; in-flight requests keep built request timeout"));}
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。
    String login(int n)throws Exception{var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","chat_timeout_"+n,"password",PASSWORD)))).build();var response=http.send(req,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();}
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    // 按指定故障计划构造测试配置或依赖，使工作进程使用独立且可控的运行参数。
    HttpRequest build(String token,String method,String path,String body){var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10));if(token!=null)b.header("Authorization","Bearer "+token);if(body!=null)b.header("Content-Type","application/json");return b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build();}
    // 封装HTTP 请求的业务调用与数据读取，供场景组合真实接口并检查响应。
    HttpResponse<String> request(String name,String token,String method,String path,String body,int status)throws Exception{var response=http.send(build(token,method,path,body),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);assertThat(response.body()).doesNotContain("value_cipher","value_json","created_by","synthetic chat timeout audit rejection","SQLSTATE","jdbc:","apiKey","baseUrl");if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");return response;}
}
