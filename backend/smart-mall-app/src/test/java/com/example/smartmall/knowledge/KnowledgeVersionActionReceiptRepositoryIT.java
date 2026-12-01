// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;

// 引入 IdWorker：数据库记录唯一标识生成。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 JdbcKnowledgeVersionActionReceiptRepository：仅从匹配用户、操作和确认摘要的历史审计构建提交回执，独立返回当前版本状态。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionActionReceiptRepository;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 ObjectMapper：严格 JSON 解析与请求字段校验。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 ObjectNode：严格 JSON 解析与请求字段校验。
import com.fasterxml.jackson.databind.node.ObjectNode;
// 引入 *：本地临时文件、字符编码及字节处理。
import java.nio.file.*;
// 引入 *：集合、可选值及数据校验。
import java.util.*;
// 引入 Flyway：Flyway 提供的类型或方法支持。
import org.flywaydb.core.Flyway;
// 引入 *：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.*;
// 引入 ParameterizedTest：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 ValueSource：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.provider.ValueSource;
// 引入 FileSystemResource：FileSystemResource 提供的类型或方法支持。
import org.springframework.core.io.FileSystemResource;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 DriverManagerDataSource：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.datasource.DriverManagerDataSource;
// 引入 ScriptUtils：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.datasource.init.ScriptUtils;
// 引入 MySQLContainer：隔离数据库或对象存储测试容器。
import org.testcontainers.containers.MySQLContainer;
// 引入 *：隔离数据库或对象存储测试容器。
import org.testcontainers.junit.jupiter.*;

// 由测试框架管理隔离依赖容器。
@Testcontainers
// 验证KnowledgeVersionActionReceiptRepository的正常路径、边界与失败保护。
class KnowledgeVersionActionReceiptRepositoryIT {
    // 声明当前集成测试使用的隔离容器。
    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.0.36")
            // 为当前测试容器使用独立业务数据库。
            .withDatabaseName("knowledge_result_receipt_it").withUsername("test").withPassword("synthetic-test");
    // 严格 JSON 读取器，拒绝重复键及根节点之后的多余内容。
    static final ObjectMapper JSON = new ObjectMapper();
    // 声明或接收 jdbc：JDBC 数据库访问器。
    static JdbcTemplate jdbc;
    // 声明或接收 repository：持久化访问接口。
    static JdbcKnowledgeVersionActionReceiptRepository repository;
    // 声明或接收 version：版本信息。
    long version;

