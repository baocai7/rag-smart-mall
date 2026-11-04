package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.example.smartmall.search.domain.ProductIndexDocument;
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
import com.example.smartmall.search.domain.KnowledgeIndexSnapshot;
import com.example.smartmall.search.infrastructure.*;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.*;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.*;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** No business mocks: HTTP owner/slots/SQL messages, real ES/IK and production local synthetic Chat/Embedding clients. */
@Testcontainers
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        // This long business journey shares one synthetic peer; quota behavior has its own HTTP/Redis gate.
        "smart-mall.rag.request-rate.guest-requests-per-hour=1000","smart-mall.rag.request-rate.user-requests-per-hour=2000",
        "spring.main.banner-mode=off","logging.level.root=WARN","smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false","smart-mall.search.product-worker.enabled=false",
        "smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
        "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic","smart-mall.infrastructure.minio.secret-key=synthetic-secret",
        "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "smart-mall.deployment.elasticsearch-index-prefix=guide-shopping-http-it",
        "smart-mall.search.knowledge.embedding-dimensions=2","smart-mall.search.knowledge.analyzer=ik_smart",
        "smart-mall.search.product.embedding-dimensions=2","smart-mall.search.product.analyzer=ik_smart",
        "smart-mall.embedding.dimensions=2","smart-mall.embedding.model-name=synthetic-embedding",
        "smart-mall.embedding.api-key=synthetic-placeholder","smart-mall.embedding.max-retries=0",
        "smart-mall.chat.model-name=synthetic-chat","smart-mall.chat.api-key=synthetic-placeholder","smart-mall.chat.max-retries=0",
        "smart-mall.chat.request-timeout=5s","smart-mall.rag.stream.timeout=10s",
        "smart-mall.embedding.request-timeout=2s","spring.elasticsearch.socket-timeout=5s",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
