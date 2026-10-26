package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static com.example.smartmall.test.GuideSlotProposalFixtures.*;
import com.example.smartmall.rag.application.GuideSlotExtractionService;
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

/** Real prompt DB and production Chat HTTP/budget adapter. No business guide HTTP or semantic-quality claim. */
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
        "smart-mall.model.daily-budget.chat-calls=12","management.health.elasticsearch.enabled=false",
        "spring.data.redis.repositories.enabled=false"})
class GuideSlotExtractionProviderIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String PROMPT="Extract only explicit quoted shopping slots using the fixed application schema.";
    static final AtomicReference<String> MODE=new AtomicReference<>("valid");
    static final AtomicInteger CALLS=new AtomicInteger();static final AtomicBoolean REQUESTS_VALID=new AtomicBoolean(true);
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("guide_extraction_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.chat.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @Autowired GuideSlotExtractionService service;
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired ModelCallBudgetStatusPort budget;
    final List<Map<String,Object>> checks=new ArrayList<>();
    @AfterAll static void close(){MODEL.stop(0);THREADS.shutdownNow();}

    @Test @Timeout(90)
    void activePromptQuotedSchemaProviderErrorsAndDailyBudgetRemainIndependent()throws Exception{
        fallback("missing-prompt","PROMPT_UNAVAILABLE");assertThat(CALLS.get()).isZero();
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (928001,'guide_prompt_author','unused','Synthetic','ACTIVE'),(928002,'guide_prompt_reviewer','unused','Synthetic','ACTIVE')");
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (928003,'GUIDE_SLOT_EXTRACTION','Synthetic extraction','Synthetic contract validation',928001)");
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) VALUES (928004,928003,1,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'DRAFT',928001)",PROMPT,PROMPT);
        fallback("draft-prompt","PROMPT_UNAVAILABLE");assertThat(CALLS.get()).isZero();
        jdbc.update("UPDATE ai_prompt_version SET status='ACTIVE',approved_by=928002,activated_at=UTC_TIMESTAMP(3) WHERE id=928004");
        proposed("active-v1",928004,1);
        for(var mode:List.of("malformed","unknown","duplicate","trailing","fabricated")){MODE.set(mode);fallback(mode,"INVALID_OUTPUT");}
        MODE.set("partial");fallback("incomplete-finish","INCOMPLETE_OUTPUT");
        MODE.set("empty");fallback("empty-proposal","NO_EXPLICIT_SLOTS");
        MODE.set("quota");fallback("provider-quota","MODEL_QUOTA_EXHAUSTED");
        MODE.set("unavailable");fallback("provider-unavailable","MODEL_UNAVAILABLE");
        MODE.set("timeout");fallback("provider-timeout","MODEL_UNAVAILABLE");
        assertThat(CALLS.get()).isEqualTo(11);
        jdbc.update("UPDATE ai_prompt_template SET status='DISABLED' WHERE id=928003");
        fallback("disabled-template","PROMPT_UNAVAILABLE");assertThat(CALLS.get()).isEqualTo(11);
        jdbc.update("UPDATE ai_prompt_template SET status='ENABLED' WHERE id=928003");
        jdbc.update("UPDATE ai_prompt_version SET content='synthetic changed without matching hash' WHERE id=928004");
        fallback("prompt-hash-mismatch","PROMPT_UNAVAILABLE");assertThat(CALLS.get()).isEqualTo(11);
        jdbc.update("UPDATE ai_prompt_version SET status='RETIRED' WHERE id=928004");
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by,approved_by,activated_at) VALUES (928005,928003,2,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'ACTIVE',928001,928002,UTC_TIMESTAMP(3))",PROMPT,PROMPT);
        MODE.set("valid");proposed("active-v2",928005,2);
        assertThatThrownBy(()->service.extract(MESSAGE)).isInstanceOfSatisfying(RateLimitException.class,e->assertThat(e.retryAfterSeconds()).isPositive());
        checks.add(Map.of("case","daily-call-limit","outcome","RATE_LIMITED","retryAfterPresent",true));
        assertThat(CALLS.get()).isEqualTo(12);assertThat(budget.snapshot().chatUsed()).isEqualTo(12);
        assertThat(REQUESTS_VALID.get()).isTrue();assertThat(redis.keys("smart-mall:rag:guide:v1:*")).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace",Integer.class)).isZero();
        Path output=Path.of(System.getProperty("smartmall.gate.guide-extraction-output","target/gates/guide-slot-extraction.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"checks",checks,
                "facts",Map.of("localChatHttpCalls",12,"chatBudgetUsed",12,"dailyLimitBlockedBeforeHttp",true,"messageRows",0,"traceRows",0,"guideStateKeys",0,"requestRoleAndMessageContractValid",true),
                "scope","Real MySQL active prompt/hash gate, production Chat HTTP adapter and Redis call budget, local synthetic completions; internal extraction only",
                "limitations","No business guide HTTP, actual search fallback execution, state/message mutation, catalog mapping or semantic entailment/negation quality, formal provider or UI acceptance"));
    }
    void fallback(String name,String reason){var result=service.extract(MESSAGE);assertThat(result.outcome()).as(name).isEqualTo("SEARCH_FALLBACK");assertThat(result.reason()).as(name).isEqualTo(reason);assertThat(result.proposal()).isNull();checks.add(Map.of("case",name,"outcome",result.outcome(),"reason",reason));}
    void proposed(String name,long id,int version){var result=service.extract(MESSAGE);assertThat(result.outcome()).as(name).isEqualTo("PROPOSED");assertThat(result.promptVersionId()).isEqualTo(id);assertThat(result.promptVersion()).isEqualTo(version);assertThat(result.proposal().budget().max()).isEqualByComparingTo("120");checks.add(Map.of("case",name,"outcome",result.outcome(),"promptVersion",version));}
    static HttpServer model(){try{
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/v1/chat/completions",exchange->{
            String mode=MODE.get();CALLS.incrementAndGet();
            try(exchange){
                var request=JSON.readTree(exchange.getRequestBody().readAllBytes());var messages=request.path("messages");
                boolean valid=messages.size()==2 && messages.get(0).path("role").asText().equals("system")
                        && messages.get(1).path("role").asText().equals("user")
                        && JSON.readTree(messages.get(1).path("content").asText()).path("message").asText().equals(MESSAGE)
                        && request.path("max_tokens").asInt()==2048 && request.path("temperature").asDouble()==0;
                if(!valid)REQUESTS_VALID.set(false);
                if(mode.equals("timeout"))Thread.sleep(2500);
                int status=mode.equals("quota")?429:mode.equals("unavailable")?503:200;
                String content=switch(mode){case "malformed"->"{broken";case "unknown"->VALID.replace("\"category\":","\"categoryId\":\"7\",\"category\":");
                    case "duplicate"->VALID.replace("\"min\":80","\"min\":1,\"min\":80");case "trailing"->VALID+" {}";
                    case "fabricated"->VALID.replace("\"min\":80","\"min\":79");case "empty"->EMPTY;default->VALID;};
                Object response=status!=200?Map.of("error",Map.of("code",status==429?"insufficient_quota":"unavailable","message","synthetic private error")):
                        Map.of("choices",List.of(Map.of("index",0,"message",Map.of("role","assistant","content",content),"finish_reason",mode.equals("partial")?"length":"stop")));
                byte[] bytes=JSON.writeValueAsBytes(response);exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);
            }catch(InterruptedException ex){Thread.currentThread().interrupt();}catch(java.io.IOException ex){/* Expected after the synthetic timeout closes its socket. */}
        });server.setExecutor(THREADS);server.start();return server;
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
}
