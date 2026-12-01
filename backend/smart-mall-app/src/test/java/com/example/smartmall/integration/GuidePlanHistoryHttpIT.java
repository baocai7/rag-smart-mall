package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 引入当前业务模块的领域或应用类型，供本集成场景使用。
import static com.example.smartmall.test.GuidePlanHistoryFixtures.*;
// 引入 RagConversationService，从应用服务边界验证实际业务流程。
import com.example.smartmall.rag.application.RagConversationService;
// 引入RAG 与导购的领域或应用类型，供本集成场景使用。
import com.example.smartmall.rag.domain.*;
// 引入链路标识Generator，供本集成场景调用或断言。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入当前业务模块的领域或应用类型，供本集成场景使用。
import com.example.smartmall.test.*;
// 引入 *，为本场景提供所需的运行或测试能力。
import com.fasterxml.jackson.databind.*;
// 引入 HikariDataSource，为本场景提供所需的运行或测试能力。
import com.zaxxer.hikari.HikariDataSource;
// 使用网络地址类型建立本地应用或模拟服务连接。
import java.net.*;
// 使用 JDK HTTP 客户端发送真实请求并读取响应。
import java.net.http.*;
// 明确以 UTF-8 编解码 JSON、SSE 或上传内容。
import java.nio.charset.StandardCharsets;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 引入 MessageDigest，为本场景提供所需的运行或测试能力。
import java.security.MessageDigest;
// 使用时间类型表达 UTC 时间、超时、TTL 与租约期限。
import java.time.*;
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
// 引入 ApplicationContext，为本场景提供所需的运行或测试能力。
import org.springframework.context.ApplicationContext;
// 操作真实 Redis，检查缓存、配额、状态及 TTL。
import org.springframework.data.redis.core.StringRedisTemplate;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 在测试类结束后关闭并丢弃上下文，隔离探针与容器配置。
import org.springframework.test.annotation.DirtiesContext;
// 使用 Spring 测试上下文 API 注册动态配置并管理夹具。
import org.springframework.test.context.*;
// 直接控制测试容器暂停和恢复，注入真实依赖故障。
import org.testcontainers.DockerClientFactory;
// 使用测试容器启动真实数据库、Redis、搜索或对象存储依赖。
import org.testcontainers.containers.*;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

/** History read contract: real HTTP/JWT/MySQL/Redis, seeded synthetic snapshots, no model/search or business mocks. */
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=1","spring.datasource.hikari.connection-timeout=1000","spring.data.redis.timeout=500ms",
        "smart-mall.rag.recovery.enabled=false","smart-mall.knowledge.index-worker.enabled=false","smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false","smart-mall.infrastructure.minio.enabled=false",
        "smart-mall.infrastructure.minio.access-key=synthetic","smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.base-url=http://127.0.0.1:9/v1","smart-mall.chat.model-name=synthetic-unused",
        "smart-mall.embedding.api-key=synthetic-placeholder","smart-mall.embedding.base-url=http://127.0.0.1:9/v1","smart-mall.embedding.model-name=synthetic-unused",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 本集成测试验证事件回放过期后只读取有界且属于当前用户的导购历史，不重建临时状态。
class GuidePlanHistoryHttpIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();
    // 定义用户场景常量，为后续业务输入与断言提供稳定基准。
    static final long USER=934010,OTHER=934011,ADMIN=934012;
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("smart_mall_guide_history_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入测试应用随机监听端口，供本地 HTTP 请求拼接地址。
    @LocalServerPort int port;@Autowired JdbcTemplate jdbc;@Autowired StringRedisTemplate redis;@Autowired HikariDataSource pool;
    // 注入 context 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ApplicationContext context;@Autowired RagConversationService conversations;@Autowired TraceIdGenerator ids;
    // 创建测试 HTTP 客户端，限制连接等待时间以便故障场景及时返回。
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();final List<Map<String,Object>> observations=new ArrayList<>();

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(120)
    // 验证事件回放过期后只读取有界且属于当前用户的导购历史，不重建临时状态。
    void projectsOnlyBoundedOwnedHistoryAfterReplayExpiryWithoutRestoringState()throws Exception{
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(long id:List.of(USER,OTHER,ADMIN)){
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?, 'unused','Synthetic history','ACTIVE')",id,"history-"+id);
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",id,id==ADMIN?"PLATFORM_ADMIN":"CUSTOMER");
        }
        // 保存用户身份，供后续步骤读取、传递或核对本次业务结果。
        String user=TestAccessTokens.bearerWithoutRoleClaims(context,USER),other=TestAccessTokens.bearerWithoutRoleClaims(context,OTHER),admin=TestAccessTokens.bearerWithoutRoleClaims(context,ADMIN);
        // 插入商品分类夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (934001,'HISTORY-C','History headphones')");
        // 插入商品夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_product(id,product_no,category_id,title,status,created_by,updated_by) VALUES (934101,'HISTORY-P',934001,'Synthetic historical headphones','ON_SALE',?,?)",USER,USER);
        // 插入SKU夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (9341012,934101,'HISTORY-S',JSON_OBJECT(),UNHEX(SHA2('synthetic',256)),100,'ENABLED')");
        // 调用/assistant/sessions 接口并保存结果供后续验证，预期 201（成功创建记录）。
        var created=call("create-guest","POST","/assistant/sessions",null,null,Map.of(),201);
        // 解析 JSON 并保存会话夹具，供后续读取业务字段或构造断言。
        String session=JSON.readTree(created.body()).path("data").path("sessionId").asText();String cookie=created.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0];
        // 定义本场景会话所有者，以用户 ID 或访客身份约束会话读写。
        var owner=new ConversationOwner(null,MessageDigest.getInstance("SHA-256").digest(cookie.substring(cookie.indexOf('=')+1).getBytes(StandardCharsets.UTF_8)));
        // 保存ordinary，供后续步骤读取、传递或核对本次业务结果。
        var ordinary=append(session,owner,ChatSenderType.USER,ChatMessageStatus.COMPLETED,null);
        // 保存检索候选证据，供后续步骤读取、传递或核对本次业务结果。
        var candidate=append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,envelope(candidates(),1));
        // 追加指定发送者和状态的会话消息，准备历史投影或生成权测试数据。
        append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,envelope(clarify(),2));
        // 追加指定发送者和状态的会话消息，准备历史投影或生成权测试数据。
        append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,envelope(fallback(),3));
        // 调用场景业务接口并保存结果供后续验证。
        var bad=candidates();bad.put("authorization","synthetic-hidden-marker");append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,envelope(bad,1));
        // 追加指定发送者和状态的会话消息，准备历史投影或生成权测试数据。
        append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,envelope(candidates(),2));
        // 调用场景业务接口并保存结果供后续验证。
        var huge=append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,null);var oversized=candidates();oversized.put("padding","synthetic-hidden-marker".repeat(1000));
        // 直接改变聊天消息的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_message SET metadata_json=CAST(? AS JSON) WHERE id=?",envelope(oversized,1),huge.id());
        // 追加指定发送者和状态的会话消息，准备历史投影或生成权测试数据。
        append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.FAILED,envelope(candidates(),1));
        // 追加指定发送者和状态的会话消息，准备历史投影或生成权测试数据。
        append(session,owner,ChatSenderType.USER,ChatMessageStatus.COMPLETED,envelope(candidates(),1));
        // 保存plain，供后续步骤读取、传递或核对本次业务结果。
        var plain=append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,"{\"prompt\":\"synthetic-hidden-marker\"}");
        // 追加指定发送者和状态的会话消息，准备历史投影或生成权测试数据。
        append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.PENDING,envelope(candidates(),1));
        // 追加指定发送者和状态的会话消息，准备历史投影或生成权测试数据。
        append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.STREAMING,envelope(candidates(),1));
        // 追加指定发送者和状态的会话消息，准备历史投影或生成权测试数据。
        append(session,owner,ChatSenderType.ASSISTANT,ChatMessageStatus.COMPLETED,"{\"guidePlan\":null,\"guideRound\":1}");
        // 插入消息引用快照夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_message_citation(id,message_id,product_id,ordinal,source_title_snapshot,source_version_snapshot,page_no,quote_snapshot) VALUES (934201,?,934101,1,'Synthetic source',1,1,'Synthetic quote'),(934202,?,934101,2,'Synthetic second',1,2,'Synthetic second quote')",plain.id(),plain.id());

        // 核对 HTTP 响应头，验证会话绑定、幂等回放或内容类型等协议约定。
        var missing=call("missing-owner","GET",path(session),null,null,null,401);assertThat(missing.headers().firstValue("Set-Cookie")).isEmpty();
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        for(String token:List.of(other,admin))empty(call("foreign-or-admin-cannot-read-guest","GET",path(session),token,null,null,200));
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var page=call("guest-bounded-page","GET",path(session)+"?limit=2",null,cookie,null,200);var first=items(page);
        // 核对 JSON 中的业务数据节点 / hasMore，确认实际业务数据符合本场景的期望值。
        assertThat(first.size()).isEqualTo(2);assertThat(JSON.readTree(page.body()).path("data").path("hasMore").asBoolean()).isTrue();
        // 核对 JSON 中的消息标识 / 导购计划状态，确认实际业务数据符合本场景的期望值。
        assertThat(first.get(0).path("messageId").asText()).isEqualTo(ordinary.messageNo());assertThat(first.get(0).path("guidePlanState").asText()).isEqualTo("NONE");
        // 核对 JSON 中的导购计划状态 / 导购计划历史，确认实际业务数据符合本场景的期望值。
        assertThat(first.get(1).path("guidePlanState").asText()).isEqualTo("AVAILABLE");assertThat(first.get(1).path("guidePlanHistorical").asBoolean()).isTrue();
        // 核对分页结果的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(page.body()).contains("\"matchingPrice\":100.00");
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var all=call("full-owned-history-with-bad-records","GET",path(session)+"?limit=100",null,cookie,null,200);
        // 核对业务明细与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(items(all).size()).isEqualTo(13);assertThat(all.body().length()).isLessThan(20000);
        // 检查实际模型提示词及引用输入，确认已发布配置和证据进入真实调用。
        assertThat(all.body()).doesNotContain("synthetic-hidden-marker","guideSlots","metadata_json","authorization","prompt");
        // 核对 JSON 中的导购计划状态，确认实际业务数据符合本场景的期望值。
        for(int i:List.of(1,2,3))assertThat(items(all).get(i).path("guidePlanState").asText()).isEqualTo("AVAILABLE");
        // 核对 JSON 中的导购计划状态 / 导购计划，确认实际业务数据符合本场景的期望值。
        for(int i:List.of(4,5,6,12)){assertThat(items(all).get(i).path("guidePlanState").asText()).isEqualTo("UNAVAILABLE");assertThat(items(all).get(i).path("guidePlan").isMissingNode()).isTrue();}
        // 核对 JSON 中的导购计划状态，确认实际业务数据符合本场景的期望值。
        for(int i:List.of(0,7,8,9,10,11))assertThat(items(all).get(i).path("guidePlanState").asText()).isEqualTo("NONE");
        // 核对 JSON 中的citations，确认实际业务数据符合本场景的期望值。
        assertThat(items(all).get(9).path("citations").size()).isEqualTo(2);
        // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
        call("limit-rejected","GET",path(session)+"?limit=101",null,cookie,null,400);

        // 保存事件，供后续步骤读取、传递或核对本次业务结果。
        String event=ids.next(),key="smart-mall:rag:sse:v1:"+candidate.traceId();
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        redis.opsForList().rightPush(key,JSON.writeValueAsString(new RagSseEvent(event,RagSseEventType.ACCEPTED,0,candidate.traceId(),Map.of("sessionId",session,"messageId",candidate.messageNo()))));
        // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
        redis.expire(key,Duration.ofMillis(100));Thread.sleep(200);
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var expired=HttpRequest.newBuilder(uri("/assistant/chat/stream/"+candidate.traceId()+"/replay")).header("Cookie",cookie).header("Last-Event-ID",event).GET().build();
        // 断言 HTTP 409，确认状态或版本冲突。
        var noReplay=http.send(expired,HttpResponse.BodyHandlers.ofString());assertThat(noReplay.statusCode()).isEqualTo(409);observations.add(Map.of("case","expired-replay","status",409));
        // 核对 JSON 中的导购计划状态，确认实际业务数据符合本场景的期望值。
        assertThat(items(call("history-survives-replay-expiry","GET",path(session),null,cookie,null,200)).get(1).path("guidePlanState").asText()).isEqualTo("AVAILABLE");
        // 直接改变SKU、商品的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_product SET status='OFF_SALE' WHERE id=934101");jdbc.update("UPDATE mall_sku SET sale_price=999 WHERE id=9341012");
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var historical=items(call("current-catalog-does-not-rewrite-snapshot","GET",path(session),null,cookie,null,200)).get(1);
        // 核对 JSON 中的导购计划 / 商品检索存储 / matchingPrice，确认实际业务数据符合本场景的期望值。
        assertThat(historical.path("guidePlan").path("products").get(0).path("matchingPrice").decimalValue()).isEqualByComparingTo("100");
        // 核对 JSON 中的导购计划历史，确认实际业务数据符合本场景的期望值。
        assertThat(historical.path("guidePlanHistorical").asBoolean()).isTrue();
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        // 核对 JSON 中的导购计划状态，确认实际业务数据符合本场景的期望值。
        try{assertThat(items(call("guest-history-works-with-redis-paused","GET",path(session),null,cookie,null,200)).get(1).path("guidePlanState").asText()).isEqualTo("AVAILABLE");}
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        finally{docker.unpauseContainerCmd(REDIS.getContainerId()).exec();}
        // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
        try(var a=pool.getConnection();var b=pool.getConnection()){call("database-failure-not-empty-success","GET",path(session),null,cookie,null,503);}
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("database-recovered-history","GET",path(session),null,cookie,null,200);
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        call("claim-session","POST","/assistant/sessions/"+session+"/claim",user,cookie,Map.of(),200);
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        empty(call("old-guest-after-claim","GET",path(session),null,cookie,null,200));
        // 核对 JSON 中的导购计划状态，确认实际业务数据符合本场景的期望值。
        assertThat(items(call("claim-owner-inherits-history-only","GET",path(session),user,null,null,200)).get(1).path("guidePlanState").asText()).isEqualTo("AVAILABLE");
        // 调用应被拒绝的业务路径，检查权限或状态约束，预期 200（成功返回业务结果）。
        empty(call("other-user-denied","GET",path(session),other,null,null,200));empty(call("admin-owner-boundary","GET",path(session),admin,null,null,200));
        // 调用/assistant/sessions/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var state=call("history-does-not-initialize-guide-state","GET","/assistant/sessions/"+session+"/guide-state",user,null,null,200);
        // 核对 JSON 中的业务数据节点 / 夹具初始化标志，确认实际业务数据符合本场景的期望值。
        assertThat(JSON.readTree(state.body()).path("data").path("initialized").asBoolean()).isFalse();assertThat(redis.keys("smart-mall:rag:guide:v1:*")).isEmpty();
        // 直接改变聊天会话的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_session SET expires_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE session_no=?",session);empty(call("expired-session-hidden","GET",path(session),user,null,null,200));
        // 直接改变聊天会话的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_session SET expires_at=NULL,status='CLOSED' WHERE session_no=?",session);empty(call("closed-session-hidden","GET",path(session),user,null,null,200));
        // 直接改变聊天会话的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_session SET status='ACTIVE',deleted_at=UTC_TIMESTAMP(3) WHERE session_no=?",session);empty(call("deleted-session-hidden","GET",path(session),user,null,null,200));
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path output=Path.of("target/gates/guide-plan-history-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("scope","Real owner HTTP/JWT/MySQL projection, synthetic stored plans, Redis expiry/pause and SQL pool fault; no model/search calls",
                "limitations","Read projection fixture, not generation or frontend/retention/performance acceptance; historical cards do not authorize current purchase; first-page limit retained",
                "requests",observations,"facts",Map.of("messages",13,"available",3,"unavailable",4,"none",6,"citationsRetained",2,"guideStateKeys",0)));
    }
    // 插入指定发送者和状态的会话消息，覆盖历史投影对不同消息的选择规则。
    ChatMessage append(String session,ConversationOwner owner,ChatSenderType sender,ChatMessageStatus status,String metadata){return conversations.appendMessage(session,owner,sender,"Synthetic historical message",status,ids.next(),0,metadata);}
    // 提取或构造envelope，供后续业务断言准确定位当前场景数据。
    String envelope(Object plan,int round)throws Exception{return JSON.writeValueAsString(Map.of("guidePlan",plan,"guideRound",round,"guideSlots",Map.of("scenario","synthetic-hidden-marker"),"prompt","synthetic-hidden-marker"));}
    // 构造业务接口路径，让本场景请求或 Redis 检查绑定到指定业务对象。
    String path(String session){return "/assistant/sessions/"+session+"/messages";}
    // 把相对接口路径拼接到应用随机端口和 API 前缀，生成请求地址。 参数依次提供业务接口路径。
    URI uri(String path){return URI.create("http://127.0.0.1:"+port+"/api/v1"+path);}
    // 提取或构造业务明细，供后续业务断言准确定位当前场景数据。
    JsonNode items(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data").path("items");}
    // 提取或构造empty，供后续业务断言准确定位当前场景数据。
    void empty(HttpResponse<String> response)throws Exception{assertThat(items(response).size()).isZero();assertThat(JSON.readTree(response.body()).path("data").path("hasMore").asBoolean()).isFalse();}
    // 统一构造 HTTP 请求、附加身份与请求体，并校验响应和记录观测结果。 参数依次提供场景名称、HTTP 方法、业务接口路径、访问令牌、访客会话 Cookie、请求或响应体、预期状态码。
    HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,int expected)throws Exception{
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var b=HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(10));if(token!=null)b.header("Authorization",token);if(cookie!=null)b.header("Cookie",cookie);if(body!=null)b.header("Content-Type","application/json");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var r=http.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        observations.add(Map.of("case",name,"status",r.statusCode()));assertThat(r.statusCode()).as(name).isEqualTo(expected);
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(path.contains("/messages") && expected==200)assertThat(r.headers().firstValue("Cache-Control").orElse("")).contains("no-store");return r;
    }
}