class GuideShoppingJourneyHttpIT {
    static final ObjectMapper JSON=new ObjectMapper();static final String ORIGIN="http://localhost:5173";
    static final AtomicInteger EMBEDDING=new AtomicInteger(),CHAT=new AtomicInteger();
    static final AtomicReference<String> MODE=new AtomicReference<>("SUCCESS");
    static final String EXTRACTION_PROMPT="Extract only explicit current-message guide slots.";
    static final AtomicInteger EXTRACTIONS=new AtomicInteger();static final AtomicBoolean EXTRACTION_REQUESTS_VALID=new AtomicBoolean(true);
    static final AtomicReference<String> EXTRACTION_MESSAGE=new AtomicReference<>(),EXTRACTION_OUTPUT=new AtomicReference<>();
    static volatile CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
    static final ExecutorService MODEL_THREADS=Executors.newCachedThreadPool();static final HttpServer MODEL=model();
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withCommand("--log-bin-trust-function-creators=1").withDatabaseName("smart_mall_guide_shopping_it").withUsername("test").withPassword("synthetic-test");
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik")
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false").withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m")
            .withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));
        r.add("smart-mall.embedding.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");r.add("smart-mall.chat.base-url",()->"http://127.0.0.1:"+MODEL.getAddress().getPort()+"/v1");
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    @LocalServerPort int port;@Autowired JdbcTemplate jdbc;@Autowired ElasticsearchClient es;@Autowired ProductSearchIndexProvisioner indexes;@Autowired KnowledgeSearchIndexProvisioner knowledgeIndexes;
    final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();final List<Map<String,Object>> observations=Collections.synchronizedList(new ArrayList<>());
    @AfterAll static void closeModel(){release.countDown();MODEL.stop(0);MODEL_THREADS.shutdownNow();}

    @Test @Timeout(180)
    void confirmedPreferencesNarrowRealCandidatesAndQuestionsStopAtTheRoundLimit()throws Exception{
        fixtures();var contract=indexes.provision();var writer=new ElasticsearchProductIndexStore(es);
        for(int n=1;n<=25;n++)writer.upsert(contract,document(n));indexes.switchReadAlias(null);
        var s=session();slots(s,Map.of());
        var first=turn(s);var p=plan(first);assertThat(p.path("outcome").asText()).isEqualTo("CLARIFY");assertThat(p.path("questions").size()).isBetween(1,2);
        assertThat(p.path("queryPerformed").asBoolean()).isFalse();assertThat(EMBEDDING.get()).isZero();assertThat(CHAT.get()).isEqualTo(1);
        slots(s,Map.of("categoryId","933001"));
        p=plan(turn(s));assertThat(p.path("candidateCount").asInt()).isEqualTo(25);assertThat(p.path("outcome").asText()).isEqualTo("CLARIFY");
        slots(s,narrow(false,"black"));p=plan(turn(s,"预算80到120元，通勤"));assertThat(p.path("candidateCount").asInt()).isGreaterThan(20);assertThat(p.path("reason").asText()).isEqualTo("NEEDS_NARROWING");
        knowledgeFixtures();slots(s,narrow(true,"black"));var ready=turn(s);p=plan(ready);
        assertThat(p.path("outcome").asText()).isEqualTo("CANDIDATES");assertThat(p.path("candidateCount").asInt()).isEqualTo(3);
        assertThat(p.path("products").size()).isEqualTo(3);assertThat(p.path("questions").size()).isZero();assertThat(p.path("indexStale").asBoolean()).isTrue();
        for(int n=0;n<3;n++){
            var card=p.path("products").get(n);long product=933101+n;
            assertThat(card.path("product").path("id").asText()).isEqualTo(Long.toString(product));
            assertThat(card.path("product").path("defaultSkuId").asText()).isEqualTo(Long.toString(product*10+2));
            assertThat(card.path("matchingPrice").decimalValue()).isEqualByComparingTo("100");
        }
        assertThat(p.path("products").get(0).path("recommendation").path("reason").asText()).isEqualTo("EXACT_PRODUCT_QUOTE");
        assertThat(p.path("products").get(0).path("recommendation").path("quote").asText()).isEqualTo("Synthetic guide headphones 适合commute，采用柔软头梁。");
        assertThat(p.path("assessment").path("scenarioMatches").get(0).path("state").asText()).isEqualTo("AVAILABLE");
        assertThat(p.path("products").get(1).path("recommendation").path("reason").asText()).isEqualTo("NO_PRODUCT_EVIDENCE");
        assertThat(p.path("products").get(2).path("recommendation").path("reason").asText()).isEqualTo("INVALID_EVIDENCE");
        assertThat(events(ready)).containsExactly("accepted","status","retrieval","status","token","citation","done");
        assertThat(CHAT.get()).isEqualTo(3);assertThat(EMBEDDING.get()).isEqualTo(6);
        var replay=rawTurn(s,lastBody,200);assertThat(replay.body()).isEqualTo(ready.body());assertThat(CHAT.get()).isEqualTo(3);assertThat(EMBEDDING.get()).isEqualTo(6);
        slots(s,narrow(true,"green"));p=plan(turn(s));assertThat(p.path("outcome").asText()).isEqualTo("SEARCH_FALLBACK");assertThat(p.path("reason").asText()).isEqualTo("ROUND_LIMIT");assertThat(p.path("questions").size()).isZero();
        rawTurn(s,body(s),409);assertThat(CHAT.get()).isEqualTo(3);assertThat(EMBEDDING.get()).isEqualTo(7);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no=?",Integer.class,s.no())).isEqualTo(10);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT chunk_id FROM ai_message_citation",Long.class)).isEqualTo(933401);
        assertThat(jdbc.queryForObject("SELECT product_id FROM ai_message_citation",Long.class)).isEqualTo(933101);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE evidence_count=1",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message WHERE JSON_EXTRACT(metadata_json,'$.guidePlan.outcome')='CANDIDATES'",Integer.class)).isEqualTo(1);
        var generatedHistory=call("generated-plans-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200);
        var history=JSON.readTree(generatedHistory.body()).path("data").path("items");assertThat(history.size()).isEqualTo(10);
        for(int n=0;n<10;n++){
            assertThat(history.get(n).path("guidePlanState").asText()).isEqualTo(n%2==0?"NONE":"AVAILABLE");
            if(n%2==1){assertThat(history.get(n).path("guidePlanHistorical").asBoolean()).isTrue();assertThat(history.get(n).path("guidePlan").path("guideRound").asInt()).isEqualTo(n/2+1);}
        }
        assertThat(history.get(7).path("guidePlan").path("products").size()).isEqualTo(3);
        assertThat(generatedHistory.body()).contains("\"matchingPrice\":100.00").doesNotContain("guideSlots","metadata_json");
        assertThat(state(s).path("guideRound").asInt()).isEqualTo(5);assertThat(EMBEDDING.get()).isEqualTo(7);assertThat(CHAT.get()).isEqualTo(3);

        assertThat(history.get(7).path("citations").size()).isEqualTo(1);
        var atomic=session();slots(atomic,narrow(true,"black"));
        jdbc.execute("CREATE TRIGGER guide_citation_failure BEFORE INSERT ON ai_message_citation FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic guide citation failure'");
        HttpResponse<String> rolledBack;
        try{rolledBack=turn(atomic);}finally{jdbc.execute("DROP TRIGGER guide_citation_failure");}
        assertThat(events(rolledBack)).contains("error").doesNotContain("token","citation","done");
        String rolledBackMessage=rolledBack.headers().firstValue("X-Assistant-Message-Id").orElseThrow();
        assertThat(jdbc.queryForObject("SELECT status FROM ai_chat_message WHERE message_no=?",String.class,rolledBackMessage)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT JSON_EXTRACT(metadata_json,'$.guidePlan') IS NULL FROM ai_chat_message WHERE message_no=?",Boolean.class,rolledBackMessage)).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_trace WHERE assistant_message_id=(SELECT id FROM ai_chat_message WHERE message_no=?)",Integer.class,rolledBackMessage)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isEqualTo(1);
        jdbc.update("UPDATE ai_knowledge_source SET status='DISABLED' WHERE id=933201");
        int beforeHistoryEmbedding=EMBEDDING.get();
        var historicalAgain=JSON.readTree(call("disabled-source-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items");
        assertThat(historicalAgain.get(7).path("guidePlanState").asText()).isEqualTo("AVAILABLE");assertThat(EMBEDDING.get()).isEqualTo(beforeHistoryEmbedding);
        jdbc.update("UPDATE ai_chat_message SET metadata_json=JSON_SET(metadata_json,'$.guidePlan.products[0].recommendation.quote','Synthetic corrupted excerpt') WHERE message_no=?",ready.headers().firstValue("X-Assistant-Message-Id").orElseThrow());
        var corruptHistory=JSON.readTree(call("citation-mismatch-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items");
        assertThat(corruptHistory.get(7).path("guidePlanState").asText()).isEqualTo("UNAVAILABLE");assertThat(corruptHistory.get(7).path("citations").size()).isEqualTo(1);

        var fault=session();slots(fault,narrow(true,"black"));var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(ES.getContainerId()).exec();
        HttpResponse<String> failed;
        try{failed=turn(fault);assertThat(events(failed)).contains("error").doesNotContain("done");assertThat(failed.body()).contains("GUIDE_DEPENDENCY_UNAVAILABLE");}
        finally{docker.unpauseContainerCmd(ES.getContainerId()).exec();}
        int afterFailure=EMBEDDING.get();var errorReplay=rawTurn(fault,lastBody,200);assertThat(errorReplay.body()).isEqualTo(failed.body());assertThat(EMBEDDING.get()).isEqualTo(afterFailure);
        var recovered=plan(turn(fault));assertThat(recovered.path("candidateCount").asInt()).isEqualTo(3);
        assertThat(recovered.path("products").get(0).path("recommendation").path("reason").asText()).isEqualTo("NO_PRODUCT_EVIDENCE");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class)).isEqualTo(1);
        var bad=session();var partial=narrow(true,"black");partial.remove("scenario");slots(bad,partial);MODE.set("BAD");var invalid=plan(turn(bad,"headphones"));MODE.set("SUCCESS");
        assertThat(invalid.path("reason").asText()).isEqualTo("INVALID_OUTPUT");assertThat(invalid.path("questions").size()).isZero();
        var ordinary=invalid.path("ordinarySearch");assertThat(ordinary.path("state").asText()).isEqualTo("EXECUTED");
        assertThat(ordinary.path("candidateCount").asInt()).isEqualTo(3);assertThat(ordinary.path("countScope").asText()).isEqualTo("REVALIDATED_BM25_TOP_100_WINDOW");
        assertThat(ordinary.path("filtered").asBoolean()).isTrue();assertThat(ordinary.path("products").size()).isEqualTo(3);
        for(int n=0;n<3;n++){
            var product=ordinary.path("products").get(n);assertThat(product.path("product").path("id").asText()).isEqualTo(""+(933101+n));
            assertThat(product.path("product").path("defaultSkuId").asText()).isEqualTo(""+((933101+n)*10+2));
            assertThat(product.path("matchingPrice").decimalValue()).isEqualByComparingTo("100");assertThat(product.hasNonNull("recommendation")).isFalse();
        }
        int beforeFallbackEmbedding=EMBEDDING.get();
        var fallbackHistory=JSON.readTree(call("ordinary-search-history","GET","/assistant/sessions/"+bad.no()+"/messages?limit=100",bad.cookie(),null,200).body()).path("data").path("items");
        assertThat(fallbackHistory.get(1).path("guidePlanState").asText()).isEqualTo("AVAILABLE");assertThat(fallbackHistory.get(1).path("guidePlan").path("ordinarySearch").path("products").size()).isEqualTo(3);
        assertThat(EMBEDDING.get()).isEqualTo(beforeFallbackEmbedding);
        var missing=session();slots(missing,Map.of());int before=CHAT.get();jdbc.update("UPDATE ai_prompt_template SET status='DISABLED' WHERE template_code='GUIDE_FOLLOW_UP'");
        var noPrompt=plan(turn(missing,"headphones"));assertThat(noPrompt.path("reason").asText()).isEqualTo("PROMPT_UNAVAILABLE");
        assertThat(noPrompt.path("ordinarySearch").path("candidateCount").asInt()).isEqualTo(25);assertThat(noPrompt.path("ordinarySearch").path("products").size()).isEqualTo(10);
        assertThat(EMBEDDING.get()).isEqualTo(beforeFallbackEmbedding);assertThat(CHAT.get()).isEqualTo(before);jdbc.update("UPDATE ai_prompt_template SET status='ENABLED' WHERE template_code='GUIDE_FOLLOW_UP'");
        var corrupt=session();slots(corrupt,Map.of());jdbc.update("UPDATE ai_prompt_version SET content_hash=UNHEX(REPEAT('00',32)) WHERE id=933007");
        assertThat(plan(turn(corrupt)).path("reason").asText()).isEqualTo("PROMPT_UNAVAILABLE");assertThat(CHAT.get()).isEqualTo(before);
        jdbc.update("UPDATE ai_prompt_version SET content_hash=UNHEX(SHA2(content,256)) WHERE id=933007");
        var stale=session();slots(stale,narrow(true,"black"));int beforeEmbedding=EMBEDDING.get();jdbc.update("UPDATE mall_category SET status='DISABLED' WHERE id=933001");
        var invalidCatalog=turn(stale);assertThat(events(invalidCatalog)).contains("error").doesNotContain("done");assertThat(invalidCatalog.body()).contains("GUIDE_PREFERENCES_STALE");
        assertThat(EMBEDDING.get()).isEqualTo(beforeEmbedding);jdbc.update("UPDATE mall_category SET status='ENABLED' WHERE id=933001");
        var scoped=session();slots(scoped,narrow(true,"black"));var unsupported=new LinkedHashMap<String,Object>(body(scoped));unsupported.put("constraints","Unconfirmed client conditions");
        var unsupportedPlan=plan(rawTurn(scoped,unsupported,200));assertThat(unsupportedPlan.path("reason").asText()).isEqualTo("UNSUPPORTED_REQUEST_SCOPE");assertThat(unsupportedPlan.path("ordinarySearch").path("state").asText()).isEqualTo("NOT_EXECUTED");assertThat(EMBEDDING.get()).isEqualTo(beforeEmbedding);

        var fallbackFault=session();slots(fallbackFault,Map.of());MODE.set("BAD");docker.pauseContainerCmd(ES.getContainerId()).exec();
        try{
            var unavailable=plan(turn(fallbackFault,"headphones"));assertThat(unavailable.path("ordinarySearch").path("state").asText()).isEqualTo("UNAVAILABLE");
            assertThat(unavailable.path("ordinarySearch").path("reason").asText()).isEqualTo("DEPENDENCY_UNAVAILABLE");assertThat(unavailable.path("ordinarySearch").path("products").size()).isZero();
        }finally{docker.unpauseContainerCmd(ES.getContainerId()).exec();}
        var searchRecovered=plan(turn(fallbackFault,"headphones"));assertThat(searchRecovered.path("ordinarySearch").path("state").asText()).isEqualTo("EXECUTED");
        assertThat(searchRecovered.path("ordinarySearch").path("candidateCount").asInt()).isEqualTo(25);assertThat(EMBEDDING.get()).isEqualTo(beforeFallbackEmbedding);MODE.set("SUCCESS");
        var longQuery=session();slots(longQuery,narrow(true,"black"));
        var unsupportedQuery=plan(turn(longQuery,"x".repeat(201)));assertThat(unsupportedQuery.path("reason").asText()).isEqualTo("UNSUPPORTED_QUERY_LENGTH");
        assertThat(unsupportedQuery.path("ordinarySearch").path("state").asText()).isEqualTo("NOT_EXECUTED");assertThat(EMBEDDING.get()).isEqualTo(beforeFallbackEmbedding);

        var reset=session();slots(reset,Map.of());MODE.set("STALL");var executor=Executors.newSingleThreadExecutor();
        try{
            var work=executor.submit(()->turn(reset));assertThat(entered.await(3,TimeUnit.SECONDS)).isTrue();
            call("reset-during-followup","POST","/assistant/sessions/"+reset.no()+"/guide-state/reset",reset.cookie(),Map.of("expectedRevision",state(reset).path("revision").asText()),200);
            release.countDown();var cancelled=work.get();assertThat(events(cancelled)).doesNotContain("done","token");
            String message=cancelled.headers().firstValue("X-Assistant-Message-Id").orElseThrow();
            assertThat(jdbc.queryForObject("SELECT status FROM ai_chat_message WHERE message_no=?",String.class,message)).isEqualTo("CANCELLED");
            assertThat(jdbc.queryForObject("SELECT JSON_EXTRACT(metadata_json,'$.guidePlan') IS NULL FROM ai_chat_message WHERE message_no=?",Boolean.class,message)).isTrue();
        }finally{release.countDown();executor.shutdownNow();MODE.set("SUCCESS");}
        var incremental=incrementalConfirmationJourney();assertThat(EXTRACTION_REQUESTS_VALID.get()).isTrue();
        var assessment=assessmentJourney();
        Path output=Path.of("target/gates/guide-explicit-edit-shopping-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("scope","Real guide HTTP, MySQL/Redis, ES/IK vector and current SKU facts; local synthetic production Chat/Embedding clients; no business mocks",
                "limitations","Synthetic catalog/alias and provider; questions are model-selected topics with server-rendered text; extractive product evidence only, no generated suitability/ranking reasons, bounded BM25 fallback rather than complete catalog search, UI, production semantic quality or capacity",
                "requests",observations,"facts",Map.of("syntheticProducts",25,"finalMatchingCandidates",3,"embeddingHttpCalls",EMBEDDING.get(),"chatHttpCalls",CHAT.get(),"firstSessionRounds",5,"persistedCitations",jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation",Integer.class),"knowledgeDocuments",5,"atomicCitationRollback",true,"incrementalJourney",incremental,"assessmentJourney",assessment)));
    }
    Map<String,Object> assessmentJourney()throws Exception{
        // The matching second SKU changes while the older index price remains 100; comparisons must use current SQL facts.
        jdbc.update("UPDATE mall_sku SET sale_price=110 WHERE id=9331022");
        String content="Synthetic guide headphones 不适合commute。";
        jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,product_id,source_type,title,status,created_by) VALUES (933205,'GUIDE-EVIDENCE-5',933102,'PRODUCT_SPEC','Synthetic negative scenario source','ENABLED',933000)");
        jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,chunk_count) VALUES (933305,933205,1,?,UNHEX(SHA2(?,256)),'ACTIVE',1)",content,content);
        jdbc.update("INSERT INTO ai_knowledge_chunk(id,source_id,knowledge_version_id,chunk_no,es_doc_id,page_from,page_to,content_hash,status) VALUES (933405,933205,933305,1,'933305:1',1,1,UNHEX(SHA2(?,256)),'INDEXED')",content);
        var contract=knowledgeIndexes.provision();var store=new ElasticsearchKnowledgeIndexStore(es);
        var document=new KnowledgeIndexDocument("933205","933305","933102",1,1,1,KnowledgeIndexDocument.sha256(content),content,List.of(1.0,0.0));
        var snapshot=new KnowledgeIndexSnapshot(List.of(document));store.write(contract,snapshot);store.verify(contract,snapshot);
        var s=session();slots(s,narrow(true,"black"));var response=turn(s);var result=plan(response);var assessment=result.path("assessment");
        assertThat(result.path("candidateCount").asInt()).isEqualTo(3);assertThat(result.path("products").get(1).path("matchingPrice").decimalValue()).isEqualByComparingTo("110");
        assertThat(assessment.path("basis").asText()).isEqualTo("CURRENT_CATALOG_SAME_SKU");assertThat(assessment.path("comparisonScope").asText()).isEqualTo("DISPLAYED_MATCHING_SKUS");
        assertThat(assessment.path("constraints").path("specificationCount").asInt()).isEqualTo(1);assertThat(assessment.path("constraints").path("onlyInStock").asBoolean()).isTrue();
        var scenarios=assessment.path("scenarioMatches");assertThat(scenarios.get(0).path("state").asText()).isEqualTo("AVAILABLE");assertThat(scenarios.get(0).path("citationOrdinal").asInt()).isEqualTo(1);
        assertThat(scenarios.get(1).path("reason").asText()).isEqualTo("AMBIGUOUS_SOURCE_STATEMENT");assertThat(scenarios.get(1).hasNonNull("citationOrdinal")).isFalse();
        assertThat(scenarios.get(2).path("reason").asText()).isEqualTo("NO_PRODUCT_EVIDENCE");
        var comparisons=assessment.path("priceComparisons");assertThat(comparisons.size()).isEqualTo(3);
        assertThat(comparisons.get(0).path("relation").asText()).isEqualTo("LESS");assertThat(comparisons.get(0).path("difference").decimalValue()).isEqualByComparingTo("10");
        assertThat(comparisons.get(1).path("relation").asText()).isEqualTo("EQUAL");assertThat(comparisons.get(2).path("relation").asText()).isEqualTo("GREATER");
        assertThat(response.body()).contains("低10.00元","高10.00元","场景适配需核对");
        assertThat(events(response).stream().filter("citation"::equals).count()).isEqualTo(2);
        int beforeEmbedding=EMBEDDING.get(),beforeChat=CHAT.get();
        var historical=JSON.readTree(call("assessment-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items").get(1);
        assertThat(historical.path("guidePlanState").asText()).isEqualTo("AVAILABLE");assertThat(historical.path("guidePlan").path("assessment")).isEqualTo(assessment);
        assertThat(rawTurn(s,lastBody,200).body()).isEqualTo(response.body());assertThat(EMBEDDING.get()).isEqualTo(beforeEmbedding);assertThat(CHAT.get()).isEqualTo(beforeChat);
        String message=response.headers().firstValue("X-Assistant-Message-Id").orElseThrow();
        jdbc.update("UPDATE ai_chat_message SET metadata_json=JSON_SET(metadata_json,'$.guidePlan.assessment.priceComparisons[0].difference',999) WHERE message_no=?",message);
        var damaged=JSON.readTree(call("corrupt-assessment-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items").get(1);
        assertThat(damaged.path("guidePlanState").asText()).isEqualTo("UNAVAILABLE");assertThat(damaged.path("citations").size()).isEqualTo(2);
        var quality=scenarioQualityJourney();
        var explicit=explicitEditShoppingJourney();
        return Map.of("currentPrices",List.of(100,110,100),"displayedComparisons",3,"positiveScenarioEvidence",1,"ambiguousScenarioEvidence",1,"missingScenarioEvidence",1,"citations",2,"corruptHistoryFailsClosed",true,"additionalChatCalls",0,"scenarioQuality",quality,"explicitEditJourney",explicit);
    }
    Map<String,Object> explicitEditShoppingJourney()throws Exception{
        var s=session();slots(s,narrow(true,"black"));var first=plan(turn(s));assertThat(first.path("candidateCount").asInt()).isEqualTo(3);
        var before=state(s);int beforeChat=CHAT.get();var applied=explicitEdit(s,before,"不限库存");
        assertThat(applied.path("guideRound").asInt()).isEqualTo(1);assertThat(applied.path("guideSlots").path("onlyInStock").asBoolean()).isFalse();assertThat(CHAT.get()).isEqualTo(beforeChat);
        var withOutOfStock=plan(turn(s));assertThat(withOutOfStock.path("candidateCount").asInt()).isEqualTo(4);assertThat(withOutOfStock.path("assessment").path("constraints").path("onlyInStock").asBoolean()).isFalse();
        beforeChat=CHAT.get();applied=explicitEdit(s,state(s),"删除规格「Color」");assertThat(applied.path("guideRound").asInt()).isEqualTo(2);assertThat(applied.path("guideSlots").path("specs").size()).isZero();assertThat(CHAT.get()).isEqualTo(beforeChat);
        var widened=plan(turn(s));assertThat(widened.path("candidateCount").asInt()).isEqualTo(23);assertThat(widened.path("outcome").asText()).isEqualTo("CLARIFY");
        beforeChat=CHAT.get();applied=explicitEdit(s,state(s),"清空预算，清空场景");assertThat(applied.path("guideRound").asInt()).isEqualTo(3);assertThat(CHAT.get()).isEqualTo(beforeChat);
        var missing=plan(turn(s));assertThat(missing.path("reason").asText()).isEqualTo("MISSING_PREFERENCES");assertThat(missing.path("candidateCount").asInt()).isEqualTo(24);
        assertThat(missing.path("questions").size()).isEqualTo(2);assertThat(state(s).path("guideRound").asInt()).isEqualTo(4);
        var history=JSON.readTree(call("explicit-edits-shopping-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items");
        assertThat(history.size()).isEqualTo(8);assertThat(history.get(1).path("guidePlan").path("candidateCount").asInt()).isEqualTo(3);assertThat(history.get(3).path("guidePlan").path("candidateCount").asInt()).isEqualTo(4);
        var snapshots=jdbc.queryForList("SELECT JSON_UNQUOTE(JSON_EXTRACT(m.metadata_json,'$.guideSlots.onlyInStock')) FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no=? AND m.sender_type='USER' ORDER BY m.sequence_no",String.class,s.no());
        assertThat(snapshots).containsExactly("true","false","false","false");
        assertThat(jdbc.queryForObject("SELECT JSON_EXTRACT(m.metadata_json,'$.guideSlots.budgetMin') IS NULL FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no=? AND m.sequence_no=7",Boolean.class,s.no())).isTrue();
        return Map.of("candidateCounts",List.of(3,4,23,24),"finalRound",4,"confirmationAdvancesRound",false,"extraChatForEdits",0,"stockSnapshots",snapshots,"clearedBudgetAndScenarioAskAgain",true);
    }
    JsonNode explicitEdit(Session s,JsonNode current,String message)throws Exception{
        var proposal=JSON.readTree(call("explicit-edit-shopping-preview","POST","/assistant/sessions/"+s.no()+"/guide-proposals",s.cookie(),Map.of("expectedRevision",current.path("revision").asText(),"message",message,"updateMode","MERGE"),200).body()).path("data");
        assertThat(proposal.path("proposalSource").asText()).isEqualTo("EXPLICIT_SLOT_EDIT");assertThat(proposal.path("outcome").asText()).isEqualTo("REVIEW_REQUIRED");assertThat(proposal.hasNonNull("promptVersionId")).isFalse();
        assertThat(state(s)).isEqualTo(current);return confirmMerge(s,proposal,200);
    }
    Map<String,Object> scenarioQualityJourney()throws Exception{
        String content="Synthetic guide headphones 可能适合commute，效果尚待验证。";
        jdbc.update("UPDATE ai_knowledge_version SET status='DISABLED' WHERE id=933301");
        jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,chunk_count) VALUES (933306,933201,2,?,UNHEX(SHA2(?,256)),'ACTIVE',1)",content,content);
        jdbc.update("INSERT INTO ai_knowledge_chunk(id,source_id,knowledge_version_id,chunk_no,es_doc_id,page_from,page_to,content_hash,status) VALUES (933406,933201,933306,1,'933306:1',1,1,UNHEX(SHA2(?,256)),'INDEXED')",content);
        var contract=knowledgeIndexes.provision();var store=new ElasticsearchKnowledgeIndexStore(es);
        var document=new KnowledgeIndexDocument("933201","933306","933101",1,1,1,KnowledgeIndexDocument.sha256(content),content,List.of(1.0,0.0));
        var snapshot=new KnowledgeIndexSnapshot(List.of(document));store.write(contract,snapshot);store.verify(contract,snapshot);
        var s=session();slots(s,narrow(true,"black"));var response=turn(s);var assessment=plan(response).path("assessment");
        assertThat(assessment.path("scenarioPolicy").asText()).isEqualTo("GUIDE_SCENARIO_LITERAL_V2");
        assertThat(assessment.path("scenarioMatches").get(0).path("state").asText()).isEqualTo("UNAVAILABLE");
        assertThat(assessment.path("scenarioMatches").get(0).path("reason").asText()).isEqualTo("AMBIGUOUS_SOURCE_STATEMENT");
        assertThat(assessment.path("scenarioMatches").get(0).hasNonNull("citationOrdinal")).isFalse();
        assertThat(response.body()).contains("资料含否定或不确定表述").doesNotContain("资料明确写有适合当前场景");
        int embeddingBefore=EMBEDDING.get(),chatBefore=CHAT.get();
        var history=JSON.readTree(call("uncertain-scenario-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items").get(1);
        assertThat(history.path("guidePlanState").asText()).isEqualTo("AVAILABLE");assertThat(history.path("citations").size()).isEqualTo(2);
        assertThat(rawTurn(s,lastBody,200).body()).isEqualTo(response.body());
        String message=response.headers().firstValue("X-Assistant-Message-Id").orElseThrow();
        jdbc.update("UPDATE ai_chat_message SET metadata_json=JSON_SET(metadata_json,'$.guidePlan.assessment.scenarioPolicy','GUIDE_SCENARIO_LITERAL_V1','$.guidePlan.assessment.scenarioMatches[0].state','AVAILABLE','$.guidePlan.assessment.scenarioMatches[0].reason','EXPLICIT_POSITIVE_SOURCE_STATEMENT','$.guidePlan.assessment.scenarioMatches[0].citationOrdinal',1) WHERE message_no=?",message);
        var legacy=JSON.readTree(call("legacy-unsafe-scenario-history","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items").get(1);
        assertThat(legacy.path("guidePlanState").asText()).isEqualTo("UNAVAILABLE");assertThat(legacy.path("citations").size()).isEqualTo(2);
        assertThat(legacy.path("content")).isEqualTo(history.path("content"));assertThat(EMBEDDING.get()).isEqualTo(embeddingBefore);assertThat(CHAT.get()).isEqualTo(chatBefore);
        return Map.of("policyVersion","GUIDE_SCENARIO_LITERAL_V2","uncertainStatementAcceptedAsFit",false,"citationsRetained",2,"legacyUnsafePlan","UNAVAILABLE","historyAndReplayRegenerate",false);
    }
    Map<String,Object> incrementalConfirmationJourney()throws Exception{
        jdbc.update("UPDATE ai_knowledge_source SET status='ENABLED' WHERE id=933201");
        var s=session();slots(s,Map.of("onlyInStock",true));
        String initial="Guide headphones，预算80到120元，场景commute，排除Excluded";
        var extracted=emptyExtraction();extracted.put("category",Map.of("value","Guide headphones","quote","Guide headphones"));
        extracted.put("budget",Map.of("min",80,"max",120,"quote","预算80到120元"));extracted.put("scenario",Map.of("value","commute","quote","场景commute"));
        extracted.put("excludeBrands",List.of(Map.of("value","Excluded","quote","排除Excluded")));
        var initialProposal=merge(s,initial,extracted);
        assertThat(state(s).path("guideSlots").hasNonNull("categoryId")).isFalse();
        var confirmed=confirmMerge(s,initialProposal,200);assertThat(confirmed.path("guideRound").asInt()).isZero();
        assertThat(confirmed.path("guideSlots").path("onlyInStock").asBoolean()).isTrue();
        var broad=plan(turn(s));assertThat(broad.path("outcome").asText()).isEqualTo("CLARIFY");assertThat(broad.path("candidateCount").asInt()).isEqualTo(22);

        var black=emptyExtraction();black.put("specs",List.of(Map.of("name","Color","value","black","quote","Color改为black")));
        var pending=merge(s,"Color改为black",black);
        assertThat(pending.path("proposedSlots").path("specs").path("color").asText()).isEqualTo("black");
        assertThat(state(s).path("guideSlots").path("specs").size()).isZero();
        var stillBroad=plan(turn(s));assertThat(stillBroad.path("candidateCount").asInt()).isEqualTo(22);assertThat(stillBroad.path("outcome").asText()).isEqualTo("CLARIFY");
        confirmMerge(s,pending,409); // An accepted chat turn changes the revision even when slots remain unchanged.
        var applied=confirmMerge(s,merge(s,"Color改为black",black),200);
        assertThat(applied.path("guideRound").asInt()).isEqualTo(2);
        assertThat(applied.path("guideSlots").path("budgetMin").decimalValue()).isEqualByComparingTo("80");
        assertThat(applied.path("guideSlots").path("budgetMax").decimalValue()).isEqualByComparingTo("120");
        assertThat(applied.path("guideSlots").path("scenario").asText()).isEqualTo("commute");
        assertThat(applied.path("guideSlots").path("excludeBrands")).isEqualTo(JSON.valueToTree(List.of("Excluded")));
        assertThat(applied.path("guideSlots").path("onlyInStock").asBoolean()).isTrue();
        var narrowed=turn(s);var selected=plan(narrowed);assertThat(selected.path("candidateCount").asInt()).isEqualTo(3);assertThat(selected.path("outcome").asText()).isEqualTo("CANDIDATES");
        for(int n=0;n<3;n++){
            var p=selected.path("products").get(n);assertThat(p.path("product").path("id").asText()).isEqualTo(""+(933101+n));
            assertThat(p.path("product").path("defaultSkuId").asText()).isEqualTo(""+((933101+n)*10+2));assertThat(p.path("matchingPrice").decimalValue()).isEqualByComparingTo("100");
        }
        assertThat(events(narrowed)).contains("citation");
        int chatBefore=CHAT.get(),embeddingBefore=EMBEDDING.get();
        assertThat(rawTurn(s,lastBody,200).body()).isEqualTo(narrowed.body());assertThat(CHAT.get()).isEqualTo(chatBefore);assertThat(EMBEDDING.get()).isEqualTo(embeddingBefore);
        var blue=emptyExtraction();blue.put("specs",List.of(Map.of("name","Color","value","blue","quote","Color改为blue")));
        applied=confirmMerge(s,merge(s,"Color改为blue",blue),200);assertThat(applied.path("guideRound").asInt()).isEqualTo(3);
        var oldHistory=JSON.readTree(call("incremental-history-before-next-turn","GET","/assistant/sessions/"+s.no()+"/messages?limit=100",s.cookie(),null,200).body()).path("data").path("items");
        assertThat(oldHistory.size()).isEqualTo(6);assertThat(oldHistory.get(5).path("guidePlanState").asText()).isEqualTo("AVAILABLE");
        assertThat(oldHistory.get(5).path("guidePlan")).isEqualTo(JSON.readTree(JSON.writeValueAsString(selected)));
        assertThat(oldHistory.get(5).path("citations").size()).isEqualTo(1);assertThat(EMBEDDING.get()).isEqualTo(embeddingBefore);
        var changed=plan(turn(s));assertThat(changed.path("outcome").asText()).isEqualTo("CANDIDATES");assertThat(changed.path("candidateCount").asInt()).isEqualTo(19);
        for(var p:changed.path("products"))assertThat(Long.parseLong(p.path("product").path("id").asText())).isBetween(933106L,933124L);
        var snapshots=jdbc.queryForList("SELECT JSON_UNQUOTE(JSON_EXTRACT(m.metadata_json,'$.guideSlots.specs.color')) AS color FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no=? AND m.sender_type='USER' ORDER BY m.sequence_no",String.class,s.no());
        assertThat(snapshots).containsExactly(null,null,"black","blue");assertThat(state(s).path("guideRound").asInt()).isEqualTo(4);
        assertThat(EXTRACTIONS.get()).isEqualTo(4);
        return Map.of("rounds",4,"beforeConfirmationCandidates",22,"blackConfirmedCandidates",3,"blueConfirmedCandidates",19,"extractionHttpCalls",EXTRACTIONS.get(),"staleProposalAfterChatRejected",true,"historicalPlanPreserved",true,"userMessageSnapshots",snapshots.stream().map(v->v==null?"UNSET":v).toList());
    }
    LinkedHashMap<String,Object> emptyExtraction(){var m=new LinkedHashMap<String,Object>();m.put("category",null);m.put("budget",null);m.put("scenario",null);m.put("specs",List.of());m.put("excludeBrands",List.of());return m;}
    JsonNode merge(Session s,String message,Map<String,Object> extraction)throws Exception{
        EXTRACTION_MESSAGE.set(message);EXTRACTION_OUTPUT.set(JSON.writeValueAsString(extraction));
        var result=JSON.readTree(call("incremental-preview","POST","/assistant/sessions/"+s.no()+"/guide-proposals",s.cookie(),Map.of("message",message,"expectedRevision",state(s).path("revision").asText(),"updateMode","MERGE"),200).body()).path("data");
        assertThat(result.path("outcome").asText()).as(result.toString()).isEqualTo("REVIEW_REQUIRED");return result;
    }
    JsonNode confirmMerge(Session s,JsonNode proposal,int expected)throws Exception{
        return JSON.readTree(call("incremental-confirm","POST","/assistant/sessions/"+s.no()+"/guide-proposals/confirm",s.cookie(),Map.of("proposalToken",proposal.path("proposalToken").asText(),"expectedRevision",proposal.path("expectedRevision").asText(),"confirmed",true),expected).body()).path("data");
    }
    Map<String,Object> lastBody;
    Map<String,Object> narrow(boolean specs,String color){var m=new LinkedHashMap<String,Object>();m.put("categoryId","933001");m.put("budgetMin",80);m.put("budgetMax",120);m.put("scenario","commute");m.put("excludeBrands",List.of("Excluded"));m.put("onlyInStock",true);if(specs)m.put("specs",Map.of("color",color));return m;}
    Session session()throws Exception{var r=call("create-session","POST","/assistant/sessions",null,Map.of(),201);return new Session(JSON.readTree(r.body()).path("data").path("sessionId").asText(),r.headers().firstValue("Set-Cookie").orElseThrow().split(";",2)[0]);}
    JsonNode state(Session s)throws Exception{return JSON.readTree(call("current-state","GET","/assistant/sessions/"+s.no()+"/guide-state",s.cookie(),null,200).body()).path("data");}
    void slots(Session s,Map<String,Object> slots)throws Exception{var current=state(s);var m=new LinkedHashMap<String,Object>();m.put("guideSlots",slots);if(current.hasNonNull("revision"))m.put("expectedRevision",current.path("revision").asText());call("explicit-preferences","PUT","/assistant/sessions/"+s.no()+"/guide-state",s.cookie(),m,200);}
    Map<String,Object> body(Session s)throws Exception{return Map.of("sessionId",s.no(),"message","推荐耳机","guideTurn",Map.of("requestId",UUID.randomUUID().toString(),"expectedRevision",state(s).path("revision").asText()));}
    HttpResponse<String> turn(Session s)throws Exception{lastBody=body(s);return rawTurn(s,lastBody,200);}
    HttpResponse<String> turn(Session s,String message)throws Exception{var input=new LinkedHashMap<String,Object>(body(s));input.put("message",message);lastBody=input;return rawTurn(s,input,200);}
    HttpResponse<String> rawTurn(Session s,Object body,int status)throws Exception{return call("shopping-turn","POST","/assistant/chat/stream",s.cookie(),body,status);}
    JsonNode plan(HttpResponse<String> r)throws Exception{
        assertThat(events(r).stream().filter(e->!e.equals("citation")).toList()).containsExactly("accepted","status","retrieval","status","token","done");
        for(String block:r.body().split("\n\n"))if(block.contains("event:done"))for(String line:block.split("\n"))if(line.startsWith("data:"))return JSON.readTree(line.substring(5)).path("guide");
        throw new AssertionError("Missing guide plan");
    }
    List<String> events(HttpResponse<String> r){return r.body().lines().filter(l->l.startsWith("event:")).map(l->l.substring(6).strip()).toList();}
    HttpResponse<String> call(String name,String method,String path,String cookie,Object body,int expected)throws Exception{
        var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(15));if(cookie!=null)b.header("Cookie",cookie);if(!method.equals("GET"))b.header("Origin",ORIGIN);if(body!=null)b.header("Content-Type","application/json");
        var r=http.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        observations.add(Map.of("case",name,"status",r.statusCode(),"events",events(r)));assertThat(r.statusCode()).as(name).isEqualTo(expected);return r;
    }
    void fixtures(){
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (933000,'guide_shopping_fixture','unused','Synthetic','ACTIVE')");
        jdbc.update("INSERT INTO mall_category(id,category_code,name) VALUES (933001,'GUIDE-HTTP-C','Guide headphones')");
        jdbc.update("INSERT INTO mall_brand(id,brand_code,name) VALUES (933002,'GUIDE-HTTP-A','Allowed'),(933003,'GUIDE-HTTP-X','Excluded')");
        jdbc.update("INSERT INTO mall_warehouse(id,warehouse_code,name,status) VALUES (933004,'GUIDE-HTTP-W','Synthetic','ENABLED')");
        jdbc.update("INSERT INTO mall_attribute(id,attribute_code,name,value_type,option_json) VALUES (933005,'color','Color','OPTION',JSON_ARRAY('black','white','blue','green'))");
        jdbc.update("INSERT INTO mall_category_attribute(category_id,attribute_id,sku_flag) VALUES (933001,933005,1)");
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (933006,'GUIDE_FOLLOW_UP','Synthetic guide followup','Select authorized topics',933000)");
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) VALUES (933007,933006,1,'Choose authorized topics.',UNHEX(SHA2('Choose authorized topics.',256)),JSON_OBJECT(),'ACTIVE',933000)");
        jdbc.update("INSERT INTO ai_prompt_template(id,template_code,name,purpose,created_by) VALUES (933008,'GUIDE_SLOT_EXTRACTION','Synthetic incremental extraction','Extract current message only',933000)");
        jdbc.update("INSERT INTO ai_prompt_version(id,template_id,version_no,content,content_hash,variables_schema,status,created_by) VALUES (933009,933008,1,?,UNHEX(SHA2(?,256)),JSON_OBJECT(),'ACTIVE',933000)",EXTRACTION_PROMPT,EXTRACTION_PROMPT);
        for(int n=1;n<=25;n++){
            long p=933100+n;jdbc.update("INSERT INTO mall_product(id,product_no,category_id,brand_id,title,status,created_by,updated_by) VALUES (?,?,933001,?,'Synthetic guide headphones','ON_SALE',933000,933000)",p,"GUIDE-HTTP-P-"+n,n==25?933003:933002);
            for(int suffix=1;suffix<=2;suffix++)jdbc.update("INSERT INTO mall_sku(id,product_id,sku_code,spec_json,spec_hash,sale_price,status) VALUES (?,?,?,JSON_OBJECT('color',?),UNHEX(SHA2(?,256)),?,'ENABLED')",p*10+suffix,p,"GUIDE-HTTP-S-"+n+"-"+suffix,suffix==1?"white":n<=5?"black":"blue","spec-"+suffix,suffix==1?50:n==4?150:100);
            jdbc.update("INSERT INTO mall_inventory(id,warehouse_id,sku_id,on_hand_qty,reserved_qty) VALUES (?,933004,?,?,0)",p*10+3,p*10+2,n==5?0:5);
        }
    }
    void knowledgeFixtures()throws Exception{
        var contract=knowledgeIndexes.provision();var store=new ElasticsearchKnowledgeIndexStore(es);
        for(int n=1;n<=4;n++){
            long source=933200+n,version=933300+n,chunk=933400+n;String product=n==1?"933101":n==4?"933102":null;
            String projectedProduct=n==3?"933103":product;
            String content=n==1?"Synthetic guide headphones 适合commute，采用柔软头梁。":n==4?"Disabled product source must never be used.":"General synthetic guide headphones buying information.";
            jdbc.update("INSERT INTO ai_knowledge_source(id,source_code,product_id,source_type,title,status,created_by) VALUES (?,?,?,'PRODUCT_SPEC','Synthetic product source',?,933000)",source,"GUIDE-EVIDENCE-"+n,product,n==4?"DISABLED":"ENABLED");
            jdbc.update("INSERT INTO ai_knowledge_version(id,source_id,version_no,inline_content,content_hash,status,chunk_count) VALUES (?,?,1,?,UNHEX(SHA2(?,256)),'ACTIVE',1)",version,source,content,content);
            jdbc.update("INSERT INTO ai_knowledge_chunk(id,source_id,knowledge_version_id,chunk_no,es_doc_id,page_from,page_to,content_hash,status) VALUES (?,?,?,1,?,1,1,UNHEX(SHA2(?,256)),'INDEXED')",chunk,source,version,version+":1",content);
            var document=new KnowledgeIndexDocument(""+source,""+version,projectedProduct,1,1,1,KnowledgeIndexDocument.sha256(content),content,List.of(1.0,0.0));
            var snapshot=new KnowledgeIndexSnapshot(List.of(document));store.write(contract,snapshot);store.verify(contract,snapshot);
        }
        knowledgeIndexes.ensureReadAlias(contract.physicalIndexName());
    }
    ProductIndexDocument document(int n){long p=933100+n;BigDecimal low=new BigDecimal("50"),high=new BigDecimal(n==4?"150":"100");return new ProductIndexDocument(""+p,"GUIDE-HTTP-P-"+n,"Synthetic guide headphones","",List.of(),"Synthetic",n==25?"933003":"933002",n==25?"Excluded":"Allowed","933001",List.of("933001"),List.of(),List.of(new ProductIndexDocument.SkuSummary(""+(p*10+1),"first",low,Map.of("color","white")),new ProductIndexDocument.SkuSummary(""+(p*10+2),"second",high,Map.of("color",n<=5?"black":"blue"))),low,high,true,"ON_SALE",0,LocalDateTime.of(2026,10,24,0,0),List.of(1.0,n/100.0));}
    static HttpServer model(){try{
        var s=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);s.setExecutor(MODEL_THREADS);
        s.createContext("/v1/embeddings",e->{try(e){e.getRequestBody().readAllBytes();EMBEDDING.incrementAndGet();byte[] b=JSON.writeValueAsBytes(Map.of("data",List.of(Map.of("index",0,"embedding",List.of(1.0,0.0)))));e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,b.length);e.getResponseBody().write(b);}});
        s.createContext("/v1/chat/completions",e->{try(e){var request=JSON.readTree(e.getRequestBody());CHAT.incrementAndGet();if(MODE.get().equals("STALL")){entered.countDown();try{release.await(5,TimeUnit.SECONDS);}catch(InterruptedException ex){Thread.currentThread().interrupt();}}
            var user=JSON.readTree(request.path("messages").get(1).path("content").asText());var topics=new ArrayList<String>();for(var topic:user.path("allowedTopics")){if(topics.size()==2)break;topics.add(topic.asText());}
            String content;
            if(request.path("messages").get(0).path("content").asText().endsWith("Approved template:\n"+EXTRACTION_PROMPT)){
                EXTRACTIONS.incrementAndGet();if(user.size()!=1 || !user.path("message").asText().equals(EXTRACTION_MESSAGE.get()))EXTRACTION_REQUESTS_VALID.set(false);content=EXTRACTION_OUTPUT.get();
            }else content=MODE.get().equals("BAD")?"{\"topics\":[\"INVENTED\"]}":JSON.writeValueAsString(Map.of("topics",topics));
            byte[] b=JSON.writeValueAsBytes(Map.of("choices",List.of(Map.of("message",Map.of("role","assistant","content",content),"finish_reason","stop"))));e.getResponseHeaders().set("Content-Type","application/json");e.sendResponseHeaders(200,b.length);e.getResponseBody().write(b);}});s.start();return s;
    }catch(Exception ex){throw new ExceptionInInitializerError(ex);}}
    record Session(String no,String cookie){}
}
