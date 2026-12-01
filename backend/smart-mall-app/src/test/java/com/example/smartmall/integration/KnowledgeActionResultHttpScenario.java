package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 使用 Mockito 参数匹配和探针 API，控制目标边界的故障时机。
import static org.mockito.Mockito.*;

// 引入 KnowledgeVersionActionConsent 领域类型，表达状态、归属及业务约束。
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent;
// 引入当前Principal，供本集成场景调用或断言。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入测试辅助能力，构造合成数据或固定协议载荷。
import com.example.smartmall.test.KnowledgeActionPayloads;
// 按字段读取响应 JSON，避免把接口载荷转换成生产 DTO。
import com.fasterxml.jackson.databind.JsonNode;
// 使用网络地址类型建立本地应用或模拟服务连接。
import java.net.*;
// 使用 JDK HTTP 客户端发送真实请求并读取响应。
import java.net.http.*;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 表达连接、执行、租约或缓存的时间限制。
import java.time.Duration;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.atomic.*;
// 引入 DataAccessResourceFailureException，为本场景提供所需的运行或测试能力。
import org.springframework.dao.DataAccessResourceFailureException;
// 引入 TransactionSynchronizationManager，为本场景提供所需的运行或测试能力。
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Fourth sequential phase; exact actor/action/consent receipts survive a lost post-commit response. */
// 补充知识动作回执查询场景，验证响应丢失后能确认已提交结果，并检查当前权限、确认载荷与回执绑定。
final class KnowledgeActionResultHttpScenario {
    // 保存共享宿主场景，供后续步骤读取、传递或核对本次业务结果。
    final KnowledgePublicationJourneyHttpIT p;
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> requests = new ArrayList<>();
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final Map<String,Object> facts = new LinkedHashMap<>();
    // 创建原子开关，控制撤权或故障仅在指定调用中触发。
    final AtomicBoolean loseResponse = new AtomicBoolean(true), revokeAfterRead = new AtomicBoolean();
    // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
    final AtomicInteger observations = new AtomicInteger(), verificationReads = new AtomicInteger();
    // 保存本场景参与者或关联标识，供后续跨步骤调用复用。
    long source, version;
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;
    // 保存宿主场景引用，复用已启动的容器、HTTP 客户端与数据库访问。
    KnowledgeActionResultHttpScenario(KnowledgePublicationJourneyHttpIT parent) { p=parent; }