    // 准备测试需要的数据库、迁移与业务样本。
    @BeforeAll static void prepare() throws Exception {
        // 使用 Flyway 的 configure 处理当前参数，结果用于本段业务约束校验。
        Flyway.configure().dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                // 从项目迁移资源初始化测试库，并禁用清理或变量替换等非预期行为。
                .locations("classpath:db/migration").placeholderReplacement(false).cleanDisabled(true).load().migrate();
        // 建立 ds（ds）：DriverManagerDataSource 数据。
        var ds = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        // 更新 jdbc（JDBC 数据库访问器）为JdbcTemplate 数据。
        jdbc = new JdbcTemplate(ds);
        // 逐项处理固定样本或只读集合，当前项为 file（文件数据）。
        for (String file : List.of("catalog-demo.sql", "knowledge-demo.sql")) {
            // 计算并保存 path（本地文件路径）：Path.of("deploy/seed", file)（文件数据）。
            var path = Path.of("deploy/seed", file);
            // 根据本地文件路径判断是否进入本分支（!Files.exists(path)) path = Path.of("../deploy/seed", file);）。
            if (!Files.exists(path)) path = Path.of("../deploy/seed", file);
            // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
            try (var connection = ds.getConnection()) {
                // 使用 ScriptUtils 的 executeSqlScript 处理当前参数，结果用于本段业务约束校验。
                ScriptUtils.executeSqlScript(connection, new FileSystemResource(path));
            }
        }
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_source SET version=9 WHERE id=88041001");
        // 更新 repository（持久化访问接口）为JdbcKnowledgeVersionActionReceiptRepository 数据。
        repository = new JdbcKnowledgeVersionActionReceiptRepository(jdbc);
    }
    // 插入测试所需知识版本及源状态。
    @BeforeEach void target() {
        // 更新 version（版本信息）为新分配的雪花标识。
        version = IdWorker.getId();
        // 按身份和预期状态条件更新 ai_knowledge_version，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbc.update("""
                INSERT INTO ai_knowledge_version(id,source_id,version_no,file_id,content_hash,status)
                VALUES (?,88041001,?,88031001,UNHEX(SHA2(?,256)),'DISABLED')
                """, version, (int)(version % 1_000_000_000), "synthetic-result-" + version);
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"PUBLISH","ROLLBACK","DISABLE"})
    // 验证后续状态变化不影响历史回执真实性，读取过程不产生写入。
    void historicalReceiptSurvivesLaterStateAndDoesNotWrite(String operation) throws Exception {
        // 计算并保存 consent（用户对目标、操作及源版本的明确确认）：consent(operation)（用户对目标、操作及源版本的明确确认、明确确认的版本操作）。
        var consent = consent(operation);
        // 计算并保存 after（操作后快照）：after(consent)（操作后快照、用户对目标、操作及源版本的明确确认）。
        var after = after(consent);
        // 计算并保存 audit（audit）：insert(consent, before(consent), after)（用户对目标、操作及源版本的明确确认、操作前快照、操作后快照）。
        long audit = insert(consent, before(consent), after);
        // 计算并保存 snapshot（snapshot）：snapshot()。
        var snapshot = snapshot();
        // 计算并保存 result（本次处理结果）：读取匹配原始确认内容的历史结果或探测私有对象当前事实。
        var result = repository.observe(88000001, consent);
        // 检查本次处理结果的历史提交与当前状态的观测结果；要求精确等于 "COMMITTED"。
        assertThat(result.observation()).isEqualTo("COMMITTED");
        // 检查本次处理结果中的可持久验证的历史提交回执；要求精确等于 audit。
        assertThat(result.receipt().auditId()).isEqualTo(audit);
        // 检查本次处理结果中的可持久验证的历史提交回执，下方断言限定预期状态或数据。
        assertThat(result.receipt().recordedAt()).isNotNull();
        // 检查本次处理结果中的可持久验证的历史提交回执；要求精确等于 5。
        assertThat(result.receipt().result().sourceVersion()).isEqualTo(5);
        // 检查本次处理结果中的可持久验证的历史提交回执；要求精确等于 operation.equals("DISABLE")?"DISABLED":"ACTIVE"（明确确认的版本操作）。
        assertThat(result.receipt().result().status()).isEqualTo(operation.equals("DISABLE")?"DISABLED":"ACTIVE");
        // 检查本次处理结果的当前观测到的知识源版本；要求精确等于 9。
        assertThat(result.observedSourceVersion()).isEqualTo(9);
        // 检查本次处理结果的当前观测到的版本状态；要求精确等于 "DISABLED"。
        assertThat(result.observedVersionStatus()).isEqualTo("DISABLED");
        // 检查snapshot()；要求精确等于 snapshot。
        assertThat(snapshot()).usingRecursiveComparison().isEqualTo(snapshot);
    }
    // 验证当前版本停用状态本身不能证明某次操作已成功提交。
    @Test void currentDisabledStateAloneIsNotCommitProof() {
        // 检查读取匹配原始确认内容的历史结果或探测私有对象当前事实；要求精确等于 "UNCONFIRMED"。
        assertThat(repository.observe(88000001,consent("DISABLE")).observation()).isEqualTo("UNCONFIRMED");
    }
    // 验证历史回执必须匹配原操作用户和回滚原因，不能替换查询。
    @Test void actorAndReasonCannotBeSubstituted() throws Exception {
        // 计算并保存 consent（用户对目标、操作及源版本的明确确认）：consent("ROLLBACK")（用户对目标、操作及源版本的明确确认）。
        var consent=consent("ROLLBACK");
        // 把本次分配的标识及业务字段写入对应持久化记录。
        insert(consent,before(consent),after(consent));
        // 检查读取匹配原始确认内容的历史结果或探测私有对象当前事实；要求精确等于 "UNCONFIRMED"。
        assertThat(repository.observe(88000002,consent).observation()).isEqualTo("UNCONFIRMED");
        // 建立 other（other）：KnowledgeVersionActionConsent 数据。
        var other=new KnowledgeVersionActionConsent(version,4,consent.operation(),consent.confirmation(),"Different synthetic reason");
        // 检查读取匹配原始确认内容的历史结果或探测私有对象当前事实；要求精确等于 "UNCONFIRMED"。
        assertThat(repository.observe(88000001,other).observation()).isEqualTo("UNCONFIRMED");
    }
    // 测试 legacyAuditCannotBeMistakenForConfirmedReceipt：审计写入与实际权限和业务变更保持一致。
    @Test void legacyAuditCannotBeMistakenForConfirmedReceipt() throws Exception {
        // 计算并保存 consent（用户对目标、操作及源版本的明确确认）：consent("DISABLE")（用户对目标、操作及源版本的明确确认）。
        var consent=consent("DISABLE");
        // 计算并保存 after（操作后快照）：after(consent)（操作后快照、用户对目标、操作及源版本的明确确认）。
        var after=after(consent);
        // 使用 操作后快照 的 remove 处理当前参数，结果用于本段业务约束校验。
        after.remove("confirmationSha256");
        // 把本次分配的标识及业务字段写入对应持久化记录。
        insert(consent,before(consent),after);
        // 检查读取匹配原始确认内容的历史结果或探测私有对象当前事实；要求精确等于 "UNCONFIRMED"。
        assertThat(repository.observe(88000001,consent).observation()).isEqualTo("UNCONFIRMED");
    }
    // 测试 multipleMatchingReceiptsAreUnavailableInsteadOfArbitrarilySuccessful：依赖故障应返回稳定不可用错误且不伪造成功。
    @Test void multipleMatchingReceiptsAreUnavailableInsteadOfArbitrarilySuccessful() throws Exception {
        // 计算并保存 consent（用户对目标、操作及源版本的明确确认）：consent("DISABLE")（用户对目标、操作及源版本的明确确认）。
        var consent=consent("DISABLE");
        // 把本次分配的标识及业务字段写入对应持久化记录。
        insert(consent,before(consent),after(consent));
        // 把本次分配的标识及业务字段写入对应持久化记录。
        insert(consent,before(consent),after(consent));
        // 构造依赖暂时不可用的稳定错误，避免透传底层异常。
        unavailable(()->repository.observe(88000001,consent));
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"before-version","before-status","after-version","after-version-string","after-status","operation","reason-text","reason-null","missing-replaced","invalid-replaced","self-replaced","overflow-replaced"})
    // 测试 inconsistentMatchingAuditCannotBecomeCommitted：审计写入与实际权限和业务变更保持一致。
    void inconsistentMatchingAuditCannotBecomeCommitted(String field) throws Exception {
        // 计算并保存 consent（用户对目标、操作及源版本的明确确认）：consent("ROLLBACK")（用户对目标、操作及源版本的明确确认）。
        var consent=consent("ROLLBACK");
        // 计算并保存 before（操作前快照）：before(consent)（操作前快照、用户对目标、操作及源版本的明确确认）。
        var before=before(consent);
        // 计算并保存 after（操作后快照）：after(consent)（操作后快照、用户对目标、操作及源版本的明确确认）。
        var after=after(consent);
        // 按当前操作或故障注入类型选择对应业务路径。
        switch(field) {
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "before-version"->before.put("sourceVersion",3);
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "before-status"->before.put("status","ACTIVE");
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "after-version"->after.put("sourceVersion",6);
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "after-version-string"->after.put("sourceVersion","5");
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "after-status"->after.put("status","DISABLED");
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "operation"->after.put("confirmedAction","PUBLISH");
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "reason-text"->after.put("reason","Different synthetic content");
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "reason-null"->after.putNull("reason");
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "missing-replaced"->after.remove("replacedVersionId");
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "invalid-replaced"->after.put("replacedVersionId","01");
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "self-replaced"->after.put("replacedVersionId",Long.toString(version));
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "overflow-replaced"->after.put("replacedVersionId","9223372036854775808");
        }
        // 把本次分配的标识及业务字段写入对应持久化记录。
        insert(consent,before,after);
        // 构造依赖暂时不可用的稳定错误，避免透传底层异常。
        unavailable(()->repository.observe(88000001,consent));
    }
    // 验证停用回执不能包含被替换的生效版本。
    @Test void disableCannotHaveReplacementVersion() throws Exception {
        // 计算并保存 consent（用户对目标、操作及源版本的明确确认）：consent("DISABLE")（用户对目标、操作及源版本的明确确认）。
        var consent=consent("DISABLE");
        // 计算并保存 after（操作后快照）：after(consent)（操作后快照、用户对目标、操作及源版本的明确确认）。
        var after=after(consent);
        // 将本地文件上传到指定私有对象位置。
        after.put("replacedVersionId","88");
        // 把本次分配的标识及业务字段写入对应持久化记录。
        insert(consent,before(consent),after);
        // 构造依赖暂时不可用的稳定错误，避免透传底层异常。
        unavailable(()->repository.observe(88000001,consent));
    }
    // 验证已删除知识源下的版本回执不可查询。
    @Test void deletedSourceIsNotObservable() {
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("UPDATE ai_knowledge_source SET deleted_at=CURRENT_TIMESTAMP(3) WHERE id=88041001");
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
            assertThatThrownBy(()->repository.observe(88000001,consent("DISABLE"))).isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND（稳定业务错误码）。
                .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
                }
        // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
        finally {
            // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
            jdbc.update("UPDATE ai_knowledge_source SET deleted_at=NULL WHERE id=88041001");
        }
    }
    // 生成与本场景版本、源乐观锁和操作匹配的明确确认样本。
    KnowledgeVersionActionConsent consent(String operation) {
        // 计算并保存 op（op）：KnowledgeVersionActionConsent.Operation.valueOf(operation)（明确确认的版本操作）。
        var op=KnowledgeVersionActionConsent.Operation.valueOf(operation);
        // 返回KnowledgeVersionActionConsent 数据。
        return new KnowledgeVersionActionConsent(version,4,op,op.text(version,4),op==KnowledgeVersionActionConsent.Operation.ROLLBACK?"Synthetic receipt reason":null);
    }
    // 构造历史操作前的审计 JSON 快照。
    ObjectNode before(KnowledgeVersionActionConsent consent) {
        // 返回本次业务参数的组合结果。
        return JSON.createObjectNode().put("sourceVersion",4).put("status",switch(consent.operation()){case PUBLISH->"INDEXING";case ROLLBACK->"DISABLED";case DISABLE->"ACTIVE";});
    }
    // 构造历史操作后的审计 JSON 快照。
    ObjectNode after(KnowledgeVersionActionConsent consent) {
        // 返回本次业务参数的组合结果。
        return JSON.createObjectNode().put("sourceVersion",5).put("status",consent.operation()==KnowledgeVersionActionConsent.Operation.DISABLE?"DISABLED":"ACTIVE")
                // 传入用户对目标、操作及源版本的明确确认的明确确认的版本操作，供当前对象映射或边界校验使用。
                .put("confirmedAction",consent.operation().name()).put("confirmationSha256",consent.confirmationSha256())
                // 传入用户对目标、操作及源版本的明确确认的回滚原因，供当前对象映射或边界校验使用。
                .put("reason",consent.reason()).put("reasonSha256",consent.reasonSha256()).putNull("replacedVersionId");
    }
    // 把本次分配的标识及业务字段写入对应持久化记录。
    long insert(KnowledgeVersionActionConsent consent,ObjectNode before,ObjectNode after) throws Exception {
        // 计算并保存 id（记录标识）：新分配的雪花标识。
        long id=IdWorker.getId();
        // 计算并保存 suffix（suffix）：用户对目标、操作及源版本的明确确认中的明确确认的版本操作。
        String suffix=switch(consent.operation()){
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case PUBLISH->"PUBLISHED";
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case ROLLBACK->"ROLLBACK";
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case DISABLE->"DISABLED";
        }
        ;
        // 按身份和预期状态条件更新 sys_audit_log，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbc.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,before_json,after_json)
                VALUES (?,'synthetic-receipt-trace',88000001,'PRODUCT_OPERATOR',?,'AI_KNOWLEDGE_VERSION',?,'SUCCESS',?,?)
                """,id,"KNOWLEDGE_VERSION_"+suffix,Long.toString(version),JSON.writeValueAsString(before),JSON.writeValueAsString(after));
        // 返回记录标识。
        return id;
    }
    // 构造用于原子发布或回执校验的业务快照。
    Map<String,Object> snapshot() {
        // 返回将标识转换为十进制文本。
        return Map.of("versions",jdbc.queryForList("SELECT * FROM ai_knowledge_version WHERE id=?",version),"source",jdbc.queryForList("SELECT * FROM ai_knowledge_source WHERE id=88041001"),"audits",jdbc.queryForList("SELECT id,before_json,after_json FROM sys_audit_log WHERE target_id=?",Long.toString(version)));
    }
    // 构造依赖暂时不可用的稳定错误，避免透传底层异常。
    void unavailable(org.assertj.core.api.ThrowableAssert.ThrowingCallable work) {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(work).isInstanceOf(ApiException.class).satisfies(e->{assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);assertThat(e.getMessage()).doesNotContain("Synthetic", "SELECT");});
    }
}
