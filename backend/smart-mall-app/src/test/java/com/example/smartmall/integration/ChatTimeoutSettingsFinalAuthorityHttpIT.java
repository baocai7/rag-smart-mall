package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.assertThat;
import com.example.smartmall.auth.domain.AccessTokenIssuer;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.*;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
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
class ChatTimeoutSettingsFinalAuthorityHttpIT {
    static final ObjectMapper JSON = new ObjectMapper();
    static final String PASSWORD = "SyntheticChatTimeoutFence123!";
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withImagePullPolicy(name -> false).withCommand("--log-bin-trust-function-creators=1").withDatabaseName("chat_timeout_settings_actor_final_authority_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name -> false).withExposedPorts(6379);
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url",MYSQL::getJdbcUrl); r.add("spring.datasource.username",MYSQL::getUsername);
        r.add("spring.datasource.password",MYSQL::getPassword); r.add("spring.data.redis.host",REDIS::getHost);
        r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379)); r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.chat.base-url",ChatTimeoutSettingsFinalAuthorityHttpIT::providerUrl);
        r.add("smart-mall.chat.api-key",()->"synthetic-timeout-placeholder");
        r.add("smart-mall.chat.model-name",()->"synthetic-timeout-model");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);
        r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwords;
    @Autowired HikariDataSource pool;
    @Autowired AccessTokenIssuer issuer;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final List<Map<String,Object>> observations=new ArrayList<>();
    @Autowired com.example.smartmall.rag.domain.ChatClient client;
    @Autowired com.example.smartmall.bootstrap.model.RedisModelCallBudget budget;
    static com.sun.net.httpserver.HttpServer provider;
    static java.util.concurrent.ExecutorService providerThreads;
    static final java.util.concurrent.atomic.AtomicReference<String> MODE=new java.util.concurrent.atomic.AtomicReference<>("FAST");
    static final java.util.concurrent.atomic.AtomicInteger CALLS=new java.util.concurrent.atomic.AtomicInteger();
    static final java.util.concurrent.atomic.AtomicBoolean AUTH_VALID=new java.util.concurrent.atomic.AtomicBoolean(true);
    final List<Map<String,Object>> transport=new ArrayList<>();
    static final String KEY="model.chat-request-timeout";
    static final com.example.smartmall.rag.domain.ChatClient.ChatRequest MESSAGE=new com.example.smartmall.rag.domain.ChatClient.ChatRequest(
            List.of(new com.example.smartmall.rag.domain.ChatClient.Message("user","synthetic timeout question")),64,0);
    static synchronized String providerUrl() {
        if(provider==null)try {
            provider=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
            providerThreads=java.util.concurrent.Executors.newCachedThreadPool(r->{Thread t=new Thread(r,"synthetic-timeout-provider");t.setDaemon(true);return t;});
            provider.setExecutor(providerThreads);provider.createContext("/v1/chat/completions",exchange->{
                CALLS.incrementAndGet();String mode=MODE.get();
                if(!"Bearer synthetic-timeout-placeholder".equals(exchange.getRequestHeaders().getFirst("Authorization")))AUTH_VALID.set(false);
                try {
                    exchange.getRequestBody().readAllBytes();
                    if(mode.equals("STREAM_BODY_DELAY")) {
                        exchange.getResponseHeaders().set("Content-Type","text/event-stream");exchange.sendResponseHeaders(200,0);
                        var out=exchange.getResponseBody();out.write(": ready\n\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));out.flush();
                        Thread.sleep(3300);
                        out.write("data: {\"choices\":[{\"delta\":{\"content\":\"synthetic-stream\"}}]}\n\ndata: [DONE]\n\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));out.flush();
                    } else {
                        if(mode.equals("HEADERS_DELAY"))Thread.sleep(3400);
                        byte[] bytes="{\"choices\":[{\"message\":{\"content\":\"synthetic-completion\"},\"finish_reason\":\"stop\"}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                        exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(200,bytes.length);exchange.getResponseBody().write(bytes);
                    }
                } catch(InterruptedException e){Thread.currentThread().interrupt();}
                catch(java.io.IOException e){/* Timed-out synthetic requests can close before the delayed write. */}
                finally {exchange.close();}
            });provider.start();
        } catch(java.io.IOException e){throw new IllegalStateException("Synthetic provider could not start",e);}
        return "http://127.0.0.1:"+provider.getAddress().getPort()+"/v1";
    }
    @AfterAll static void stopProvider(){if(provider!=null)provider.stop(0);if(providerThreads!=null)providerThreads.shutdownNow();}
    @Test @Timeout(180)
    void publishesTimeoutAndDemonstratesTheActualHttpBoundary()throws Exception {
        fixtures();String admin=login(1),customer=login(2),operator=login(3),secondAdmin=login(4);
        request("anonymous",null,"GET",path(),null,401);
        request("customer-denied",customer,"GET",path(),null,403);
        request("operator-publish-denied",operator,"POST",path(),body(0,3),403);
        String forged=issuer.issue(950002,"synthetic-timeout-forged",List.of("PLATFORM_ADMIN")).value();
        request("high-jwt-claim-denied",forged,"POST",path(),body(0,3),403);
        var initial=data(request("deployment-timeout",admin,"GET",path(),null,200));
        assertThat(initial.path("effective").path("version").asInt()).isZero();
        assertThat(initial.path("effective").path("requestTimeout").asText()).isEqualTo("PT6S");
        assertThat(initial.path("history").size()).isZero();
        MODE.set("HEADERS_DELAY");long started=System.nanoTime();
        assertThat(client.complete(MESSAGE).text()).isEqualTo("synthetic-completion");
        transport.add(Map.of("case","deployment-6s-accepts-3.4s-header-delay","elapsedMillis",elapsed(started),"result","SUCCESS"));
        var first=request("publish-3s",admin,"POST",path(),body(0,3),200);assertAudit(1,first);
        assertThat(data(first).path("requestTimeout").asText()).isEqualTo("PT3S");
        started=System.nanoTime();
        org.assertj.core.api.Assertions.assertThatThrownBy(()->client.complete(MESSAGE)).isInstanceOf(com.example.smartmall.rag.domain.ChatProviderUnavailableException.class);
        transport.add(Map.of("case","published-3s-rejects-3.4s-header-delay","elapsedMillis",elapsed(started),"result","TYPED_UNAVAILABLE"));
        assertThat(CALLS.get()).isEqualTo(2);assertThat(budget.snapshot().chatUsed()).isEqualTo(2);
        request("stale-version",admin,"POST",path(),body(0,4),409);
        for(String invalid:List.of("{}","null",body(1,3)+" {}",body(1,3).replace("true","false"),body(1,3).replace("true","\"true\""),
                body(1,3).replace("\"requestTimeoutSeconds\":3","\"requestTimeoutSeconds\":3.0"),body(1,2),body(1,61),
                body(1,3).replace("{","{\"url\":\"other\","),body(1,3).replace("{","{\"confirmed\":true,")))
            request("strict-body-"+observations.size(),admin,"POST",path(),invalid,400);
        request("read-query",admin,"GET",path()+"?configKey=other",null,400);
        request("publish-query",admin,"POST",path()+"?role=PLATFORM_ADMIN",body(1,4),400);
        var a=http.sendAsync(build(admin,"POST",path(),body(1,4)),HttpResponse.BodyHandlers.ofString());
        var b=http.sendAsync(build(secondAdmin,"POST",path(),body(1,5)),HttpResponse.BodyHandlers.ofString());
        var one=a.get(10,java.util.concurrent.TimeUnit.SECONDS);var two=b.get(10,java.util.concurrent.TimeUnit.SECONDS);
        observations.add(Map.of("case","concurrent-publication-a","status",one.statusCode()));observations.add(Map.of("case","concurrent-publication-b","status",two.statusCode()));
        assertThat(List.of(one.statusCode(),two.statusCode())).containsExactlyInAnyOrder(200,409);assertThat(versions()).isEqualTo(2);assertThat(audits()).isEqualTo(2);
        started=System.nanoTime();assertThat(client.complete(MESSAGE).text()).isEqualTo("synthetic-completion");
        transport.add(Map.of("case","published-4-or-5s-accepts-same-3.4s-header-delay","elapsedMillis",elapsed(started),"result","SUCCESS"));
        jdbc.update("UPDATE synthetic_timeout_fault SET enabled=1 WHERE id=1");
        request("audit-refusal-rolls-back-publication",admin,"POST",path(),body(2,3),503);
        assertThat(versions()).isEqualTo(2);assertThat(audits()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT version_no FROM sys_config WHERE config_key=? AND status='ACTIVE'",Integer.class,KEY)).isEqualTo(2);
        jdbc.update("UPDATE synthetic_timeout_fault SET enabled=0 WHERE id=1");
        var recovered=request("audit-recovery",admin,"POST",path(),body(2,3),200);assertAudit(3,recovered);
        MODE.set("STREAM_BODY_DELAY");var deltas=new ArrayList<com.example.smartmall.rag.domain.ChatClient.ChatDelta>();started=System.nanoTime();
        client.stream(MESSAGE,deltas::add);long streamMillis=elapsed(started);
        assertThat(streamMillis).isGreaterThanOrEqualTo(3000);assertThat(deltas).anyMatch(d->"synthetic-stream".equals(d.text()));assertThat(deltas.getLast().done()).isTrue();
        transport.add(Map.of("case","headers-immediate-body-after-3.3s-is-not-cut-off-by-request-timeout","elapsedMillis",streamMillis,"result","STREAM_DONE","notWholeSseDeadline",true));
        assertThat(CALLS.get()).isEqualTo(4);assertThat(budget.snapshot().chatUsed()).isEqualTo(4);
        assertThat(jdbc.update("DELETE FROM sys_user_role WHERE user_id=?", 950001)).isEqualTo(1);
        try {request("same-jwt-actor-role-revoked-read",admin,"GET",path(),null,403);request("same-jwt-actor-role-revoked-publish",admin,"POST",path(),body(3,4),403);}
        finally {jdbc.update("INSERT IGNORE INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'", 950001);}
        request("actor-role-restored",admin,"GET",path(),null,200);
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('requestTimeoutSeconds',0) WHERE config_key=? AND status='ACTIVE'",KEY);
        request("corrupt-settings",admin,"GET",path(),null,503);
        org.assertj.core.api.Assertions.assertThatThrownBy(()->client.complete(MESSAGE)).isInstanceOf(com.example.smartmall.shared.error.ApiException.class);
        assertThat(CALLS.get()).isEqualTo(4);assertThat(budget.snapshot().chatUsed()).isEqualTo(4);
        jdbc.update("UPDATE sys_config SET value_json=JSON_OBJECT('requestTimeoutSeconds',3) WHERE config_key=? AND status='ACTIVE'",KEY);
        request("corrupt-settings-repair",admin,"GET",path(),null,200);
        try(var holdOne=pool.getConnection();var holdTwo=pool.getConnection()){request("database-pool-unavailable",admin,"POST",path(),body(3,4),503);}
        var finalRead=data(request("database-recovery-history",admin,"GET",path(),null,200));assertThat(finalRead.path("history").size()).isEqualTo(3);
        assertThat(finalRead.path("history").get(0).path("version").asInt()).isEqualTo(3);assertThat(versions()).isEqualTo(3);assertThat(audits()).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=? AND status='ACTIVE'",Integer.class,KEY)).isEqualTo(1);
        assertThat(AUTH_VALID.get()).isTrue();assertThat(budget.snapshot().embeddingUsed()).isZero();
        for(String table:List.of("ai_chat_message","ai_trace","ops_index_job"))assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM "+table,Integer.class)).isZero();
    }
    long elapsed(long start){return java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);}
    void fixtures(){
        for(int n=1;n<=4;n++){jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic timeout settings','ACTIVE')",950000+n,"chat_timeout_"+n,passwords.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",950000+n,List.of("PLATFORM_ADMIN","CUSTOMER","PRODUCT_OPERATOR","PLATFORM_ADMIN").get(n-1));}
        jdbc.execute("CREATE TABLE synthetic_timeout_fault (id INT PRIMARY KEY,enabled INT NOT NULL)");jdbc.update("INSERT INTO synthetic_timeout_fault VALUES(1,0)");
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
    String path(){return "/api/v1/admin/platform/chat-timeout-settings";}
    String body(int version,int seconds){return "{\"confirmed\":true,\"expectedVersion\":"+version+",\"requestTimeoutSeconds\":"+seconds+"}";}
    int versions(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_config WHERE config_key=?",Integer.class,KEY);}
    int audits(){return jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='SYS_CONFIG_UPDATE' AND target_type='CHAT_REQUEST_TIMEOUT_SETTINGS'",Integer.class);}
    void assertAudit(int version,HttpResponse<String> response){var rows=jdbc.queryForList("SELECT a.trace_id,a.actor_user_id,a.actor_role_code FROM sys_audit_log a JOIN sys_config c ON a.target_id=CAST(c.id AS CHAR) WHERE a.target_type='CHAT_REQUEST_TIMEOUT_SETTINGS' AND c.config_key=? AND c.version_no=?",KEY,version);assertThat(rows).hasSize(1);assertThat(((Number)rows.getFirst().get("actor_user_id")).longValue()).isEqualTo(950001);assertThat(rows.getFirst()).containsEntry("actor_role_code","PLATFORM_ADMIN").containsEntry("trace_id",response.headers().firstValue("X-Trace-Id").orElseThrow());}
    @AfterEach void archive()throws Exception{Path out=Path.of(System.getProperty("smartmall.gate.chat-timeout-settings-actor-final-authority-output","target/gates/chat-timeout-settings-actor-final-authority.json"));Files.createDirectories(out.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",observations,"transport",transport,"syntheticChatHttpCount",CALLS.get(),"scope","Real local application settings HTTP, MySQL/Redis and production Chat adapter against local synthetic HTTP/SSE server","limitations","No formal provider, fees, UI or whole-stream deadline; startup connect timeout unchanged; in-flight requests keep built request timeout"));}
    String login(int n)throws Exception{var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/auth/login")).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of("account","chat_timeout_"+n,"password",PASSWORD)))).build();var response=http.send(req,HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case","login-"+n,"status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);return data(response).path("accessToken").asText();}
    JsonNode data(HttpResponse<String> response)throws Exception{return JSON.readTree(response.body()).path("data");}
    HttpRequest build(String token,String method,String path,String body){var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(10));if(token!=null)b.header("Authorization","Bearer "+token);if(body!=null)b.header("Content-Type","application/json");return b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build();}
    HttpResponse<String> request(String name,String token,String method,String path,String body,int status)throws Exception{var response=http.send(build(token,method,path,body),HttpResponse.BodyHandlers.ofString());observations.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);assertThat(response.body()).doesNotContain("value_cipher","value_json","created_by","synthetic chat timeout audit rejection","SQLSTATE","jdbc:","apiKey","baseUrl");if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");return response;}
}
