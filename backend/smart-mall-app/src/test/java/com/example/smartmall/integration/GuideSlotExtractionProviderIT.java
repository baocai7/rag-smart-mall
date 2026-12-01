package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 引入当前业务模块的领域或应用类型，供本集成场景使用。
import static com.example.smartmall.test.GuideSlotProposalFixtures.*;
// 引入 GuideSlotExtractionService，从应用服务边界验证实际业务流程。
import com.example.smartmall.rag.application.GuideSlotExtractionService;
// 引入速率上限异常，供本集成场景调用或断言。
import com.example.smartmall.shared.error.RateLimitException;
// 引入模型调用预算状态端口，供本集成场景调用或断言。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 引入 *，为本场景提供所需的运行或测试能力。
import com.fasterxml.jackson.databind.*;
// 启动本地合成服务商，控制 HTTP 响应和故障时机。
import com.sun.net.httpserver.HttpServer;
// 引入 InetSocketAddress，为本场景提供所需的运行或测试能力。
import java.net.InetSocketAddress;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 记录 UTC 时间点和校验报告生成时间。
import java.time.Instant;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.atomic.*;
// 使用 JUnit 测试与生命周期注解，编排场景和资源释放。
import org.junit.jupiter.api.*;
// 注入应用的真实组件，验证实际业务实现。
import org.springframework.beans.factory.annotation.Autowired;
// 启动 Spring 应用上下文，验证真实组件协作。
import org.springframework.boot.test.context.SpringBootTest;
// 操作真实 Redis，检查缓存、配额、状态及 TTL。
import org.springframework.data.redis.core.StringRedisTemplate;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 在测试类结束后关闭并丢弃上下文，隔离探针与容器配置。
import org.springframework.test.annotation.DirtiesContext;
// 使用 Spring 测试上下文 API 注册动态配置并管理夹具。
import org.springframework.test.context.*;
// 启动 Redis、ES 或对象存储等测试依赖。
import org.testcontainers.containers.GenericContainer;
// 提供隔离的真实 MySQL 数据库。
import org.testcontainers.containers.MySQLContainer;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real prompt DB and production Chat HTTP/budget adapter. No business guide HTTP or semantic-quality claim. */
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false","smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.model-name=synthetic-chat",
        "smart-mall.chat.max-retries=0","smart-mall.chat.request-timeout=2s",
        "smart-mall.model.daily-budget.chat-calls=12","management.health.elasticsearch.enabled=false",
        "spring.data.redis.repositories.enabled=false"})