    // 按顺序执行本辅助场景的 HTTP 动作、故障注入和数据库断言，复用宿主已启动的真实依赖。
    void run(long sourceId,String faqOnly) throws Exception {
        // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
        source=sourceId;
        // 查询知识版本的实际数据，供接口结果或业务状态断言使用。
        version=p.jdbc.queryForObject("SELECT id FROM ai_knowledge_version WHERE source_id=? AND status='ACTIVE'",Long.class,source);
        // 调用场景业务接口并保存结果供后续验证。
        int embeddings=KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get(), chats=KnowledgePublicationJourneyHttpIT.CHATS.get();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 核对持久化版本号，确认成功动作推进一次且失败操作回滚版本变更。
            assertThat(sourceVersion()).isEqualTo(11);assertThat(audits()).isEqualTo(11);
            // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
            doAnswer(inv->{assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();verificationReads.incrementAndGet();return inv.callRealMethod();})
                    .when(p.verification).verify(anyString(),anyString(),anyInt(),anyList());
            // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
            doAnswer(inv->{
                // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
                // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
                Object result=inv.callRealMethod();observations.incrementAndGet();
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                if(revokeAfterRead.compareAndSet(true,false))CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
                // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
                return result;
            // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
            }).when(p.actionReceipts).observe(anyLong(),any(KnowledgeVersionActionConsent.class));
            // 保存停用，供后续步骤读取、传递或核对本次业务结果。
            var disable=KnowledgeActionPayloads.body(version,"disable",11);
            // 通过回执查询接口观察知识版本动作结果，处理响应丢失后的结果确认。
            lookup("not-yet-observed-does-not-mean-failed","disable",p.operator,disable,200,"UNCONFIRMED");
            // 通过回执查询接口观察知识版本动作结果，处理响应丢失后的结果确认。
            lookup("anonymous-result-denied","disable",null,disable,401,null);
            // 通过回执查询接口观察知识版本动作结果，处理响应丢失后的结果确认。
            lookup("faq-role-cannot-read-publication-receipt","disable",faqOnly,disable,403,null);
            // 调用应被拒绝的业务路径，检查权限或状态约束，预期 400（请求校验失败）。
            call("query-actor-override-denied","disable/result?actorId=924003",p.operator,disable,400);
            // 调用应被拒绝的业务路径，检查权限或状态约束，预期 400（请求校验失败）。
            call("unknown-json-field-denied","disable/result",p.operator,Map.of("expectedSourceVersion",11,"confirmation",disable.get("confirmation"),"actorId",924003),400);
            // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
            p.jdbc.execute("CREATE TRIGGER reject_knowledge_result_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.target_type='AI_KNOWLEDGE_VERSION' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic result audit rejection'; END IF; END");
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try {
                // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
                call("rejected-audit-does-not-commit","disable",p.operator,disable,503);
                // 通过回执查询接口观察知识版本动作结果，处理响应丢失后的结果确认。
                lookup("rolled-back-action-is-unconfirmed","disable",p.operator,disable,200,"UNCONFIRMED");
                // 核对持久化版本号，确认成功动作推进一次且失败操作回滚版本变更。
                assertThat(sourceVersion()).isEqualTo(11);assertThat(audits()).isEqualTo(11);
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            } finally {p.jdbc.execute("DROP TRIGGER reject_knowledge_result_audit");}
            // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
            doAnswer(inv->{
                // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
                Object result=inv.callRealMethod();
                // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
                if(loseResponse.compareAndSet(true,false)) {
                    // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
                    // 核对CompletableFuture与预期一致，检查业务状态或持久化结果是否按约定变化。
                    assertThat(CompletableFuture.supplyAsync(this::sourceVersion).get(5,TimeUnit.SECONDS)).isEqualTo(12);
                    // 核对CompletableFuture与预期一致，检查业务状态或持久化结果是否按约定变化。
                    assertThat(CompletableFuture.supplyAsync(this::audits).get(5,TimeUnit.SECONDS)).isEqualTo(12);
                    // 把故障转换为明确异常向上传递，让当前路径不能被当成成功结果。
                    throw new DataAccessResourceFailureException("synthetic response acknowledgement lost after committed publication transaction");
                }
                // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
                return result;
            // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
            }).when(p.publication).disable(anyLong(),anyInt(),any(CurrentPrincipal.class),any(KnowledgeVersionActionConsent.class));
            // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
            call("committed-disable-response-lost","disable",p.operator,disable,503);
            // 核对持久化版本号，确认成功动作推进一次且失败操作回滚版本变更。
            assertThat(loseResponse).isFalse();assertThat(sourceVersion()).isEqualTo(12);assertThat(p.state(version)).isEqualTo("DISABLED");
            // 保存首次请求结果，供后续步骤读取、传递或核对本次业务结果。
            var first=lookup("exact-original-disable-commit-proven","disable",p.operator,disable,200,"COMMITTED");
            // 核对 JSON 中的回执 / 调用结果 / 知识源标识版本，确认实际业务数据符合本场景的期望值。
            assertThat(first.path("receipt").path("result").path("sourceVersion").asInt()).isEqualTo(12);
            // 核对 JSON 中的回执 / 调用结果 / 状态，确认实际业务数据符合本场景的期望值。
            assertThat(first.path("receipt").path("result").path("status").asText()).isEqualTo("DISABLED");
            // 提交过期版本或冲突输入，验证乐观锁及幂等约束，预期 409（状态或版本冲突）。
            call("old-mutation-retry-still-conflicts","disable",p.operator,disable,409);
            // 调用场景业务接口并保存结果供后续验证。
            var rollback=KnowledgeActionPayloads.body(version,"rollback",12);rollback.put("reason","  合成结果核实\r\n恢复当前资料 😀  ");
            // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            call("later-confirmed-rollback","rollback",p.operator,rollback,200);
            // 保存历史，供后续步骤读取、传递或核对本次业务结果。
            var historical=lookup("historical-commit-distinct-from-current-active","disable",p.operator,disable,200,"COMMITTED");
            // 核对 JSON 中的回执 / 回执，确认实际业务数据符合本场景的期望值。
            assertThat(historical.path("receipt")).isEqualTo(first.path("receipt"));
            // 核对 JSON 中的观测到的知识版本标识版本状态 / 观测到的知识版本标识知识源版本，确认实际业务数据符合本场景的期望值。
            assertThat(historical.path("observedVersionStatus").asText()).isEqualTo("ACTIVE");assertThat(historical.path("observedSourceVersion").asInt()).isEqualTo(13);
            // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            lookup("normalized-reason-matches-original","rollback",p.operator,Map.of("expectedSourceVersion",12,"confirmation",rollback.get("confirmation"),"reason","合成结果核实\n恢复当前资料 😀"),200,"COMMITTED");
            // 调用场景业务接口并保存结果供后续验证。
            var different=new LinkedHashMap<>(rollback);different.put("reason","Different synthetic reason");
            // 通过回执查询接口观察知识版本动作结果，处理响应丢失后的结果确认。
            lookup("other-reason-cannot-borrow-receipt","rollback",p.operator,different,200,"UNCONFIRMED");
            // 调用/auth/login 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            String admin=p.data(p.call("result-admin-login","POST","/auth/login",null,Map.of("account","knowledge_authority_admin","password",KnowledgePublicationJourneyHttpIT.PASSWORD),200,null)).path("accessToken").asText();
            // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
            requests.add(Map.of("case","admin-login","status",200));
            // 通过回执查询接口观察知识版本动作结果，处理响应丢失后的结果确认。
            lookup("administrator-cannot-borrow-other-actor-receipt","disable",admin,disable,200,"UNCONFIRMED");
            // 撤销当前参与者的数据库授权，后续使用同一令牌检查即时拒绝。
            revoke();
            // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
            try {lookup("warm-current-grant-revoked","disable",p.operator,disable,403,null);}finally{restore();}
            // 通过回执查询接口观察知识版本动作结果，处理响应丢失后的结果确认。
            lookup("current-grant-restored","disable",p.operator,disable,200,"COMMITTED");
            // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
            revokeAfterRead.set(true);
            // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
            try {lookup("real-read-then-committed-revocation-withholds-receipt","disable",p.operator,disable,403,null);assertThat(revokeAfterRead).isFalse();}finally{restore();}
            // 通过回执查询接口观察知识版本动作结果，处理响应丢失后的结果确认。
            lookup("read-after-restoration-proves-unchanged-receipt","disable",p.operator,disable,200,"COMMITTED");
            // 保存操作前的基准状态，后续比较拒绝、重试或重复请求是否产生额外变化。
            var beforeOutage=snapshot();
            // 以自动关闭资源的方式执行当前操作，结束时释放数据库连接、HTTP 交换或输入流。
            try(var heldFirst=p.jdbc.getDataSource().getConnection();var heldSecond=p.jdbc.getDataSource().getConnection();var heldThird=p.jdbc.getDataSource().getConnection();var heldFourth=p.jdbc.getDataSource().getConnection()) {
                // 在依赖不可用时调用，确认安全拒绝而不使用过时授权，预期 503（依赖不可用）。
                var response=call("unavailable-database-is-not-unconfirmed","disable/result",p.operator,disable,503);
                // 核对HTTP 响应的数量、字段或状态约束，验证当前场景的业务结果。
                assertThat(response.body()).doesNotContain("UNCONFIRMED","COMMITTED","HikariPool","SQLTransientConnectionException");
            }
            // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(snapshot()).isEqualTo(beforeOutage);
            // 通过回执查询接口观察知识版本动作结果，处理响应丢失后的结果确认。
            lookup("database-restored-original-receipt-still-visible","disable",p.operator,disable,200,"COMMITTED");
            // 核对持久化版本号，确认成功动作推进一次且失败操作回滚版本变更。
            assertThat(sourceVersion()).isEqualTo(13);assertThat(audits()).isEqualTo(13);
            // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
            assertThat(verificationReads).hasValue(1);assertThat(KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get()).isEqualTo(embeddings);assertThat(KnowledgePublicationJourneyHttpIT.CHATS.get()).isEqualTo(chats);
            // 把知识源标识版本、乐观锁版本Audits、newSuccessfulActions写入校验报告，供统一验收核对。
            facts.put("sourceVersion",13);facts.put("versionAudits",13);facts.put("newSuccessfulActions",2);facts.put("newModelHttpCalls",0);facts.put("verificationReadsForMutationOnly",verificationReads.get());facts.put("repositoryObservationsWithoutSqlTransaction",observations.get());facts.put("lostResponseAfterCommitVerifiedByIndependentConnection",true);facts.put("receiptQueriesChangeNoVersionSourceOrAudit",true);facts.put("historicalReceiptSurvivesLaterAction",true);facts.put("readAfterRevocationWithheld",true);facts.put("databaseOutageNeverBecomesUnconfirmed",true);
            // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
            completed=true;
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {
            // 恢复数据库授权，验证系统能够从拒绝或依赖故障中恢复。
            restore();
            // 将探针关联到目标真实方法，或撤去故障桩恢复该方法的正常实现。
            doCallRealMethod().when(p.publication).disable(anyLong(),anyInt(),any(CurrentPrincipal.class),any(KnowledgeVersionActionConsent.class));
            // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
            doCallRealMethod().when(p.actionReceipts).observe(anyLong(),any(KnowledgeVersionActionConsent.class));
            // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
            doCallRealMethod().when(p.verification).verify(anyString(),anyString(),anyInt(),anyList());
            // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
            var output=Path.of("target/gates/knowledge-action-result-http.json");Files.createDirectories(output.toAbsolutePath().getParent());
            // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
            KnowledgePublicationJourneyHttpIT.JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,"scope","Fourth sequential real HTTP phase, already committed MySQL transaction with injected post-commit response loss, exact actor/consent audit observation and later state changes","limitations","Controlled response failure, not OS death or arbitrary transaction commit uncertainty. UNCONFIRMED never proves non-commit. No automatic mutation replay, production provider, multi-instance or browser acceptance."));
        }
    }
    // 通过回执查询接口观察知识版本动作结果，处理响应丢失后的结果确认。
    JsonNode lookup(String name,String operation,String token,Object body,int status,String observation) throws Exception {
        // 调用/result 接口并保存结果供后续验证。
        var before=snapshot();int esReads=verificationReads.get();var response=call(name,operation+"/result",token,body,status);
        // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(snapshot()).isEqualTo(before);assertThat(verificationReads.get()).isEqualTo(esReads);
        // 保存业务数据节点，供后续步骤读取、传递或核对本次业务结果。
        var data=p.data(response);
        // 根据当前状态或故障开关选择处理分支，覆盖成功与拒绝条件。
        if(observation!=null) {
            // 核对 JSON 中的observation，确认实际业务数据符合本场景的期望值。
            assertThat(data.path("observation").asText()).isEqualTo(observation);
            // 核对 JSON 中的回执，确认实际业务数据符合本场景的期望值。
            if(observation.equals("UNCONFIRMED"))assertThat(data.path("receipt").isNull()).isTrue();
            // 核对That，把接口表现与数据库或事件流中的实际事实相互验证。
            else assertThat(data.path("receipt").path("auditId").asText()).matches("[1-9][0-9]*");
        // 核对HTTP 响应的数量、字段或状态约束，验证当前场景的业务结果。
        }else assertThat(response.body()).doesNotContain("auditId","recordedAt","COMMITTED");
        // 返回业务数据节点，供调用方继续业务验证。
        return data;
    }
    // 统一构造 HTTP 请求、附加身份与请求体，并校验响应和记录观测结果。 参数依次提供场景名称、访问令牌、请求或响应体、状态。
    HttpResponse<String> call(String name,String action,String token,Object body,int status) throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+p.port+"/api/v1/admin/knowledge/versions/"+version+"/"+action))
                .timeout(Duration.ofSeconds(20)).header("Origin","http://localhost:5173").header("Content-Type","application/json");
        // 仅有令牌时附加认证头，空令牌保留匿名路径。
        if(token!=null)request.header("Authorization","Bearer "+token);
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=p.http.send(request.POST(HttpRequest.BodyPublishers.ofString(KnowledgePublicationJourneyHttpIT.JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(status);
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(status==200)assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain(KnowledgePublicationJourneyHttpIT.PASSWORD,"jdbc:","synthetic result audit rejection","合成结果核实","reasonSha256","confirmationSha256");return response;
    }
    // 核对消息保存的请求标识、轮次或历史证据，确认后续状态转换不改写快照。
    Map<String,Object> snapshot() {return Map.of("versions",p.jdbc.queryForList("SELECT id,status,published_by,published_at,disabled_at,updated_at FROM ai_knowledge_version WHERE source_id=? ORDER BY id",source),"source",p.jdbc.queryForList("SELECT version,status,updated_at FROM ai_knowledge_source WHERE id=?",source),"audits",audits());}
    // 读取知识源的乐观锁版本，验证每次动作仅按预期推进一次。
    int sourceVersion(){return p.jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?",Integer.class,source);}
    // 统计或读取本场景审计记录，验证动作与审计原子提交。
    int audits(){return p.jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION'",Integer.class);}
    // 在数据库中撤销被测参与者的授权，用于确认旧 JWT 不能保留已失效权限。
    void revoke(){p.jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission x ON x.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND x.permission_code='knowledge:manage'");}
    // 恢复本场景撤销的数据库授权，让后续恢复路径可以继续验证。
    void restore(){p.jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,x.id FROM sys_role r JOIN sys_permission x ON x.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
}
