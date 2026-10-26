package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static com.example.smartmall.test.GuideSlotProposalFixtures.*;
import com.example.smartmall.rag.application.GuideSlotMappingService;
import com.example.smartmall.shared.error.RateLimitException;
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real prompt -> synthetic Chat HTTP -> current MySQL dictionary mapping; confirmation preview only. */
@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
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
class GuideSlotCatalogMappingIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String PROMPT="Extract only explicit quoted shopping slots using the fixed application schema.";
    static final AtomicReference<String> OUTPUT=new AtomicReference<>(VALID);
    static final AtomicReference<String> INPUT=new AtomicReference<>(MESSAGE);
    static final AtomicInteger CALLS=new AtomicInteger();static final AtomicBoolean REQUESTS_VALID=new AtomicBoolean(true);
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("guide_mapping_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.chat.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @Autowired GuideSlotMappingService service;
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired ModelCallBudgetStatusPort budget;
    final List<Map<String,Object>> checks=new ArrayList<>();
    @AfterAll static void close(){MODEL.stop(0);THREADS.shutdownNow();}

    @Test @Timeout(90)
    void currentDefinitionsAmbiguityAndNegationNeverAutoApplySlots() throws Exception {
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (928001,'guide_mapping_author','unused','Synthetic','ACTIVE'),(928002,'guide_mapping_reviewer','unused','Synthetic','ACTIVE')");
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (928003,'GUIDE_SLOT_EXTRACTION','Synthetic mapping','Synthetic mapping validation',928001)");
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by,approved_by,activated_at) VALUES (928004,928003,1,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'ACTIVE',928001,928002,UTC_TIMESTAMP(3))",PROMPT,PROMPT);
        jdbc.update("INSERT INTO mall_category(id,parent_id,category_code,name,level) VALUES (929100,NULL,'mapping_root','合成电子',1),(929101,929100,'mapping_headphones','耳机',2)");
        jdbc.update("INSERT INTO mall_attribute(id,attribute_code,name,value_type,option_json) VALUES (929110,'color','颜色','OPTION',JSON_ARRAY('黑色','白色'))");
        jdbc.update("INSERT INTO mall_category_attribute(category_id,attribute_id,sku_flag) VALUES (929101,929110,1)");
        jdbc.update("INSERT INTO mall_brand(id,brand_code,name) VALUES (929120,'mapping_brand','品牌A')");
        review("exact-current-definitions");
        jdbc.update("INSERT INTO mall_category(id,parent_id,category_code,name,level) VALUES (929102,929100,'mapping_duplicate','耳机',2)");
        fallback("duplicate-leaf-label","AMBIGUOUS_CATEGORY");
        jdbc.update("UPDATE mall_category SET deleted_at=UTC_TIMESTAMP(3) WHERE id=929102");
        review("soft-deleted-duplicate-hidden");
        jdbc.update("UPDATE mall_category SET status='DISABLED' WHERE id=929100");
        fallback("disabled-ancestor","UNKNOWN_CATEGORY");
        jdbc.update("UPDATE mall_category SET status='ENABLED' WHERE id=929100");
        jdbc.update("UPDATE mall_attribute SET status='DISABLED' WHERE id=929110");
        fallback("disabled-axis","UNKNOWN_SPEC");
        jdbc.update("UPDATE mall_attribute SET status='ENABLED',option_json=JSON_ARRAY('白色') WHERE id=929110");
        fallback("removed-option","UNKNOWN_SPEC_VALUE");
        jdbc.update("UPDATE mall_attribute SET option_json=JSON_ARRAY('黑色','白色') WHERE id=929110");
        jdbc.update("INSERT INTO mall_attribute(id,attribute_code,name,value_type,option_json) VALUES (929111,'another_color','颜色','OPTION',JSON_ARRAY('黑色'))");
        jdbc.update("INSERT INTO mall_category_attribute(category_id,attribute_id,sku_flag) VALUES (929101,929111,1)");
        fallback("duplicate-axis-label","AMBIGUOUS_SPEC");
        jdbc.update("UPDATE mall_attribute SET status='DISABLED' WHERE id=929111");
        jdbc.update("UPDATE mall_category_attribute SET sku_flag=0 WHERE category_id=929101 AND attribute_id=929110");
        fallback("non-sku-axis","UNKNOWN_SPEC");
        jdbc.update("UPDATE mall_category_attribute SET sku_flag=1 WHERE category_id=929101 AND attribute_id=929110");
        jdbc.update("INSERT INTO mall_brand(id,brand_code,name) VALUES (929121,'mapping_brand_duplicate','品牌A')");
        fallback("duplicate-brand-label","AMBIGUOUS_BRAND");
        jdbc.update("UPDATE mall_brand SET status='DISABLED' WHERE id=929121");
        jdbc.update("UPDATE mall_brand SET deleted_at=UTC_TIMESTAMP(3) WHERE id=929120");
        fallback("soft-deleted-brand","UNKNOWN_BRAND");
        jdbc.update("UPDATE mall_brand SET deleted_at=NULL WHERE id=929120");
        INPUT.set(MESSAGE.replace("品牌A","品牌a")); OUTPUT.set(VALID.replace("品牌A","品牌a"));
        fallback("case-is-not-an-alias","UNKNOWN_BRAND"); reset();
        OUTPUT.set(VALID.replace("不要品牌A","品牌A"));
        fallback("mention-does-not-mean-exclude","SEMANTIC_REVIEW_REQUIRED"); reset();
        INPUT.set("不要"+MESSAGE);
        fallback("negated-category","SEMANTIC_REVIEW_REQUIRED"); reset();
        INPUT.set(MESSAGE+"，颜色白色");
        OUTPUT.set(VALID.replace("\"specs\":[", "\"specs\":[{\"name\":\"color\",\"value\":\"白色\",\"quote\":\"color颜色白色\"},"));
        INPUT.set(INPUT.get()+"，color颜色白色");
        fallback("name-and-code-axis-conflict","CONFLICTING_SPEC"); reset();
        jdbc.update("UPDATE mall_attribute SET value_type='TEXT' WHERE id=929110");
        fallback("free-text-axis-needs-explicit-contract","UNCONTROLLED_SPEC");
        jdbc.update("UPDATE mall_attribute SET value_type='OPTION' WHERE id=929110");
        jdbc.update("INSERT INTO mall_category(id,parent_id,category_code,name,level) VALUES (929103,929101,'mapping_child','合成子类',3)");
        fallback("category-is-no-longer-leaf","UNKNOWN_CATEGORY");
        jdbc.update("UPDATE mall_category SET deleted_at=UTC_TIMESTAMP(3) WHERE id=929103");
        review("definitions-restored");
        int before=CALLS.get();jdbc.update("UPDATE ai_prompt_template SET status='DISABLED' WHERE id=928003");
        fallback("disabled-prompt-blocks-whole-pipeline","PROMPT_UNAVAILABLE"); assertThat(CALLS.get()).isEqualTo(before);
        assertThat(REQUESTS_VALID.get()).isTrue(); assertThat(budget.snapshot().chatUsed()).isEqualTo(CALLS.get());
        assertThat(redis.keys("smart-mall:rag:guide:v1:*")).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace",Integer.class)).isZero();
        Path output=Path.of(System.getProperty("smartmall.gate.guide-mapping-output","target/gates/guide-slot-mapping.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"checks",checks,
                "facts",Map.of("localChatHttpCalls",CALLS.get(),"chatBudgetUsed",budget.snapshot().chatUsed(),"messageRows",0,"traceRows",0,"guideStateKeys",0,"allSuccessfulMappingsRequireConfirmation",true),
                "scope","Real MySQL active prompt and exact current catalog lookup; production Chat HTTP adapter with local synthetic completions and Redis budget",
                "limitations","Internal confirmation preview only; no confirmation HTTP, automatic slot application, search fallback execution, semantic entailment/quality, full guide chat or formal provider acceptance"));
    }
    void reset(){INPUT.set(MESSAGE);OUTPUT.set(VALID);}
    void fallback(String name,String reason){var result=service.propose(INPUT.get());assertThat(result.outcome()).as(name).isEqualTo("SEARCH_FALLBACK");assertThat(result.reason()).as(name).isEqualTo(reason);assertThat(result.proposedSlots()).isNull();checks.add(Map.of("case",name,"outcome",result.outcome(),"reason",reason));}
    void review(String name){var result=service.propose(INPUT.get());assertThat(result.outcome()).as(name).isEqualTo("REVIEW_REQUIRED");assertThat(result.requiresConfirmation()).isTrue();assertThat(result.promptVersionId()).isEqualTo(928004L);assertThat(result.proposedSlots().categoryId()).isEqualTo("929101");assertThat(result.proposedSlots().specs()).containsEntry("color","黑色");assertThat(result.proposedSlots().excludeBrands()).containsExactly("品牌A");checks.add(Map.of("case",name,"outcome",result.outcome(),"requiresConfirmation",true));}
    static HttpServer model(){try{
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/v1/chat/completions",exchange->{
            CALLS.incrementAndGet();
            try(exchange){
                var request=JSON.readTree(exchange.getRequestBody().readAllBytes());var messages=request.path("messages");
                boolean valid=messages.size()==2 && messages.get(0).path("role").asText().equals("system")
                        && messages.get(1).path("role").asText().equals("user")
                        && JSON.readTree(messages.get(1).path("content").asText()).path("message").asText().equals(INPUT.get());
                if(!valid)REQUESTS_VALID.set(false);
                int status=200;
                Object response=Map.of("choices",List.of(Map.of("index",0,"message",Map.of("role","assistant","content",OUTPUT.get()),"finish_reason","stop")));
                byte[] bytes=JSON.writeValueAsBytes(response);exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);
            }catch(java.io.IOException ex){throw new java.io.UncheckedIOException(ex);}
        });server.setExecutor(THREADS);server.start();return server;
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
}
