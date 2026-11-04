package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.rag.application.*;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.*;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Internal application boundary with real MySQL/Redis and actual SQL/Lua failures; no chat/provider calls. */
@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","spring.data.redis.timeout=500ms",
        "smart-mall.rag.recovery.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.search.product-worker.enabled=false","smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false","smart-mall.infrastructure.minio.enabled=false",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class GuideTurnCommitIT {
    static final ObjectMapper JSON=new ObjectMapper();
    static final ConversationOwner OWNER=new ConversationOwner(931001L,null);
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("smart_mall_guide_turn_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired GuideTurnCommitService turns;
    @Autowired GuideTurnTransactionService transactions;
    @Autowired GuideStateService states;
    @Autowired RagConversationService conversations;
    @Autowired RagConversationRepository messages;
    static final List<Map<String,Object>> observations=new ArrayList<>();
    static boolean initialized;

    @BeforeEach void fixtures(){
        if (initialized) return;
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (931001,'guide_turn_owner','unused','Synthetic owner','ACTIVE'),(931002,'guide_turn_other','unused','Synthetic other','ACTIVE')");
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 931001,id FROM sys_role WHERE role_code='CUSTOMER'");
        jdbc.execute("CREATE TABLE guide_turn_fault (id INT PRIMARY KEY,block_insert BOOLEAN NOT NULL,block_update BOOLEAN NOT NULL)");
        jdbc.update("INSERT INTO guide_turn_fault VALUES (1,0,0)");
        jdbc.execute("""
                CREATE TRIGGER guide_turn_insert_fault BEFORE INSERT ON ai_guide_turn_commit FOR EACH ROW
                BEGIN IF (SELECT block_insert FROM guide_turn_fault WHERE id=1)=1 THEN
                  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic admission failure'; END IF; END
                """);
        jdbc.execute("""
                CREATE TRIGGER guide_turn_update_fault BEFORE UPDATE ON ai_guide_turn_commit FOR EACH ROW
                BEGIN IF (SELECT block_update FROM guide_turn_fault WHERE id=1)=1 THEN
                  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic projection acknowledgement failure'; END IF; END
                """);
        initialized=true;
    }
    @AfterEach void resetFaults(){
        jdbc.update("UPDATE guide_turn_fault SET block_insert=0,block_update=0 WHERE id=1");
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }
    @BeforeEach void actor(){
        org.springframework.security.core.context.SecurityContextHolder.setStrategyName(
                org.springframework.security.core.context.SecurityContextHolder.MODE_INHERITABLETHREADLOCAL);
        var jwt=org.springframework.security.oauth2.jwt.Jwt.withTokenValue("synthetic-guide-turn")
                .header("alg","none").subject("931001")
                .issuedAt(java.time.Instant.parse("2026-11-02T00:00:00Z"))
                .expiresAt(java.time.Instant.parse("2026-11-03T00:00:00Z")).build();
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(jwt,List.of()));
    }

    @Test @Timeout(60)
    void sameRequestIsIdempotentAndSnapshotsSurviveAllAssistantTransitions()throws Exception{
        var fixture=session(OWNER);String id=UUID.randomUUID().toString();
        var executor=Executors.newFixedThreadPool(2);
        GuideTurnCommit commit;
        try {
            var a=executor.submit(()->turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic first turn"));
            var b=executor.submit(()->turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic first turn"));
            commit=a.get();assertThat(b.get()).isEqualTo(commit);
        }finally{executor.shutdownNow();}
        assertThat(commit.projectionStatus()).isEqualTo(GuideTurnCommit.ProjectionStatus.APPLIED);
        assertThat(count(fixture.no())).isEqualTo(2);
        assertThat(states.read(fixture.no(),OWNER).guideRound()).isEqualTo(1);
        code(()->turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Different input"),ErrorCode.STATE_CONFLICT);
        conversations.transitionAssistantMessage(commit.assistantMessageNo(),ChatMessageStatus.PENDING,ChatMessageStatus.STREAMING,"",0,null);
        conversations.transitionAssistantMessage(commit.assistantMessageNo(),ChatMessageStatus.STREAMING,ChatMessageStatus.COMPLETED,"Synthetic answer",1,"{\"worker\":\"complete\",\"guideRound\":999}");
        snapshot(commit.userMessageNo(),1,id);snapshot(commit.assistantMessageNo(),1,id);
        String revision=states.read(fixture.no(),OWNER).revision();
        for(int round=2;round<=5;round++){
            var next=turns.commit(fixture.no(),OWNER,UUID.randomUUID().toString(),revision,"Synthetic bounded turn "+round);
            snapshot(next.assistantMessageNo(),round,next.requestId());revision=next.snapshot().revision();
            if(round==2) conversations.transitionAssistantMessage(next.assistantMessageNo(),ChatMessageStatus.PENDING,ChatMessageStatus.FAILED,"Synthetic failure",0,"{\"code\":\"SYNTHETIC\"}");
        }
        String limit=revision;
        code(()->turns.commit(fixture.no(),OWNER,UUID.randomUUID().toString(),limit,"Sixth turn"),ErrorCode.STATE_CONFLICT);
        assertThat(count(fixture.no())).isEqualTo(10);
        // The existing stale-message recovery path must preserve the same immutable fields too.
        var stale=jdbc.queryForObject("SELECT assistant_message_no FROM ai_guide_turn_commit WHERE session_id=? AND JSON_EXTRACT(snapshot_json,'$.guideRound')=3",String.class,fixture.id());
        jdbc.update("UPDATE ai_chat_message SET created_at=UTC_TIMESTAMP(3)-INTERVAL 1 HOUR WHERE message_no=?",stale);
        assertThat(messages.failStaleAssistantMessages(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(30),50,"Recovered",new byte[32],"{\"code\":\"RECOVERED\"}")).isEqualTo(1);
        snapshot(stale,3,jdbc.queryForObject("SELECT request_id FROM ai_guide_turn_commit WHERE assistant_message_no=?",String.class,stale));
        observations.add(Map.of("case","same request concurrent replay, immutable snapshots and five-round cap","messages",10,"round",5));
    }

    @Test @Timeout(60)
    void sqlAdmissionFailureRollsBackBothMessagesBeforeAnyRedisAdvance(){
        var fixture=session(OWNER);String id=UUID.randomUUID().toString();
        jdbc.update("UPDATE guide_turn_fault SET block_insert=1 WHERE id=1");
        assertThatThrownBy(()->turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic rollback")).isInstanceOf(DataAccessException.class);
        assertThat(count(fixture.no())).isZero();assertThat(states.read(fixture.no(),OWNER)).isEqualTo(fixture.state());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_guide_turn_commit WHERE session_id=?",Integer.class,fixture.id())).isZero();
        jdbc.update("UPDATE guide_turn_fault SET block_insert=0 WHERE id=1");
        var retried=turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic rollback");
        assertThat(retried.snapshot().guideRound()).isEqualTo(1);assertThat(count(fixture.no())).isEqualTo(2);
        observations.add(Map.of("case","SQL trigger fault after two inserts rolls back SQL and leaves Redis unchanged; exact retry succeeds","retryMessages",2));
    }

    @Test @Timeout(60)
    void lostSqlAcknowledgementAfterRedisWriteReconcilesWithoutIncrementOrTtlRenewal(){
        var fixture=session(OWNER);String id=UUID.randomUUID().toString();
        var prepared=transactions.prepare(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic acknowledgement");
        assertThat(prepared.projectionStatus()).isEqualTo(GuideTurnCommit.ProjectionStatus.PENDING);
        assertThat(statesRaw(fixture.id()).guideRound()).isZero();assertThat(count(fixture.no())).isEqualTo(2);
        jdbc.update("UPDATE guide_turn_fault SET block_update=1 WHERE id=1");
        assertThatThrownBy(()->transactions.project(fixture.no(),OWNER,id)).isInstanceOf(DataAccessException.class);
        assertThat(statesRaw(fixture.id()).guideRound()).isEqualTo(1);assertThat(status(prepared.id())).isEqualTo("PENDING");
        long ttl=redis.getExpire(key(fixture.id()),TimeUnit.MILLISECONDS);
        // Reordering JSON fields and decimal representation simulates another process/serializer; do not compare raw bytes.
        String raw=redis.opsForValue().get(key(fixture.id()));
        try {
            var node=JSON.readTree(raw);var reordered=JSON.createObjectNode();
            reordered.set("initialized",node.path("initialized"));reordered.set("guideSlots",node.path("guideSlots"));
            reordered.set("guideRound",node.path("guideRound"));reordered.set("revision",node.path("revision"));
            redis.opsForValue().set(key(fixture.id()),JSON.writeValueAsString(reordered),Duration.ofMillis(ttl));
        }catch(Exception ex){throw new AssertionError(ex);}
        jdbc.update("UPDATE guide_turn_fault SET block_update=0 WHERE id=1");
        var recovered=turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic acknowledgement");
        assertThat(recovered.id()).isEqualTo(prepared.id());assertThat(recovered.projectionStatus()).isEqualTo(GuideTurnCommit.ProjectionStatus.APPLIED);
        assertThat(states.read(fixture.no(),OWNER).guideRound()).isEqualTo(1);assertThat(count(fixture.no())).isEqualTo(2);
        assertThat(redis.getExpire(key(fixture.id()),TimeUnit.MILLISECONDS)).isLessThanOrEqualTo(ttl);
        observations.add(Map.of("case","Redis written before SQL acknowledgement fault; durable replay applies once without TTL renewal","messages",2,"round",1));
    }

    @Test @Timeout(60)
    void durablePendingAdmissionRecoversAfterRedisOutageBeforeAnyStateEdit(){
        var fixture=session(OWNER);String id=UUID.randomUUID().toString();
        var prepared=transactions.prepare(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic Redis outage");
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try {code(()->transactions.project(fixture.no(),OWNER,id),ErrorCode.DEPENDENCY_UNAVAILABLE);}
        finally{docker.unpauseContainerCmd(REDIS.getContainerId()).exec();}
        assertThat(status(prepared.id())).isEqualTo("PENDING");assertThat(count(fixture.no())).isEqualTo(2);
        // Reset must reconcile first; the old revision cannot silently erase a committed admission.
        code(()->states.reset(fixture.no(),OWNER,fixture.state().revision()),ErrorCode.STATE_CONFLICT);
        var current=states.read(fixture.no(),OWNER);assertThat(current.guideRound()).isEqualTo(1);
        var reset=states.reset(fixture.no(),OWNER,current.revision());assertThat(reset.guideRound()).isZero();
        var replay=turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic Redis outage");
        assertThat(replay.id()).isEqualTo(prepared.id());assertThat(states.read(fixture.no(),OWNER)).isEqualTo(reset);
        assertThat(count(fixture.no())).isEqualTo(2);
        observations.add(Map.of("case","paused Redis fails closed; state read/reset reconcile; historical retry cannot restore state after reset","messages",2));
    }

    @Test @Timeout(60)
    void expiredStateOrIntentIsSupersededWithoutResurrection()throws Exception{
        var fixture=session(OWNER);String id=UUID.randomUUID().toString();
        var prepared=transactions.prepare(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic expiry");
        redis.expire(key(fixture.id()),Duration.ofMillis(100));Thread.sleep(200);
        assertThat(states.read(fixture.no(),OWNER)).isEqualTo(GuideStateSnapshot.missing());
        assertThat(status(prepared.id())).isEqualTo("SUPERSEDED");
        var replay=turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic expiry");
        assertThat(replay.projectionStatus()).isEqualTo(GuideTurnCommit.ProjectionStatus.SUPERSEDED);
        assertThat(states.read(fixture.no(),OWNER)).isEqualTo(GuideStateSnapshot.missing());
        var other=session(OWNER);String otherId=UUID.randomUUID().toString();
        var expired=transactions.prepare(other.no(),OWNER,otherId,other.state().revision(),"Synthetic intent deadline");
        jdbc.update("UPDATE ai_guide_turn_commit SET expires_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE id=?",expired.id());
        assertThat(states.read(other.no(),OWNER)).isEqualTo(other.state());assertThat(status(expired.id())).isEqualTo("SUPERSEDED");
        observations.add(Map.of("case","expired Redis state and expired intent both superseded without rewriting cache","resurrected",false));
    }

    @Test @Timeout(60)
    void currentOwnershipAndConcurrentRevisionFenceAdmission()throws Exception{
        var fixture=session(OWNER);var other=new ConversationOwner(931002L,null);
        code(()->turns.commit(fixture.no(),other,UUID.randomUUID().toString(),fixture.state().revision(),"Other owner"),ErrorCode.ACCESS_DENIED);
        var executor=Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> attempt=()->{try {turns.commit(fixture.no(),OWNER,UUID.randomUUID().toString(),fixture.state().revision(),"Synthetic race");return true;}
                catch(ApiException ex){assertThat(ex.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT);return false;}};
            var one=executor.submit(attempt);var two=executor.submit(attempt);
            assertThat(List.of(one.get(),two.get())).containsExactlyInAnyOrder(true,false);
        }finally{executor.shutdownNow();}
        assertThat(count(fixture.no())).isEqualTo(2);
        var guest=new ConversationOwner(null,new byte[32]);var owned=session(guest);String id=UUID.randomUUID().toString();
        var pending=transactions.prepare(owned.no(),guest,id,owned.state().revision(),"Synthetic guest before claim");
        conversations.claimSession(owned.no(),guest,OWNER);
        code(()->transactions.project(owned.no(),guest,id),ErrorCode.RESOURCE_NOT_FOUND);
        code(()->transactions.project(owned.no(),OWNER,id),ErrorCode.RESOURCE_NOT_FOUND);
        assertThat(states.read(owned.no(),OWNER)).isEqualTo(GuideStateSnapshot.missing());assertThat(status(pending.id())).isEqualTo("PENDING");
        observations.add(Map.of("case","concurrent different requests admit one; guest claim does not transfer pending intent or state","raceMessages",2));
    }

    private Fixture session(ConversationOwner owner){
        var session=conversations.createSession(owner,null,"Synthetic guide turn");
        var state=states.replaceSlots(session.sessionNo(),owner,null,new GuideSlots("7",new BigDecimal("50.00"),new BigDecimal("120.00"),"commute",Map.of("color","black","size","small"),List.of("Excluded"),true));
        return new Fixture(session.id(),session.sessionNo(),state);
    }
    private int count(String sessionNo){return jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no=?",Integer.class,sessionNo);}
    private String status(long id){return jdbc.queryForObject("SELECT projection_status FROM ai_guide_turn_commit WHERE id=?",String.class,id);}
    private String key(long sessionId){return "smart-mall:rag:guide:v1:"+sessionId+":"+HexFormat.of().formatHex(GuideTurnCommit.ownerHash(OWNER));}
    private GuideStateSnapshot statesRaw(long sessionId){try{return JSON.readValue(redis.opsForValue().get(key(sessionId)),GuideStateSnapshot.class);}catch(Exception ex){throw new AssertionError(ex);}}
    private void snapshot(String messageNo,int round,String requestId)throws Exception{
        var metadata=JSON.readTree(jdbc.queryForObject("SELECT metadata_json FROM ai_chat_message WHERE message_no=?",String.class,messageNo));
        assertThat(metadata.path("guideRound").asInt()).isEqualTo(round);assertThat(metadata.path("guideTurnId").asText()).isEqualTo(requestId);
        assertThat(metadata.path("guideRevision").asText()).matches("[0-9a-f-]{36}");
        assertThat(metadata.path("guideSlots").path("specs").path("color").asText()).isEqualTo("black");
    }
    private void code(Runnable action,ErrorCode code){assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,ex->assertThat(ex.errorCode()).isEqualTo(code));}
    @AfterAll static void evidence()throws Exception{
        Path output=Path.of("target/gates/guide-turn-commit.json");Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("scope","Internal SQL message admission, immutable guide snapshot and post-commit Redis projection; synthetic MySQL/Redis only",
                "limitations","No public guide chat admission, generation, answer completion, candidate search, HTTP idempotency or background projection scheduler; rounds count admitted user turns including failed/cancelled work",
                "observations",observations));
    }
    record Fixture(long id,String no,GuideStateSnapshot state){}
}
