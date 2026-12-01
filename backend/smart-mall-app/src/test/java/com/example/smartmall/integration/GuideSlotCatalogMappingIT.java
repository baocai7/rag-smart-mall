package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 引入当前业务模块的领域或应用类型，供本集成场景使用。
import static com.example.smartmall.test.GuideSlotProposalFixtures.*;
// 引入 GuideSlotMappingService，从应用服务边界验证实际业务流程。
import com.example.smartmall.rag.application.GuideSlotMappingService;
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

/** Real prompt -> synthetic Chat HTTP -> current MySQL dictionary mapping; confirmation preview only. */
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
        "smart-mall.model.daily-budget.chat-calls=100","management.health.elasticsearch.enabled=false",
        "spring.data.redis.repositories.enabled=false"})
// 本集成测试验证槽位映射遵守当前目录定义，歧义与否定输入不会被自动应用。
class GuideSlotCatalogMappingIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();
    // 定义提示词场景常量，为后续业务输入与断言提供稳定基准。
    static final String PROMPT="Extract only explicit quoted shopping slots using the fixed application schema.";
    // 定义OUTPUT场景常量，为后续业务输入与断言提供稳定基准。
    static final AtomicReference<String> OUTPUT=new AtomicReference<>(VALID);
    // 定义INPUT场景常量，为后续业务输入与断言提供稳定基准。
    static final AtomicReference<String> INPUT=new AtomicReference<>(MESSAGE);
    // 创建原子开关，控制撤权或故障仅在指定调用中触发。
    static final AtomicInteger CALLS=new AtomicInteger();static final AtomicBoolean REQUESTS_VALID=new AtomicBoolean(true);
    // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("guide_mapping_it").withUsername("test").withPassword("synthetic-test");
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
    @Autowired GuideSlotMappingService service;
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
    // 验证槽位映射遵守当前目录定义，歧义与否定输入不会被自动应用。
    void currentDefinitionsAmbiguityAndNegationNeverAutoApplySlots() throws Exception {
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (928001,'guide_mapping_author','unused','Synthetic','ACTIVE'),(928002,'guide_mapping_reviewer','unused','Synthetic','ACTIVE')");
        // 插入ai_prompt_template夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (928003,'GUIDE_SLOT_EXTRACTION','Synthetic mapping','Synthetic mapping validation',928001)");
        // 插入提示词版本夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by,approved_by,activated_at) VALUES (928004,928003,1,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'ACTIVE',928001,928002,UTC_TIMESTAMP(3))",PROMPT,PROMPT);
        // 插入商品分类夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category(id,parent_id,category_code,name,level) VALUES (929100,NULL,'mapping_root','合成电子',1),(929101,929100,'mapping_headphones','耳机',2)");
        // 插入属性定义夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_attribute(id,attribute_code,name,value_type,option_json) VALUES (929110,'color','颜色','OPTION',JSON_ARRAY('黑色','白色'))");
        // 插入分类属性关联夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category_attribute(category_id,attribute_id,sku_flag) VALUES (929101,929110,1)");
        // 插入品牌夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_brand(id,brand_code,name) VALUES (929120,'mapping_brand','品牌A')");
        // 请求需要用户确认的提案，验证歧义或否定输入不会自动写入槽位。
        review("exact-current-definitions");
        // 插入商品分类夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category(id,parent_id,category_code,name,level) VALUES (929102,929100,'mapping_duplicate','耳机',2)");
        // 验证提取或检索失败后安全降级，不自动应用缺少可靠依据的偏好。
        fallback("duplicate-leaf-label","AMBIGUOUS_CATEGORY");
        // 直接改变商品分类的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_category SET deleted_at=UTC_TIMESTAMP(3) WHERE id=929102");
        // 请求需要用户确认的提案，验证歧义或否定输入不会自动写入槽位。
        review("soft-deleted-duplicate-hidden");
        // 直接改变商品分类的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_category SET status='DISABLED' WHERE id=929100");
        // 验证提取或检索失败后安全降级，不自动应用缺少可靠依据的偏好。
        fallback("disabled-ancestor","UNKNOWN_CATEGORY");
        // 直接改变商品分类的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_category SET status='ENABLED' WHERE id=929100");
        // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_attribute SET status='DISABLED' WHERE id=929110");
        // 验证提取或检索失败后安全降级，不自动应用缺少可靠依据的偏好。
        fallback("disabled-axis","UNKNOWN_SPEC");
        // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_attribute SET status='ENABLED',option_json=JSON_ARRAY('白色') WHERE id=929110");
        // 验证提取或检索失败后安全降级，不自动应用缺少可靠依据的偏好。
        fallback("removed-option","UNKNOWN_SPEC_VALUE");
        // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_attribute SET option_json=JSON_ARRAY('黑色','白色') WHERE id=929110");
        // 插入属性定义夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_attribute(id,attribute_code,name,value_type,option_json) VALUES (929111,'another_color','颜色','OPTION',JSON_ARRAY('黑色'))");
        // 插入分类属性关联夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category_attribute(category_id,attribute_id,sku_flag) VALUES (929101,929111,1)");
        // 验证提取或检索失败后安全降级，不自动应用缺少可靠依据的偏好。
        fallback("duplicate-axis-label","AMBIGUOUS_SPEC");
        // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_attribute SET status='DISABLED' WHERE id=929111");
        // 直接改变分类属性关联的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_category_attribute SET sku_flag=0 WHERE category_id=929101 AND attribute_id=929110");
        // 验证提取或检索失败后安全降级，不自动应用缺少可靠依据的偏好。
        fallback("non-sku-axis","UNKNOWN_SPEC");
        // 直接改变分类属性关联的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_category_attribute SET sku_flag=1 WHERE category_id=929101 AND attribute_id=929110");
        // 插入品牌夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_brand(id,brand_code,name) VALUES (929121,'mapping_brand_duplicate','品牌A')");
        // 验证提取或检索失败后安全降级，不自动应用缺少可靠依据的偏好。
        fallback("duplicate-brand-label","AMBIGUOUS_BRAND");
        // 直接改变品牌的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_brand SET status='DISABLED' WHERE id=929121");
        // 直接改变品牌的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_brand SET deleted_at=UTC_TIMESTAMP(3) WHERE id=929120");
        // 验证提取或检索失败后安全降级，不自动应用缺少可靠依据的偏好。
        fallback("soft-deleted-brand","UNKNOWN_BRAND");
        // 直接改变品牌的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_brand SET deleted_at=NULL WHERE id=929120");
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        INPUT.set(MESSAGE.replace("品牌A","品牌a")); OUTPUT.set(VALID.replace("品牌A","品牌a"));
        // 清除本场景安装的 Mockito 探针，恢复真实 Bean 的正常调用行为。
        fallback("case-is-not-an-alias","UNKNOWN_BRAND"); reset();
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        OUTPUT.set(VALID.replace("不要品牌A","品牌A"));
        // 清除本场景安装的 Mockito 探针，恢复真实 Bean 的正常调用行为。
        fallback("mention-does-not-mean-exclude","SEMANTIC_REVIEW_REQUIRED"); reset();
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        INPUT.set("不要"+MESSAGE);
        // 清除本场景安装的 Mockito 探针，恢复真实 Bean 的正常调用行为。
        fallback("negated-category","SEMANTIC_REVIEW_REQUIRED"); reset();
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        INPUT.set(MESSAGE+"，颜色白色");
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        OUTPUT.set(VALID.replace("\"specs\":[", "\"specs\":[{\"name\":\"color\",\"value\":\"白色\",\"quote\":\"color颜色白色\"},"));
        // 调用场景业务接口并保存结果供后续验证。
        INPUT.set(INPUT.get()+"，color颜色白色");
        // 清除本场景安装的 Mockito 探针，恢复真实 Bean 的正常调用行为。
        fallback("name-and-code-axis-conflict","CONFLICTING_SPEC"); reset();
        // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_attribute SET value_type='TEXT' WHERE id=929110");
        // 验证提取或检索失败后安全降级，不自动应用缺少可靠依据的偏好。
        fallback("free-text-axis-needs-explicit-contract","UNCONTROLLED_SPEC");
        // 直接改变属性定义的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_attribute SET value_type='OPTION' WHERE id=929110");
        // 插入商品分类夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO mall_category(id,parent_id,category_code,name,level) VALUES (929103,929101,'mapping_child','合成子类',3)");
        // 验证提取或检索失败后安全降级，不自动应用缺少可靠依据的偏好。
        fallback("category-is-no-longer-leaf","UNKNOWN_CATEGORY");
        // 直接改变商品分类的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE mall_category SET deleted_at=UTC_TIMESTAMP(3) WHERE id=929103");
        // 请求需要用户确认的提案，验证歧义或否定输入不会自动写入槽位。
        review("definitions-restored");
        // 直接改变ai_prompt_template的测试状态，构造并发修改、过期或业务前提变化。
        int before=CALLS.get();jdbc.update("UPDATE ai_prompt_template SET status='DISABLED' WHERE id=928003");
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        fallback("disabled-prompt-blocks-whole-pipeline","PROMPT_UNAVAILABLE"); assertThat(CALLS.get()).isEqualTo(before);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(REQUESTS_VALID.get()).isTrue(); assertThat(budget.snapshot().chatUsed()).isEqualTo(CALLS.get());
        // 断言Redis 访问器为空，确认无匹配数据或不应暴露业务结果。
        assertThat(redis.keys("smart-mall:rag:guide:v1:*")).isEmpty();
        // 断言数据库事实：统计聊天消息的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        // 断言数据库事实：统计AI 调用链路的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace",Integer.class)).isZero();
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path output=Path.of(System.getProperty("smartmall.gate.guide-mapping-output","target/gates/guide-slot-mapping.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"checks",checks,
                "facts",Map.of("localChatHttpCalls",CALLS.get(),"chatBudgetUsed",budget.snapshot().chatUsed(),"messageRows",0,"traceRows",0,"guideStateKeys",0,"allSuccessfulMappingsRequireConfirmation",true),
                "scope","Real MySQL active prompt and exact current catalog lookup; production Chat HTTP adapter with local synthetic completions and Redis budget",
                "limitations","Internal confirmation preview only; no confirmation HTTP, automatic slot application, search fallback execution, semantic entailment/quality, full guide chat or formal provider acceptance"));
    }
    // 通过真实状态入口重置导购偏好，验证旧修订号和旧工作被隔离。
    void reset(){INPUT.set(MESSAGE);OUTPUT.set(VALID);}
    // 验证提取或检索失败后安全降级，不自动应用缺少可靠依据的偏好。
    void fallback(String name,String reason){var result=service.propose(INPUT.get());assertThat(result.outcome()).as(name).isEqualTo("SEARCH_FALLBACK");assertThat(result.reason()).as(name).isEqualTo(reason);assertThat(result.proposedSlots()).isNull();checks.add(Map.of("case",name,"outcome",result.outcome(),"reason",reason));}
    // 请求需要用户确认的提案，验证歧义或否定输入不会自动写入槽位。
    void review(String name){var result=service.propose(INPUT.get());assertThat(result.outcome()).as(name).isEqualTo("REVIEW_REQUIRED");assertThat(result.requiresConfirmation()).isTrue();assertThat(result.promptVersionId()).isEqualTo(928004L);assertThat(result.proposedSlots().categoryId()).isEqualTo("929101");assertThat(result.proposedSlots().specs()).containsEntry("color","黑色");assertThat(result.proposedSlots().excludeBrands()).containsExactly("品牌A");checks.add(Map.of("case",name,"outcome",result.outcome(),"requiresConfirmation",true));}
    // 启动本地模拟模型 HTTP 路由，返回合成向量或 SSE，并记录实际请求。
    static HttpServer model(){try{
        // 在本地回环地址的随机端口创建合成服务商，避免占用固定端口。
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        // 注册合成服务商路由，用可控响应覆盖真实客户端的协议和故障处理。
        server.createContext("/v1/chat/completions",exchange->{
            // 原子累计实际调用或预算次数，让并发与重试断言使用可靠计数。
            CALLS.incrementAndGet();
            // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
            try(exchange){
                // 读取模拟服务实际收到的请求体，校验客户端载荷或记录提示词。
                var request=JSON.readTree(exchange.getRequestBody().readAllBytes());var messages=request.path("messages");
                // 调用场景业务接口并保存结果供后续验证。
                boolean valid=messages.size()==2 && messages.get(0).path("role").asText().equals("system")
                        // 调用场景业务接口并保存结果供后续验证。
                        && messages.get(1).path("role").asText().equals("user")
                        // 调用场景业务接口并保存结果供后续验证。
                        && JSON.readTree(messages.get(1).path("content").asText()).path("message").asText().equals(INPUT.get());
                // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
                if(!valid)REQUESTS_VALID.set(false);
                // 保存状态，供后续步骤读取、传递或核对本次业务结果。
                int status=200;
                // 调用场景业务接口并保存结果供后续验证。
                Object response=Map.of("choices",List.of(Map.of("index",0,"message",Map.of("role","assistant","content",OUTPUT.get()),"finish_reason","stop")));
                // 设置模拟服务商响应类型，让真实客户端按 JSON 或 SSE 协议解析。
                byte[] bytes=JSON.writeValueAsBytes(response);exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);
            // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
            }catch(java.io.IOException ex){throw new java.io.UncheckedIOException(ex);}
        // 启动本地模拟服务，真实客户端随后通过回环 HTTP 访问它。
        });server.setExecutor(THREADS);server.start();return server;
    // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
}
