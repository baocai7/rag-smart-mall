package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
import com.example.smartmall.catalog.application.*;
import com.example.smartmall.embedding.domain.EmbeddingVector;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.*;
import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.*;
import org.testcontainers.containers.*;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Synthetic routing fixtures; admission, full scan and actual alias publication are separate acceptance work. */
@Testcontainers
class ProductIndexRoutingIT {
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false)
            .withDatabaseName("product_routing_it").withUsername("test").withPassword("synthetic-test").withCommand("--log-bin-trust-function-creators=1");
    @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik").withImagePullPolicy(n->false)
            .withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false").withEnv("ingest.geoip.downloader.enabled","false")
            .withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
    static JdbcTemplate jdbc;static DataSourceTransactionManager manager;static RestClientTransport transport;static ElasticsearchClient es;
    String namespace;long job;ProductSearchIndexProvisioner indexes;ProductIndexRoutingService routes;JdbcProductIndexRoutingRepository repository;ProductIndexingService indexing;AtomicInteger calls;
    @BeforeAll static void setup(){
        var ds=new DriverManagerDataSource(MYSQL.getJdbcUrl(),MYSQL.getUsername(),MYSQL.getPassword());Flyway.configure().dataSource(ds).locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();jdbc=new JdbcTemplate(ds);manager=new DataSourceTransactionManager(ds);
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (950001,'routing_fixture','synthetic-unused','Synthetic','ACTIVE')");
        transport=new RestClientTransport(RestClient.builder(new HttpHost(ES.getHost(),ES.getMappedPort(9200))).build(),new JacksonJsonpMapper());es=new ElasticsearchClient(transport);
    }
    @AfterAll static void close()throws Exception{if(transport!=null)transport.close();}
    @BeforeEach void fixture(){
        namespace="routing-it-"+UUID.randomUUID().toString().substring(0,8);job=IdWorker.getId();insertJob(job,2,"BUILDING");
        jdbc.update("INSERT INTO ops_product_index_state(namespace,active_generation,last_allocated_generation,embedding_dimensions,building_job_id) VALUES (?,1,2,2,?)",namespace,job);
        indexes=new ProductSearchIndexProvisioner(new ElasticsearchTemplate(es),new DeploymentResourceProperties("test","test","test",namespace),new ProductSearchIndexProperties(1,2,"ik_smart"));
        repository=new JdbcProductIndexRoutingRepository(jdbc);routes=transactional(new ProductIndexRoutingService(repository));calls=new AtomicInteger();
        indexing=new ProductIndexingService(indexes,new ProductIndexAssembler(text->{assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();calls.incrementAndGet();return List.of(new EmbeddingVector(0,List.of(1.0,0.0)));}),new ElasticsearchProductIndexStore(es),routes,new ElasticsearchProductIndexReuseReader(es));
    }
    void insertJob(long id,int generation,String status){jdbc.update("""
            INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,
                source_generation,target_generation,embedding_dimensions,max_products,max_embedding_calls,status)
            VALUES (?,?,?,950001,UNHEX(REPLACE(?, '-', '')),UNHEX(SHA2(?,256)),1,?,2,100,100,?)
            """,id,"RI-"+id,namespace,UUID.randomUUID().toString(),"request-"+id,generation,status);}
    CatalogProductProjectionSnapshot product(long version,String title){
        return new CatalogProductProjectionSnapshot(100,version,Optional.of(new CatalogProductIndexView(100,"P-100",title,"",null,"",7,List.of("7"),List.of(),"Synthetic description",List.of(),List.of(new CatalogProductIndexView.Sku(200,"S-200",new BigDecimal("99.00"),Map.of(),1)),"ON_SALE",version,LocalDateTime.of(2026,10,26,12,0))));
    }
    Map source(int generation)throws Exception{return es.get(r->r.index(namespace+"_product_v"+generation).id("100"),Map.class).source();}
    void invalidBuilding()throws Exception{es.indices().create(r->r.index(namespace+"_product_v2").mappings(m->m.properties("wrong",f->f.keyword(k->k))));}

    @Test void actualDualWriteAndPersistedGenerationSurviveNewServiceInstance()throws Exception{
        indexing.write(product(4,"Synthetic headphones"));assertThat(calls.get()).isEqualTo(1);assertThat(source(1).get("version")).isEqualTo(4);assertThat(source(2).get("version")).isEqualTo(4);
        // Fixture transition only: this test does not claim actual alias publication.
        new TransactionTemplate(manager).executeWithoutResult(s->{jdbc.update("UPDATE ops_product_index_state SET active_generation=2,building_job_id=NULL,revision=revision+1 WHERE namespace=?",namespace);jdbc.update("UPDATE ops_product_index_rebuild SET status='PUBLISHED' WHERE id=?",job);});
        var restarted=transactional(new ProductIndexRoutingService(new JdbcProductIndexRoutingRepository(jdbc)));var writer=new ProductIndexingService(indexes,new ProductIndexAssembler(text->{calls.incrementAndGet();return List.of(new EmbeddingVector(0,List.of(1.0,0.0)));}),new ElasticsearchProductIndexStore(es),restarted,new ElasticsearchProductIndexReuseReader(es));
        writer.write(product(5,"New version"));assertThat(restarted.resolve(indexes.configuredContract()).activeGeneration()).isEqualTo(2);assertThat(source(1).get("version")).isEqualTo(4);assertThat(source(2).get("version")).isEqualTo(5);assertThat(calls.get()).isEqualTo(2);
    }
    @Test void invalidUnpublishedBuildingFailsAtomicallyAndActiveStillAcceptsUpdate()throws Exception{
        invalidBuilding();indexing.write(product(4,"Valid active"));assertThat(source(1).get("title")).isEqualTo("Valid active");assertThat(calls.get()).isEqualTo(1);
        assertThat(jdbc.queryForMap("SELECT status,error_code FROM ops_product_index_rebuild WHERE id=?",job)).containsEntry("status","FAILED").containsEntry("error_code","BUILDING_INDEX_UNAVAILABLE");assertThat(routes.resolve(indexes.configuredContract()).buildingJobId()).isNull();assertThat(jdbc.queryForObject("SELECT last_allocated_generation FROM ops_product_index_state WHERE namespace=?",Integer.class,namespace)).isEqualTo(2);
        assertThatThrownBy(()->insertJob(IdWorker.getId(),2,"PENDING")).isInstanceOf(DataIntegrityViolationException.class);
        long next=IdWorker.getId();insertJob(next,3,"PENDING");jdbc.update("UPDATE ops_product_index_state SET building_job_id=?,last_allocated_generation=3 WHERE namespace=?",next,namespace);assertThat(routes.resolve(indexes.configuredContract()).buildingGeneration()).isEqualTo(3);
    }
    @Test void publishingGenerationCannotBeAbandonedOrAdvanceOnlyOldIndex()throws Exception{
        jdbc.update("UPDATE ops_product_index_rebuild SET status='PUBLISHING' WHERE id=?",job);invalidBuilding();assertThatThrownBy(()->indexing.write(product(4,"Hold both"))).isInstanceOf(ProductIndexExecutionException.class);assertThat(calls.get()).isZero();assertThat(jdbc.queryForObject("SELECT status FROM ops_product_index_rebuild WHERE id=?",String.class,job)).isEqualTo("PUBLISHING");assertThat(routes.resolve(indexes.configuredContract()).buildingJobId()).isEqualTo(job);
        assertThat(es.count(r->r.index(namespace+"_product_v1")).count()).isZero();assertThatThrownBy(()->insertJob(IdWorker.getId(),3,"PENDING")).isInstanceOf(DataIntegrityViolationException.class);
    }
    @Test void sameVersionDifferentBuildingContentIsAbandonedWhileActiveGetsCurrentFacts()throws Exception{
        var contract=indexes.provisionVersion(2);var different=product(4,"Conflicting synthetic title");var doc=new ProductIndexAssembler(t->List.of(new EmbeddingVector(0,List.of(1.0,0.0)))).assemble(different.product().orElseThrow(),2);new ElasticsearchProductIndexStore(es).upsert(contract,doc);
        indexing.write(product(4,"Current catalog title"));assertThat(source(1).get("title")).isEqualTo("Current catalog title");assertThat(source(2).get("title")).isEqualTo("Conflicting synthetic title");assertThat(calls.get()).isEqualTo(1);assertThat(routes.resolve(indexes.configuredContract()).buildingJobId()).isNull();
    }
    @Test void rejectedStateClearRollsBackBothRowsAndKeepsActiveSlot()throws Exception{
        jdbc.execute("CREATE TRIGGER reject_route_clear BEFORE UPDATE ON ops_product_index_state FOR EACH ROW BEGIN IF NEW.namespace='"+namespace+"' AND NEW.building_job_id IS NULL THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic route rejection'; END IF; END");
        try{assertThatThrownBy(()->routes.abandonUnpublishedBuilding(indexes.configuredContract(),routes.resolve(indexes.configuredContract()))).isInstanceOf(RuntimeException.class);assertThat(jdbc.queryForObject("SELECT status FROM ops_product_index_rebuild WHERE id=?",String.class,job)).isEqualTo("BUILDING");assertThat(routes.resolve(indexes.configuredContract()).buildingJobId()).isEqualTo(job);assertThatThrownBy(()->insertJob(IdWorker.getId(),3,"PENDING")).isInstanceOf(DataIntegrityViolationException.class);}
        finally{jdbc.execute("DROP TRIGGER reject_route_clear");}
        assertThat(routes.abandonUnpublishedBuilding(indexes.configuredContract(),routes.resolve(indexes.configuredContract()))).isTrue();assertThat(routes.resolve(indexes.configuredContract()).buildingJobId()).isNull();
    }
    @SuppressWarnings("unchecked") static <T>T transactional(T target){var proxy=new ProxyFactory(target);proxy.setProxyTargetClass(true);proxy.addAdvice(new TransactionInterceptor(manager,new AnnotationTransactionAttributeSource()));return (T)proxy.getProxy();}
}
