package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionActionReceiptRepository;
import com.example.smartmall.shared.error.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.*;

@Testcontainers
class KnowledgeVersionActionReceiptRepositoryIT {
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("knowledge_result_receipt_it").withUsername("test").withPassword("synthetic-test");
    static final ObjectMapper JSON = new ObjectMapper();
    static JdbcTemplate jdbc;
    static JdbcKnowledgeVersionActionReceiptRepository repository;
    long version;

    @BeforeAll static void prepare() throws Exception {
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();
        var ds = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(ds);
        for (String file : List.of("catalog-demo.sql", "knowledge-demo.sql")) {
            var path = Path.of("deploy/seed", file); if (!Files.exists(path)) path = Path.of("../deploy/seed", file);
            try (var connection = ds.getConnection()) { ScriptUtils.executeSqlScript(connection, new FileSystemResource(path)); }
        }
        jdbc.update("UPDATE ai_knowledge_source SET version=9 WHERE id=88041001");
        repository = new JdbcKnowledgeVersionActionReceiptRepository(jdbc);
    }
    @BeforeEach void target() {
        version = IdWorker.getId();
        jdbc.update("""
                INSERT INTO ai_knowledge_version(id,source_id,version_no,file_id,content_hash,status)
                VALUES (?,88041001,?,88031001,UNHEX(SHA2(?,256)),'DISABLED')
                """, version, (int)(version % 1_000_000_000), "synthetic-result-" + version);
    }
    @ParameterizedTest @ValueSource(strings={"PUBLISH","ROLLBACK","DISABLE"})
    void historicalReceiptSurvivesLaterStateAndDoesNotWrite(String operation) throws Exception {
        var consent = consent(operation); var after = after(consent); long audit = insert(consent, before(consent), after);
        var snapshot = snapshot(); var result = repository.observe(88000001, consent);
        assertThat(result.observation()).isEqualTo("COMMITTED");
        assertThat(result.receipt().auditId()).isEqualTo(audit);
        assertThat(result.receipt().recordedAt()).isNotNull();
        assertThat(result.receipt().result().sourceVersion()).isEqualTo(5);
        assertThat(result.receipt().result().status()).isEqualTo(operation.equals("DISABLE")?"DISABLED":"ACTIVE");
        assertThat(result.observedSourceVersion()).isEqualTo(9);
        assertThat(result.observedVersionStatus()).isEqualTo("DISABLED");
        assertThat(snapshot()).usingRecursiveComparison().isEqualTo(snapshot);
    }
    @Test void currentDisabledStateAloneIsNotCommitProof() {
        assertThat(repository.observe(88000001,consent("DISABLE")).observation()).isEqualTo("UNCONFIRMED");
    }
    @Test void actorAndReasonCannotBeSubstituted() throws Exception {
        var consent=consent("ROLLBACK"); insert(consent,before(consent),after(consent));
        assertThat(repository.observe(88000002,consent).observation()).isEqualTo("UNCONFIRMED");
        var other=new KnowledgeVersionActionConsent(version,4,consent.operation(),consent.confirmation(),"Different synthetic reason");
        assertThat(repository.observe(88000001,other).observation()).isEqualTo("UNCONFIRMED");
    }
    @Test void legacyAuditCannotBeMistakenForConfirmedReceipt() throws Exception {
        var consent=consent("DISABLE");var after=after(consent);after.remove("confirmationSha256");insert(consent,before(consent),after);
        assertThat(repository.observe(88000001,consent).observation()).isEqualTo("UNCONFIRMED");
    }
    @Test void multipleMatchingReceiptsAreUnavailableInsteadOfArbitrarilySuccessful() throws Exception {
        var consent=consent("DISABLE");insert(consent,before(consent),after(consent));insert(consent,before(consent),after(consent));
        unavailable(()->repository.observe(88000001,consent));
    }
    @ParameterizedTest @ValueSource(strings={"before-version","before-status","after-version","after-version-string","after-status","operation","reason-text","reason-null","missing-replaced","invalid-replaced","self-replaced","overflow-replaced"})
    void inconsistentMatchingAuditCannotBecomeCommitted(String field) throws Exception {
        var consent=consent("ROLLBACK");var before=before(consent);var after=after(consent);
        switch(field) {
            case "before-version"->before.put("sourceVersion",3);
            case "before-status"->before.put("status","ACTIVE");
            case "after-version"->after.put("sourceVersion",6);
            case "after-version-string"->after.put("sourceVersion","5");
            case "after-status"->after.put("status","DISABLED");
            case "operation"->after.put("confirmedAction","PUBLISH");
            case "reason-text"->after.put("reason","Different synthetic content");
            case "reason-null"->after.putNull("reason");
            case "missing-replaced"->after.remove("replacedVersionId");
            case "invalid-replaced"->after.put("replacedVersionId","01");
            case "self-replaced"->after.put("replacedVersionId",Long.toString(version));
            case "overflow-replaced"->after.put("replacedVersionId","9223372036854775808");
        }
        insert(consent,before,after);unavailable(()->repository.observe(88000001,consent));
    }
    @Test void disableCannotHaveReplacementVersion() throws Exception {
        var consent=consent("DISABLE");var after=after(consent);after.put("replacedVersionId","88");insert(consent,before(consent),after);
        unavailable(()->repository.observe(88000001,consent));
    }
    @Test void deletedSourceIsNotObservable() {
        jdbc.update("UPDATE ai_knowledge_source SET deleted_at=CURRENT_TIMESTAMP(3) WHERE id=88041001");
        try {assertThatThrownBy(()->repository.observe(88000001,consent("DISABLE"))).isInstanceOf(ApiException.class)
                .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));}
        finally {jdbc.update("UPDATE ai_knowledge_source SET deleted_at=NULL WHERE id=88041001");}
    }
    KnowledgeVersionActionConsent consent(String operation) {
        var op=KnowledgeVersionActionConsent.Operation.valueOf(operation);
        return new KnowledgeVersionActionConsent(version,4,op,op.text(version,4),op==KnowledgeVersionActionConsent.Operation.ROLLBACK?"Synthetic receipt reason":null);
    }
    ObjectNode before(KnowledgeVersionActionConsent consent) {
        return JSON.createObjectNode().put("sourceVersion",4).put("status",switch(consent.operation()){case PUBLISH->"INDEXING";case ROLLBACK->"DISABLED";case DISABLE->"ACTIVE";});
    }
    ObjectNode after(KnowledgeVersionActionConsent consent) {
        return JSON.createObjectNode().put("sourceVersion",5).put("status",consent.operation()==KnowledgeVersionActionConsent.Operation.DISABLE?"DISABLED":"ACTIVE")
                .put("confirmedAction",consent.operation().name()).put("confirmationSha256",consent.confirmationSha256())
                .put("reason",consent.reason()).put("reasonSha256",consent.reasonSha256()).putNull("replacedVersionId");
    }
    long insert(KnowledgeVersionActionConsent consent,ObjectNode before,ObjectNode after) throws Exception {
        long id=IdWorker.getId();String suffix=switch(consent.operation()){case PUBLISH->"PUBLISHED";case ROLLBACK->"ROLLBACK";case DISABLE->"DISABLED";};
        jdbc.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,before_json,after_json)
                VALUES (?,'synthetic-receipt-trace',88000001,'PRODUCT_OPERATOR',?,'AI_KNOWLEDGE_VERSION',?,'SUCCESS',?,?)
                """,id,"KNOWLEDGE_VERSION_"+suffix,Long.toString(version),JSON.writeValueAsString(before),JSON.writeValueAsString(after));
        return id;
    }
    Map<String,Object> snapshot() {return Map.of("versions",jdbc.queryForList("SELECT * FROM ai_knowledge_version WHERE id=?",version),"source",jdbc.queryForList("SELECT * FROM ai_knowledge_source WHERE id=88041001"),"audits",jdbc.queryForList("SELECT id,before_json,after_json FROM sys_audit_log WHERE target_id=?",Long.toString(version)));}
    void unavailable(org.assertj.core.api.ThrowableAssert.ThrowingCallable work) {
        assertThatThrownBy(work).isInstanceOf(ApiException.class).satisfies(e->{assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);assertThat(e.getMessage()).doesNotContain("Synthetic", "SELECT");});
    }
}