// 本集成测试验证槽位提取使用活动提示词和约束 schema，并分别处理服务商异常及每日预算。
class GuideSlotExtractionProviderIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();
    // 定义提示词场景常量，为后续业务输入与断言提供稳定基准。
    static final String PROMPT="Extract only explicit quoted shopping slots using the fixed application schema.";
    // 定义MODE场景常量，为后续业务输入与断言提供稳定基准。
    static final AtomicReference<String> MODE=new AtomicReference<>("valid");
    // 创建原子开关，控制撤权或故障仅在指定调用中触发。
    static final AtomicInteger CALLS=new AtomicInteger();static final AtomicBoolean REQUESTS_VALID=new AtomicBoolean(true);
    // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("guide_extraction_it").withUsername("test").withPassword("synthetic-test");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 将数据源指向当前 MySQL 容器。
        r.add("smart-mall.chat.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入 service 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired GuideSlotExtractionService service;
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 redis 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired StringRedisTemplate redis;
    // 注入 budget 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired ModelCallBudgetStatusPort budget;
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> checks=new ArrayList<>();
    // 释放本测试创建的连接、线程或本地服务，避免占用后续场景资源。
    @AfterAll static void close(){MODEL.stop(0);THREADS.shutdownNow();}

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(90)
    // 验证槽位提取使用活动提示词和约束 schema，并分别处理服务商异常及每日预算。
    void activePromptQuotedSchemaProviderErrorsAndDailyBudgetRemainIndependent()throws Exception{
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        fallback("missing-prompt","PROMPT_UNAVAILABLE");assertThat(CALLS.get()).isZero();
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (928001,'guide_prompt_author','unused','Synthetic','ACTIVE'),(928002,'guide_prompt_reviewer','unused','Synthetic','ACTIVE')");
        // 插入ai_prompt_template夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (928003,'GUIDE_SLOT_EXTRACTION','Synthetic extraction','Synthetic contract validation',928001)");
        // 插入提示词版本夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) VALUES (928004,928003,1,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'DRAFT',928001)",PROMPT,PROMPT);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        fallback("draft-prompt","PROMPT_UNAVAILABLE");assertThat(CALLS.get()).isZero();
        // 直接改变提示词版本的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_prompt_version SET status='ACTIVE',approved_by=928002,activated_at=UTC_TIMESTAMP(3) WHERE id=928004");
        // 检查模型建议与目录映射结果，确认槽位只引用当前有效定义。
        proposed("active-v1",928004,1);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var mode:List.of("malformed","unknown","duplicate","trailing","fabricated")){MODE.set(mode);fallback(mode,"INVALID_OUTPUT");}
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        MODE.set("partial");fallback("incomplete-finish","INCOMPLETE_OUTPUT");
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        MODE.set("empty");fallback("empty-proposal","NO_EXPLICIT_SLOTS");
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        MODE.set("quota");fallback("provider-quota","MODEL_QUOTA_EXHAUSTED");
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        MODE.set("unavailable");fallback("provider-unavailable","MODEL_UNAVAILABLE");
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        MODE.set("timeout");fallback("provider-timeout","MODEL_UNAVAILABLE");
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(CALLS.get()).isEqualTo(11);
        // 直接改变ai_prompt_template的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_prompt_template SET status='DISABLED' WHERE id=928003");
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        fallback("disabled-template","PROMPT_UNAVAILABLE");assertThat(CALLS.get()).isEqualTo(11);
        // 直接改变ai_prompt_template的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_prompt_template SET status='ENABLED' WHERE id=928003");
        // 直接改变提示词版本的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_prompt_version SET content='synthetic changed without matching hash' WHERE id=928004");
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        fallback("prompt-hash-mismatch","PROMPT_UNAVAILABLE");assertThat(CALLS.get()).isEqualTo(11);
        // 直接改变提示词版本的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_prompt_version SET status='RETIRED' WHERE id=928004");
        // 插入提示词版本夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by,approved_by,activated_at) VALUES (928005,928003,2,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'ACTIVE',928001,928002,UTC_TIMESTAMP(3))",PROMPT,PROMPT);
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        MODE.set("valid");proposed("active-v2",928005,2);
        // 断言该操作被拒绝或失败，验证异常路径不会按成功处理。
        assertThatThrownBy(()->service.extract(MESSAGE)).isInstanceOfSatisfying(RateLimitException.class,e->assertThat(e.retryAfterSeconds()).isPositive());
        // 保存当前数据项或异步任务，供后续结果收集与完整性核对。
        checks.add(Map.of("case","daily-call-limit","outcome","RATE_LIMITED","retryAfterPresent",true));
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(CALLS.get()).isEqualTo(12);assertThat(budget.snapshot().chatUsed()).isEqualTo(12);
        // 断言请求记录有效为空，确认无匹配数据或不应暴露业务结果。
        assertThat(REQUESTS_VALID.get()).isTrue();assertThat(redis.keys("smart-mall:rag:guide:v1:*")).isEmpty();
        // 断言数据库事实：统计聊天消息的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        // 断言数据库事实：统计AI 调用链路的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace",Integer.class)).isZero();
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path output=Path.of(System.getProperty("smartmall.gate.guide-extraction-output","target/gates/guide-slot-extraction.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"checks",checks,
                "facts",Map.of("localChatHttpCalls",12,"chatBudgetUsed",12,"dailyLimitBlockedBeforeHttp",true,"messageRows",0,"traceRows",0,"guideStateKeys",0,"requestRoleAndMessageContractValid",true),
                "scope","Real MySQL active prompt/hash gate, production Chat HTTP adapter and Redis call budget, local synthetic completions; internal extraction only",
                "limitations","No business guide HTTP, actual search fallback execution, state/message mutation, catalog mapping or semantic entailment/negation quality, formal provider or UI acceptance"));
    }
    // 验证提取或检索失败后安全降级，不自动应用缺少可靠依据的偏好。
    void fallback(String name,String reason){var result=service.extract(MESSAGE);assertThat(result.outcome()).as(name).isEqualTo("SEARCH_FALLBACK");assertThat(result.reason()).as(name).isEqualTo(reason);assertThat(result.proposal()).isNull();checks.add(Map.of("case",name,"outcome",result.outcome(),"reason",reason));}
    // 检查模型建议与目录映射结果，确认槽位只引用当前有效定义。
    void proposed(String name,long id,int version){var result=service.extract(MESSAGE);assertThat(result.outcome()).as(name).isEqualTo("PROPOSED");assertThat(result.promptVersionId()).isEqualTo(id);assertThat(result.promptVersion()).isEqualTo(version);assertThat(result.proposal().budget().max()).isEqualByComparingTo("120");checks.add(Map.of("case",name,"outcome",result.outcome(),"promptVersion",version));}
    // 启动本地模拟模型 HTTP 路由，返回合成向量或 SSE，并记录实际请求。
    static HttpServer model(){try{
        // 在本地回环地址的随机端口创建合成服务商，避免占用固定端口。
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
        server.createContext("/v1/chat/completions",exchange->{
            // 原子累计实际调用或预算次数，让并发与重试断言使用可靠计数。
            String mode=MODE.get();CALLS.incrementAndGet();
            // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
            try(exchange){
                // 读取模拟服务实际收到的请求体，校验客户端载荷或记录提示词。
                var request=JSON.readTree(exchange.getRequestBody().readAllBytes());var messages=request.path("messages");
                // 调用场景业务接口并保存结果供后续验证。
                boolean valid=messages.size()==2 && messages.get(0).path("role").asText().equals("system")
                        // 调用场景业务接口并保存结果供后续验证。
                        && messages.get(1).path("role").asText().equals("user")
                        // 调用场景业务接口并保存结果供后续验证。
                        && JSON.readTree(messages.get(1).path("content").asText()).path("message").asText().equals(MESSAGE)
                        && request.path("max_tokens").asInt()==2048 && request.path("temperature").asDouble()==0;
                // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
                if(!valid)REQUESTS_VALID.set(false);
                // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
                if(mode.equals("timeout"))Thread.sleep(2500);
                // 保存状态，供后续步骤读取、传递或核对本次业务结果。
                int status=mode.equals("quota")?429:mode.equals("unavailable")?503:200;
                // 保存合成内容，供后续步骤读取、传递或核对本次业务结果。
                String content=switch(mode){case "malformed"->"{broken";case "unknown"->VALID.replace("\"category\":","\"categoryId\":\"7\",\"category\":");
                    // 按本组参数选择要改变的业务前提，分别验证不同状态变化的拒绝结果。
                    case "duplicate"->VALID.replace("\"min\":80","\"min\":1,\"min\":80");case "trailing"->VALID+" {}";
                    // 按本组参数选择要改变的业务前提，分别验证不同状态变化的拒绝结果。
                    case "fabricated"->VALID.replace("\"min\":80","\"min\":79");case "empty"->EMPTY;default->VALID;};
                // 保存HTTP 响应，供后续步骤读取、传递或核对本次业务结果。
                Object response=status!=200?Map.of("error",Map.of("code",status==429?"insufficient_quota":"unavailable","message","synthetic private error")):
                        Map.of("choices",List.of(Map.of("index",0,"message",Map.of("role","assistant","content",content),"finish_reason",mode.equals("partial")?"length":"stop")));
                // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
                byte[] bytes=JSON.writeValueAsBytes(response);exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);
            // 捕获等待中断并恢复中断标志，使取消信号不会被测试代码吞掉。
            }catch(InterruptedException ex){Thread.currentThread().interrupt();}catch(java.io.IOException ex){/* Expected after the synthetic timeout closes its socket. */}
        // 启动本地模拟服务，真实客户端随后通过回环 HTTP 访问它。
        });server.setExecutor(THREADS);server.start();return server;
    // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
}
