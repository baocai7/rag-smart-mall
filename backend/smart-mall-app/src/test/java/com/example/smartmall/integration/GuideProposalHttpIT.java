package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import static com.example.smartmall.test.GuideSlotProposalFixtures.*;
import com.example.smartmall.rag.application.GuideStateService;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.zaxxer.hikari.HikariDataSource;
import org.testcontainers.DockerClientFactory;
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

/** Real business HTTP preview and explicit confirmation with isolated synthetic dependencies. */
@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.main.banner-mode=off","spring.datasource.hikari.maximum-pool-size=2","spring.datasource.hikari.connection-timeout=500","spring.data.redis.timeout=500ms","logging.level.root=WARN","smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false","smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic",
        "smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.model-name=synthetic-chat",
        "smart-mall.embedding.api-key=synthetic-placeholder","smart-mall.embedding.base-url=http://127.0.0.1:9/v1",
        "smart-mall.chat.max-retries=0","smart-mall.chat.request-timeout=2s",
        "smart-mall.model.daily-budget.chat-calls=100","management.health.elasticsearch.enabled=false",
        "spring.data.redis.repositories.enabled=false"})
class GuideProposalHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final String PROMPT="Extract only explicit quoted shopping slots using the fixed application schema.";
    static final AtomicReference<String> OUTPUT=new AtomicReference<>(VALID);
    static final AtomicReference<String> INPUT=new AtomicReference<>(MESSAGE);
    static volatile CountDownLatch ENTERED=new CountDownLatch(0),RELEASE=new CountDownLatch(0);
    static final AtomicBoolean BLOCK=new AtomicBoolean();
    static final AtomicInteger CALLS=new AtomicInteger();static final AtomicBoolean REQUESTS_VALID=new AtomicBoolean(true);
    static final ExecutorService THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withDatabaseName("guide_confirmation_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.chat.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;
    @Autowired PasswordEncoder passwords;
    @Autowired HikariDataSource pool;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    static final String PASSWORD="SyntheticConfirm123!",ORIGIN="http://localhost:5173";
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired ModelCallBudgetStatusPort budget;
    @AfterAll static void close(){MODEL.stop(0);THREADS.shutdownNow();}

    @Test @Timeout(150)
    void previewConfirmationOwnersRevisionsExpiryAndFaultsUseRealHttp() throws Exception {
        for(int n=1;n<=3;n++){
            jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic confirmation','ACTIVE')",930000+n,"guide_confirm_"+n,passwords.encode(PASSWORD));
            jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",930000+n,n==3?"PLATFORM_ADMIN":"CUSTOMER");
        }
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (928003,'GUIDE_SLOT_EXTRACTION','Synthetic confirmation','Synthetic confirmation validation',930001)");
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by,approved_by,activated_at) VALUES (928004,928003,1,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'ACTIVE',930001,930002,UTC_TIMESTAMP(3))",PROMPT,PROMPT);
        jdbc.update("INSERT INTO mall_category(id,parent_id,category_code,name,level) VALUES (929100,NULL,'confirm_root','合成电子',1),(929101,929100,'confirm_headphones','耳机',2)");
        jdbc.update("INSERT INTO mall_attribute(id,attribute_code,name,value_type,option_json) VALUES (929110,'color','颜色','OPTION',JSON_ARRAY('黑色'))");
        jdbc.update("INSERT INTO mall_category_attribute(category_id,attribute_id,sku_flag) VALUES (929101,929110,1)");
        jdbc.update("INSERT INTO mall_brand(id,brand_code,name) VALUES (929120,'confirm_brand','品牌A')");
        String a=login(1),b=login(2),admin=login(3);var guest=guest("primary-guest");var other=guest("other-guest");String id=guest.get(0),cookie=guest.get(1);
        int before=CALLS.get();
        call("missing-owner","POST",path(id),null,null,preview(null),ORIGIN,401);
        call("guest-origin-required","POST",path(id),null,cookie,preview(null),null,403);
        call("untrusted-origin","POST",path(id),null,cookie,preview(null),"https://untrusted.invalid",403);
        call("other-guest-denied","POST",path(id),null,other.get(1),preview(null),ORIGIN,404);
        call("admin-nonowner-denied","POST",path(id),admin,null,preview(null),null,404);assertThat(CALLS.get()).isEqualTo(before);
        var first=data(call("preview-with-empty-revision-fence","POST",path(id),null,cookie,preview(null),ORIGIN,200));
        assertThat(first.path("outcome").asText()).isEqualTo("REVIEW_REQUIRED");assertThat(first.path("requiresConfirmation").asBoolean()).isTrue();
        assertThat(first.path("expiresInMillis").asLong()).isBetween(1L,180000L);
        var state=data(call("preview-does-not-apply-slots","GET",state(id),null,cookie,null,null,200));
        assertThat(state.path("initialized").asBoolean()).isTrue();assertThat(state.path("guideSlots").has("categoryId")).isFalse();
        assertThat(state.path("revision").asText()).isEqualTo(base(first));
        call("not-confirmed","POST",path(id)+"/confirm",null,cookie,confirm(first,false),ORIGIN,400);
        var stringTrue=confirm(first,true);stringTrue.put("confirmed","true");
        call("string-true-is-not-explicit-boolean","POST",path(id)+"/confirm",null,cookie,stringTrue,ORIGIN,400);
        var forged=confirm(first,true);forged.put("guideSlots",Map.of("categoryId","1"));
        call("client-slots-not-accepted","POST",path(id)+"/confirm",null,cookie,forged,ORIGIN,400);
        forged=confirm(first,true);forged.put("guideRound",5);
        call("client-round-not-accepted","POST",path(id)+"/confirm",null,cookie,forged,ORIGIN,400);
        var wrong=confirm(first,true);wrong.put("expectedRevision",UUID.randomUUID().toString());
        call("revision-binding","POST",path(id)+"/confirm",null,cookie,wrong,ORIGIN,409);
        wrong=confirm(first,true);wrong.put("proposalToken",UUID.randomUUID().toString());
        call("opaque-token-binding","POST",path(id)+"/confirm",null,cookie,wrong,ORIGIN,404);
        call("other-session-token-denied","POST",path(other.get(0))+"/confirm",null,other.get(1),confirm(first,true),ORIGIN,404);
        call("other-owner-confirm-denied","POST",path(id)+"/confirm",b,null,confirm(first,true),null,404);
        JsonNode applied;
        var executor=Executors.newFixedThreadPool(2);
        try {
            var one=executor.submit(()->call("concurrent-pending-confirm-one","POST",path(id)+"/confirm",null,cookie,confirm(first,true),ORIGIN,200));
            var two=executor.submit(()->call("concurrent-pending-confirm-two","POST",path(id)+"/confirm",null,cookie,confirm(first,true),ORIGIN,200));
            applied=data(one.get());assertThat(applied.path("revision").asText()).isEqualTo(data(two.get()).path("revision").asText());
        } finally { executor.shutdownNow(); }
        assertThat(applied.path("guideRound").asInt()).isZero();assertThat(applied.path("guideSlots").path("categoryId").asText()).isEqualTo("929101");
        assertThat(applied.path("guideSlots").path("specs").path("color").asText()).isEqualTo("黑色");
        String revision=applied.path("revision").asText();String proposalKey=proposalKey(id);
        long priorTtl=redis.getExpire(proposalKey,TimeUnit.MILLISECONDS);
        var repeated=data(call("lost-response-idempotent-retry","POST",path(id)+"/confirm",null,cookie,confirm(first,true),ORIGIN,200));
        assertThat(repeated.path("revision").asText()).isEqualTo(revision);assertThat(redis.getExpire(proposalKey,TimeUnit.MILLISECONDS)).isLessThanOrEqualTo(priorTtl);
        var reset=data(call("reset-after-confirm","POST",state(id)+"/reset",null,cookie,Map.of("expectedRevision",revision),ORIGIN,200));revision=reset.path("revision").asText();
        call("applied-token-cannot-resurrect-after-reset","POST",path(id)+"/confirm",null,cookie,confirm(first,true),ORIGIN,409);
        var pending=data(call("preview-before-directory-change","POST",path(id),null,cookie,preview(revision),ORIGIN,200));
        jdbc.update("UPDATE mall_attribute SET status='DISABLED' WHERE id=929110");
        call("confirm-revalidates-current-directory","POST",path(id)+"/confirm",null,cookie,confirm(pending,true),ORIGIN,409);
        jdbc.update("UPDATE mall_attribute SET status='ENABLED',option_json=JSON_ARRAY('黑色','白色') WHERE id=929110");
        call("changed-definition-fingerprint","POST",path(id)+"/confirm",null,cookie,confirm(pending,true),ORIGIN,409);
        jdbc.update("UPDATE mall_attribute SET option_json=JSON_ARRAY('黑色') WHERE id=929110");
        var newer=data(call("new-preview-replaces-previous","POST",path(id),null,cookie,preview(revision),ORIGIN,200));
        call("superseded-token-denied","POST",path(id)+"/confirm",null,cookie,confirm(pending,true),ORIGIN,404);
        redis.expire(proposalKey(id),Duration.ofMillis(150));Thread.sleep(300);
        call("expired-proposal-denied","POST",path(id)+"/confirm",null,cookie,confirm(newer,true),ORIGIN,404);
        pending=data(call("preview-before-state-expiry","POST",path(id),null,cookie,preview(revision),ORIGIN,200));
        redis.expire(stateKey(id),Duration.ofMillis(150));Thread.sleep(300);
        call("expired-base-state-not-recreated","POST",path(id)+"/confirm",null,cookie,confirm(pending,true),ORIGIN,409);
        var ttlGuest=guest("ttl-guest");String tid=ttlGuest.get(0),tc=ttlGuest.get(1);
        var ttlPreview=data(call("ttl-initial-fence","POST",path(tid),null,tc,preview(null),ORIGIN,200));
        redis.expire(stateKey(tid),Duration.ofMillis(2500));
        var capped=data(call("preview-capped-by-base-state-expiry","POST",path(tid),null,tc,preview(base(ttlPreview)),ORIGIN,200));
        assertThat(capped.path("expiresInMillis").asLong()).isBetween(1L,2500L);
        var fault=guest("fault-guest");String fid=fault.get(0),fc=fault.get(1);
        var fp=data(call("fault-preview","POST",path(fid),null,fc,preview(null),ORIGIN,200));String fk=proposalKey(fid),raw=redis.opsForValue().get(fk);
        redis.opsForValue().set(fk,"{corrupt",Duration.ofMinutes(1));
        call("bad-proposal-cache-is-503","POST",path(fid)+"/confirm",null,fc,confirm(fp,true),ORIGIN,503);
        redis.opsForValue().set(fk,raw,Duration.ofMinutes(1));
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try { call("redis-outage-no-success","POST",path(fid)+"/confirm",null,fc,confirm(fp,true),ORIGIN,503); }
        finally { docker.unpauseContainerCmd(REDIS.getContainerId()).exec(); }
        try(var one=pool.getConnection();var two=pool.getConnection()) {
            call("owner-db-unavailable","POST",path(fid)+"/confirm",null,fc,confirm(fp,true),ORIGIN,503);
        }
        call("dependencies-recovered-confirm","POST",path(fid)+"/confirm",null,fc,confirm(fp,true),ORIGIN,200);
        var claim=guest("claim-pending-guest");String cid=claim.get(0),cc=claim.get(1);
        var cp=data(call("claim-pending-preview","POST",path(cid),null,cc,preview(null),ORIGIN,200));
        call("claim-before-confirm","POST","/assistant/sessions/"+cid+"/claim",a,cc,Map.of(),null,200);
        call("old-owner-after-claim","POST",path(cid)+"/confirm",null,cc,confirm(cp,true),ORIGIN,404);
        call("new-owner-does-not-import-preview","POST",path(cid)+"/confirm",a,null,confirm(cp,true),null,404);
        var own=data(call("claimed-owner-empty-state","GET",state(cid),a,null,null,null,200));assertThat(own.path("initialized").asBoolean()).isFalse();
        var race=guest("model-race-guest");String rid=race.get(0),rc=race.get(1);ENTERED=new CountDownLatch(1);RELEASE=new CountDownLatch(1);BLOCK.set(true);
        var task=Executors.newSingleThreadExecutor();
        try {
            var delayed=task.submit(()->call("owner-changed-during-model","POST",path(rid),null,rc,preview(null),ORIGIN,404));
            assertThat(ENTERED.await(3,TimeUnit.SECONDS)).isTrue();
            call("claim-not-blocked-by-model-transaction","POST","/assistant/sessions/"+rid+"/claim",a,rc,Map.of(),null,200);
            RELEASE.countDown();delayed.get();
        } finally { RELEASE.countDown();BLOCK.set(false);task.shutdownNow(); }
        var resetRace=guest("reset-race-guest");String rr=resetRace.get(0),rrc=resetRace.get(1);
        var rp=data(call("reset-race-initial-preview","POST",path(rr),null,rrc,preview(null),ORIGIN,200));
        ENTERED=new CountDownLatch(1);RELEASE=new CountDownLatch(1);BLOCK.set(true);var resetExecutor=Executors.newSingleThreadExecutor();
        try {
            var delayed=resetExecutor.submit(()->call("revision-changed-during-model","POST",path(rr),null,rrc,preview(base(rp)),ORIGIN,409));
            assertThat(ENTERED.await(3,TimeUnit.SECONDS)).isTrue();
            call("reset-not-blocked-by-model-transaction","POST",state(rr)+"/reset",null,rrc,Map.of("expectedRevision",base(rp)),ORIGIN,200);
            RELEASE.countDown();delayed.get();
        } finally { RELEASE.countDown();BLOCK.set(false);resetExecutor.shutdownNow(); }
        jdbc.update("UPDATE ai_chat_session SET expires_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE session_no=?",rr);
        call("expired-owner-session","POST",path(rr)+"/confirm",null,rrc,confirm(rp,true),ORIGIN,404);
        incrementalJourney(b,admin);
        var explicitEdits=explicitEditingJourney(b,admin);
        var empty=guest("disabled-prompt-guest");before=CALLS.get();jdbc.update("UPDATE ai_prompt_template SET status='DISABLED' WHERE id=928003");
        var fallback=data(call("fallback-without-token","POST",path(empty.get(0)),null,empty.get(1),preview(null),ORIGIN,200));
        assertThat(fallback.path("outcome").asText()).isEqualTo("SEARCH_FALLBACK");assertThat(fallback.has("proposalToken")).isFalse();assertThat(CALLS.get()).isEqualTo(before);
        assertThat(REQUESTS_VALID.get()).isTrue();assertThat(budget.snapshot().chatUsed()).isEqualTo(CALLS.get());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message",Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace",Integer.class)).isZero();
        Path output=Path.of(System.getProperty("smartmall.gate.guide-confirmation-output","target/gates/guide-explicit-edits-http.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("generatedAt",Instant.now().toString(),"requests",requests,
                "facts",Map.of("localSyntheticChatHttpCalls",CALLS.get(),"chatBudgetUsed",budget.snapshot().chatUsed(),"messageRows",0,"traceRows",0,"guideRoundAfterConfirmation",0,"serverOwnedSlotsOnly",true,"responseLossRetrySameRevision",true,"modelCallHoldsNoOwnerLock",true,"incrementalMergeVerified",true,"explicitEdits",explicitEdits),
                "scope","Real HTTP/login/JWT/guest Origin/MySQL ownership and current catalog/Redis two-key Lua confirmation with local synthetic Chat",
                "limitations","Confirmation changes explicit short-term slots only; no chat turn advancement, message metadata, candidate chat, generated questions, formal provider or UI acceptance; no distributed MySQL/Redis transaction"));
    }
    void incrementalJourney(String otherUser,String admin)throws Exception{
        jdbc.update("UPDATE mall_attribute SET option_json=JSON_ARRAY('黑色','蓝色') WHERE id=929110");
        jdbc.update("INSERT INTO mall_category(id,parent_id,category_code,name,level) VALUES (929102,929100,'increment_tablet','平板',2)");
        jdbc.update("INSERT INTO mall_brand(id,brand_code,name) VALUES (929121,'increment_brand_b','品牌B')");
        var fresh=guest("first-merge-guest");INPUT.set(MESSAGE);OUTPUT.set(VALID);
        var firstMerge=data(call("first-merge-empty-state","POST",path(fresh.get(0)),null,fresh.get(1),Map.of("message",MESSAGE,"updateMode","MERGE"),ORIGIN,200));
        assertThat(firstMerge.path("outcome").asText()).isEqualTo("REVIEW_REQUIRED");assertThat(firstMerge.path("updateMode").asText()).isEqualTo("MERGE");
        assertThat(data(call("first-merge-preview-empty-slots","GET",state(fresh.get(0)),null,fresh.get(1),null,null,200)).path("guideSlots").hasNonNull("categoryId")).isFalse();
        assertThat(confirmedMerge(fresh.get(0),fresh.get(1),firstMerge).path("guideSlots").path("categoryId").asText()).isEqualTo("929101");
        var user=guest("incremental-guest");String id=user.get(0),cookie=user.get(1);
        var seed=Map.of("categoryId","929101","budgetMin",80,"budgetMax",120,"scenario","通勤","specs",Map.of("color","黑色"),"excludeBrands",List.of("品牌A"),"onlyInStock",true);
        var current=data(call("incremental-seed","PUT",state(id),null,cookie,Map.of("guideSlots",seed),ORIGIN,200));
        String initialRevision=current.path("revision").asText();int before=CALLS.get();
        for(Object mode:List.of(true,1,List.of("MERGE"),"merge"))call("invalid-update-mode","POST",path(id),null,cookie,Map.of("message","场景通勤","expectedRevision",initialRevision,"updateMode",mode),ORIGIN,400);
        call("client-merge-slots-rejected","POST",path(id),null,cookie,Map.of("expectedRevision",initialRevision,"message","场景通勤","updateMode","MERGE","proposedSlots",Map.of("onlyInStock",false)),ORIGIN,400);
        call("merge-other-user","POST",path(id),otherUser,null,Map.of("message","场景通勤","expectedRevision",initialRevision,"updateMode","MERGE"),null,404);
        call("merge-admin-nonowner","POST",path(id),admin,null,Map.of("message","场景通勤","expectedRevision",initialRevision,"updateMode","MERGE"),null,404);
        assertThat(CALLS.get()).isEqualTo(before);

        var scenario=emptyOutput();scenario.put("scenario",Map.of("value","运动","quote","场景改为运动"));
        var preview=merge(id,cookie,current,"场景改为运动",scenario);
        assertThat(preview.path("updateMode").asText()).isEqualTo("MERGE");assertThat(preview.path("requiresConfirmation").asBoolean()).isTrue();
        var proposed=preview.path("proposedSlots");assertThat(proposed.path("categoryId").asText()).isEqualTo("929101");
        assertThat(proposed.path("budgetMin").decimalValue()).isEqualByComparingTo("80");assertThat(proposed.path("budgetMax").decimalValue()).isEqualByComparingTo("120");
        assertThat(proposed.path("specs").path("color").asText()).isEqualTo("黑色");assertThat(proposed.path("excludeBrands").get(0).asText()).isEqualTo("品牌A");assertThat(proposed.path("onlyInStock").asBoolean()).isTrue();
        assertThat(data(call("preview-does-not-apply-merge","GET",state(id),null,cookie,null,null,200))).isEqualTo(current);
        call("merge-explicit-false","POST",path(id)+"/confirm",null,cookie,confirm(preview,false),ORIGIN,400);
        current=confirmedMerge(id,cookie,preview);
        assertThat(data(call("merge-confirm-retry","POST",path(id)+"/confirm",null,cookie,confirm(preview,true),ORIGIN,200))).isEqualTo(current);

        preview=merge(id,cookie,current,"预算上限改为200元",budgetOutput(null,200,"预算上限改为200元"));current=confirmedMerge(id,cookie,preview);
        assertThat(current.path("guideSlots").path("budgetMin").decimalValue()).isEqualByComparingTo("80");
        preview=merge(id,cookie,current,"预算下限改为50元",budgetOutput(50,null,"预算下限改为50元"));current=confirmedMerge(id,cookie,preview);
        assertThat(current.path("guideSlots").path("budgetMax").decimalValue()).isEqualByComparingTo("200");
        var spec=emptyOutput();spec.put("specs",List.of(Map.of("name","颜色","value","蓝色","quote","颜色改为蓝色")));
        preview=merge(id,cookie,current,"颜色改为蓝色",spec);current=confirmedMerge(id,cookie,preview);
        assertThat(current.path("guideSlots").path("specs").path("color").asText()).isEqualTo("蓝色");
        var brand=emptyOutput();brand.put("excludeBrands",List.of(Map.of("value","品牌B","quote","排除品牌B")));
        preview=merge(id,cookie,current,"排除品牌B",brand);current=confirmedMerge(id,cookie,preview);
        assertThat(current.path("guideSlots").path("excludeBrands")).isEqualTo(JSON.valueToTree(List.of("品牌A","品牌B")));
        assertThat(current.path("guideSlots").path("scenario").asText()).isEqualTo("运动");assertThat(current.path("guideSlots").path("onlyInStock").asBoolean()).isTrue();

        var conflict=merge(id,cookie,current,"预算上限改为40元",budgetOutput(null,40,"预算上限改为40元"));
        assertThat(conflict.path("reason").asText()).isEqualTo("MERGED_SLOTS_INVALID");assertThat(conflict.hasNonNull("proposalToken")).isFalse();
        long ttl=redis.getExpire(stateKey(id),TimeUnit.MILLISECONDS);
        var identical=merge(id,cookie,current,"预算上限200.00元",budgetOutput(null,new java.math.BigDecimal("200.00"),"预算上限200.00元"));
        assertThat(identical.path("reason").asText()).isEqualTo("NO_SLOT_CHANGES");assertThat(identical.hasNonNull("proposalToken")).isFalse();assertThat(redis.getExpire(stateKey(id),TimeUnit.MILLISECONDS)).isLessThanOrEqualTo(ttl);
        var changedCategory=emptyOutput();changedCategory.put("category",Map.of("value","平板","quote","分类改为平板"));
        var blocked=merge(id,cookie,current,"分类改为平板",changedCategory);
        assertThat(blocked.path("reason").asText()).isEqualTo("MERGED_CATALOG_REVIEW_REQUIRED");assertThat(blocked.hasNonNull("proposalToken")).isFalse();
        var removal=merge(id,cookie,current,"取消预算上限",emptyOutput());assertThat(removal.path("outcome").asText()).isEqualTo("REVIEW_REQUIRED");assertThat(removal.path("proposedSlots").hasNonNull("budgetMax")).isFalse();
        assertThat(data(call("blocked-merges-preserve-state","GET",state(id),null,cookie,null,null,200))).isEqualTo(current);
        before=CALLS.get();call("stale-merge-before-model","POST",path(id),null,cookie,Map.of("expectedRevision",initialRevision,"message","场景通勤","updateMode","MERGE"),ORIGIN,409);assertThat(CALLS.get()).isEqualTo(before);

        var pending=merge(id,cookie,current,"预算上限改为220元",budgetOutput(null,220,"预算上限改为220元"));
        jdbc.update("UPDATE mall_attribute SET status='DISABLED' WHERE id=929110");
        call("merged-catalog-changed-before-confirm","POST",path(id)+"/confirm",null,cookie,confirm(pending,true),ORIGIN,409);
        assertThat(data(call("catalog-rejection-preserves-merge-base","GET",state(id),null,cookie,null,null,200))).isEqualTo(current);
        jdbc.update("UPDATE mall_attribute SET status='ENABLED' WHERE id=929110");

        INPUT.set("预算上限改为250元");OUTPUT.set(JSON.writeValueAsString(budgetOutput(null,250,"预算上限改为250元")));
        ENTERED=new CountDownLatch(1);RELEASE=new CountDownLatch(1);BLOCK.set(true);var executor=Executors.newSingleThreadExecutor();final var captured=current;
        try{
            var delayed=executor.submit(()->call("concurrent-merge-cannot-overwrite","POST",path(id),null,cookie,Map.of("expectedRevision",captured.path("revision").asText(),"message",INPUT.get(),"updateMode","MERGE"),ORIGIN,409));
            assertThat(ENTERED.await(3,TimeUnit.SECONDS)).isTrue();
            var direct=JSON.convertValue(current.path("guideSlots"),new com.fasterxml.jackson.core.type.TypeReference<Map<String,Object>>(){});direct.put("budgetMax",210);
            current=data(call("direct-edit-not-held-by-merge-model","PUT",state(id),null,cookie,Map.of("expectedRevision",current.path("revision").asText(),"guideSlots",direct),ORIGIN,200));
            RELEASE.countDown();delayed.get();
        }finally{RELEASE.countDown();BLOCK.set(false);executor.shutdownNow();}
        assertThat(data(call("concurrent-edit-survives","GET",state(id),null,cookie,null,null,200)).path("guideSlots").path("budgetMax").decimalValue()).isEqualByComparingTo("210");

        INPUT.set("预算上限230元");OUTPUT.set(JSON.writeValueAsString(budgetOutput(null,230,"预算上限230元")));
        var legacy=data(call("default-replace-is-compatible","POST",path(id),null,cookie,Map.of("expectedRevision",current.path("revision").asText(),"message",INPUT.get()),ORIGIN,200));
        assertThat(legacy.path("updateMode").asText()).isEqualTo("REPLACE");assertThat(legacy.path("proposedSlots").hasNonNull("categoryId")).isFalse();assertThat(legacy.path("proposedSlots").path("specs").size()).isZero();assertThat(legacy.path("proposedSlots").path("onlyInStock").asBoolean()).isFalse();
        var replaced=data(call("legacy-replace-confirmed","POST",path(id)+"/confirm",null,cookie,confirm(legacy,true),ORIGIN,200));assertThat(replaced.path("guideRound").asInt()).isZero();
        INPUT.set(MESSAGE);OUTPUT.set(VALID);
    }
    Map<String,Object> explicitEditingJourney(String other,String admin)throws Exception{
        int before=CALLS.get();var user=guest("explicit-edits-guest");String id=user.get(0),cookie=user.get(1);
        var seed=Map.of("categoryId","929101","budgetMin",80,"budgetMax",120,"scenario","通勤","specs",Map.of("color","黑色"),"excludeBrands",List.of("品牌A","品牌B"),"onlyInStock",true);
        var current=data(call("explicit-edit-seed","PUT",state(id),null,cookie,Map.of("guideSlots",seed),ORIGIN,200));
        jdbc.update("UPDATE ai_prompt_template SET status='DISABLED' WHERE id=928003");
        try{
            var input=Map.of("message","清空预算","expectedRevision",current.path("revision").asText(),"updateMode","MERGE");
            call("explicit-edit-origin-required","POST",path(id),null,cookie,input,null,403);
            call("explicit-edit-other-user","POST",path(id),other,null,input,null,404);call("explicit-edit-admin-not-owner","POST",path(id),admin,null,input,null,404);
            var forged=new LinkedHashMap<String,Object>(input);forged.put("proposalSource","EXPLICIT_SLOT_EDIT");call("client-cannot-select-provenance","POST",path(id),null,cookie,forged,ORIGIN,400);
            var preview=edit(id,cookie,current,"取消预算上限，清空场景，不限库存");
            assertThat(preview.path("proposedSlots").path("budgetMin").decimalValue()).isEqualByComparingTo("80");assertThat(preview.path("proposedSlots").hasNonNull("budgetMax")).isFalse();
            assertThat(preview.path("proposedSlots").hasNonNull("scenario")).isFalse();assertThat(preview.path("proposedSlots").path("onlyInStock").asBoolean()).isFalse();
            assertThat(data(call("explicit-preview-not-applied","GET",state(id),null,cookie,null,null,200))).isEqualTo(current);
            var cached=JSON.readTree(redis.opsForValue().get(proposalKey(id)));assertThat(cached.path("proposalSource").asText()).isEqualTo("EXPLICIT_SLOT_EDIT");assertThat(cached.hasNonNull("promptVersionId")).isFalse();
            call("explicit-false-confirmation","POST",path(id)+"/confirm",null,cookie,confirm(preview,false),ORIGIN,400);
            current=confirmedMerge(id,cookie,preview);assertThat(data(call("explicit-idempotent-confirm","POST",path(id)+"/confirm",null,cookie,confirm(preview,true),ORIGIN,200))).isEqualTo(current);
            cached=JSON.readTree(redis.opsForValue().get(proposalKey(id)));assertThat(cached.path("proposalSource").asText()).isEqualTo("EXPLICIT_SLOT_EDIT");assertThat(cached.path("appliedState").isObject()).isTrue();
            long ttl=redis.getExpire(stateKey(id),TimeUnit.MILLISECONDS);
            for(String message:List.of("清空场景","不要清空预算","清空预算，场景改为运动","仅看有货，不限库存")){
                var result=edit(id,cookie,current,message);assertThat(result.hasNonNull("proposalToken")).isFalse();
            }
            assertThat(redis.getExpire(stateKey(id),TimeUnit.MILLISECONDS)).isLessThanOrEqualTo(ttl);
            assertThat(data(call("invalid-edits-preserve-state","GET",state(id),null,cookie,null,null,200))).isEqualTo(current);
            preview=edit(id,cookie,current,"删除规格「颜色」，取消排除品牌「品牌A」");current=confirmedMerge(id,cookie,preview);
            assertThat(current.path("guideSlots").path("specs").size()).isZero();assertThat(current.path("guideSlots").path("excludeBrands")).isEqualTo(JSON.valueToTree(List.of("品牌B")));
            current=confirmedMerge(id,cookie,edit(id,cookie,current,"仅看有货"));assertThat(current.path("guideSlots").path("onlyInStock").asBoolean()).isTrue();
            current=data(call("restore-spec-before-ambiguity","PUT",state(id),null,cookie,Map.of("expectedRevision",current.path("revision").asText(),"guideSlots",seed),ORIGIN,200));
            jdbc.update("INSERT INTO mall_attribute(id,attribute_code,name,value_type,option_json) VALUES (929111,'shade','color','OPTION',JSON_ARRAY('黑色'))");
            jdbc.update("INSERT INTO mall_category_attribute(category_id,attribute_id,sku_flag) VALUES (929101,929111,1)");
            assertThat(edit(id,cookie,current,"删除规格「color」").path("reason").asText()).isEqualTo("AMBIGUOUS_SPEC");
            current=confirmedMerge(id,cookie,edit(id,cookie,current,"删除规格代码「color」"));assertThat(current.path("guideSlots").path("specs").size()).isZero();
            jdbc.update("UPDATE mall_attribute SET status='DISABLED' WHERE id=929111");
            current=data(call("restore-spec-before-disable","PUT",state(id),null,cookie,Map.of("expectedRevision",current.path("revision").asText(),"guideSlots",seed),ORIGIN,200));
            jdbc.update("UPDATE mall_attribute SET status='DISABLED' WHERE id=929110");
            assertThat(edit(id,cookie,current,"删除规格「颜色」").path("reason").asText()).isEqualTo("UNKNOWN_SPEC");
            current=confirmedMerge(id,cookie,edit(id,cookie,current,"删除规格代码「color」"));
            jdbc.update("UPDATE mall_attribute SET status='ENABLED' WHERE id=929110");
            current=data(call("restore-spec-before-clear-category","PUT",state(id),null,cookie,Map.of("expectedRevision",current.path("revision").asText(),"guideSlots",seed),ORIGIN,200));
            assertThat(edit(id,cookie,current,"清空分类").path("reason").asText()).isEqualTo("MERGED_CATALOG_REVIEW_REQUIRED");
            current=confirmedMerge(id,cookie,edit(id,cookie,current,"清空分类，清空规格"));assertThat(current.path("guideSlots").hasNonNull("categoryId")).isFalse();
            current=confirmedMerge(id,cookie,edit(id,cookie,current,"清空全部偏好"));
            assertThat(current.path("guideSlots").path("specs").size()).isZero();assertThat(current.path("guideSlots").path("excludeBrands").size()).isZero();assertThat(current.path("guideSlots").path("onlyInStock").asBoolean()).isFalse();
            assertThat(edit(id,cookie,current,"清空全部偏好").path("reason").asText()).isEqualTo("NO_SLOT_CHANGES");
            preview=edit(id,cookie,current,"仅看有货");
            call("reset-invalidates-explicit-proposal","POST",state(id)+"/reset",null,cookie,Map.of("expectedRevision",current.path("revision").asText()),ORIGIN,200);
            call("explicit-confirm-after-reset","POST",path(id)+"/confirm",null,cookie,confirm(preview,true),ORIGIN,409);
            assertThat(CALLS.get()).isEqualTo(before);
            return Map.of("additionalChatCalls",0,"worksWithPromptDisabled",true,"previewDoesNotApply",true,"explicitCodeRepairsDisabledAxis",true,"ambiguousNameRejected",true,"roundPreserved",true,"clearAllConfirmed",true,"resetInvalidatesToken",true);
        }finally{jdbc.update("UPDATE ai_prompt_template SET status='ENABLED' WHERE id=928003");jdbc.update("UPDATE mall_attribute SET status='ENABLED' WHERE id=929110");}
    }
    JsonNode edit(String id,String cookie,JsonNode current,String message)throws Exception{
        var result=data(call("explicit-edit-preview","POST",path(id),null,cookie,Map.of("message",message,"expectedRevision",current.path("revision").asText(),"updateMode","MERGE"),ORIGIN,200));
        assertThat(result.path("proposalSource").asText()).isEqualTo("EXPLICIT_SLOT_EDIT");assertThat(result.hasNonNull("promptVersionId")).isFalse();assertThat(result.hasNonNull("promptVersion")).isFalse();return result;
    }
    LinkedHashMap<String,Object> emptyOutput(){var m=new LinkedHashMap<String,Object>();m.put("category",null);m.put("budget",null);m.put("scenario",null);m.put("specs",List.of());m.put("excludeBrands",List.of());return m;}
    Map<String,Object> budgetOutput(Object min,Object max,String quote){var m=emptyOutput();var b=new LinkedHashMap<String,Object>();b.put("min",min);b.put("max",max);b.put("quote",quote);m.put("budget",b);return m;}
    JsonNode merge(String id,String cookie,JsonNode current,String message,Map<String,Object> output)throws Exception{
        INPUT.set(message);OUTPUT.set(JSON.writeValueAsString(output));
        return data(call("merge-preview","POST",path(id),null,cookie,Map.of("expectedRevision",current.path("revision").asText(),"message",message,"updateMode","MERGE"),ORIGIN,200));
    }
    JsonNode confirmedMerge(String id,String cookie,JsonNode preview)throws Exception{
        var result=data(call("explicit-merge-confirm","POST",path(id)+"/confirm",null,cookie,confirm(preview,true),ORIGIN,200));assertThat(result.path("guideRound").asInt()).isZero();return result;
    }
    Map<String,Object> preview(String revision){var body=new LinkedHashMap<String,Object>();body.put("message",MESSAGE);body.put("expectedRevision",revision);return body;}
    Map<String,Object> confirm(JsonNode preview,boolean yes){var body=new LinkedHashMap<String,Object>();body.put("proposalToken",preview.path("proposalToken").asText());body.put("expectedRevision",base(preview));body.put("confirmed",yes);return body;}
    String base(JsonNode preview){return preview.path("expectedRevision").asText();}
    String path(String id){return "/assistant/sessions/"+id+"/guide-proposals";}
    String state(String id){return "/assistant/sessions/"+id+"/guide-state";}
    String stateKey(String no){long id=jdbc.queryForObject("SELECT id FROM ai_chat_session WHERE session_no=?",Long.class,no);var keys=redis.keys("smart-mall:rag:guide:v1:"+id+":*");assertThat(keys).hasSize(1);return keys.iterator().next();}
    String proposalKey(String no){return stateKey(no).replace(":guide:v1:",":guide-proposal:v1:");}
    String login(int n)throws Exception{return data(call("login-"+n,"POST","/auth/login",null,null,Map.of("account","guide_confirm_"+n,"password",PASSWORD),null,200)).path("accessToken").asText();}
    List<String> guest(String name)throws Exception{var r=call(name,"POST","/assistant/sessions",null,null,Map.of(),null,201);return List.of(data(r).path("sessionId").asText(),r.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0]);}
    JsonNode data(HttpResponse<String> r)throws Exception{return JSON.readTree(r.body()).path("data");}
    HttpResponse<String> call(String name,String method,String path,String token,String cookie,Object body,String origin,int status)throws Exception{
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(10));
        if(token!=null)request.header("Authorization","Bearer "+token);if(cookie!=null)request.header("Cookie",cookie);if(origin!=null)request.header("Origin",origin);
        if(body!=null)request.header("Content-Type","application/json");
        var response=http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        if(status==200 && (path.contains("guide-proposals") || path.contains("guide-state")))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        assertThat(response.body()).doesNotContain("jdbc:","synthetic-test","Hikari");return response;
    }
    static HttpServer model(){try{
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/v1/chat/completions",exchange->{
            CALLS.incrementAndGet();
            try(exchange){
                var request=JSON.readTree(exchange.getRequestBody().readAllBytes());var messages=request.path("messages");
                var userContent=JSON.readTree(messages.get(1).path("content").asText());
                boolean valid=messages.size()==2 && messages.get(0).path("role").asText().equals("system")
                        && messages.get(1).path("role").asText().equals("user")
                        && userContent.size()==1 && userContent.path("message").asText().equals(INPUT.get());
                if(!valid)REQUESTS_VALID.set(false);
                if(BLOCK.get()){ENTERED.countDown();if(!RELEASE.await(1500,TimeUnit.MILLISECONDS))throw new IllegalStateException("Synthetic model race was not released.");}
                int status=200;
                Object response=Map.of("choices",List.of(Map.of("index",0,"message",Map.of("role","assistant","content",OUTPUT.get()),"finish_reason","stop")));
                byte[] bytes=JSON.writeValueAsBytes(response);exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);
            }catch(InterruptedException ex){Thread.currentThread().interrupt();}catch(java.io.IOException ex){throw new java.io.UncheckedIOException(ex);}
        });server.setExecutor(THREADS);server.start();return server;
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
}
