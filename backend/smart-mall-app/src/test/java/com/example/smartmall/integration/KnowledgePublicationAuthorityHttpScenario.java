package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 使用 Mockito 参数匹配和探针 API，控制目标边界的故障时机。
import static org.mockito.Mockito.*;
// 按字段读取响应 JSON，避免把接口载荷转换成生产 DTO。
import com.fasterxml.jackson.databind.JsonNode;
// 构造指向随机端口的本地 HTTP 地址。
import java.net.URI;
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
// 引入 TransactionSynchronizationManager，为本场景提供所需的运行或测试能力。
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Extends the real indexed FAQ journey with current-authority and transaction faults. */
// 补充知识发布授权场景，验证角色变化、并发撤权、审计失败及事务回滚不会提交无权操作。
final class KnowledgePublicationAuthorityHttpScenario {
    // 保存共享宿主场景，供后续步骤读取、传递或核对本次业务结果。
    final KnowledgePublicationJourneyHttpIT p;
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final Map<String,Object> facts=new LinkedHashMap<>();
    // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
    final AtomicInteger verificationReads=new AtomicInteger();
    // 创建原子开关，控制撤权或故障仅在指定调用中触发。
    final AtomicBoolean revokeAfterVerification=new AtomicBoolean();
    // 保存本场景参与者或关联标识，供后续跨步骤调用复用。
    long kb,source;
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;
    // 保存宿主场景引用，复用已启动的容器、HTTP 客户端与数据库访问。
    KnowledgePublicationAuthorityHttpScenario(KnowledgePublicationJourneyHttpIT parent){p=parent;}

    // 按顺序执行本辅助场景的 HTTP 动作、故障注入和数据库断言，复用宿主已启动的真实依赖。
    void run(long versionId,long sourceId,String faqOnly)throws Exception {
        // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
        kb=versionId;source=sourceId;
        // 仅在前述场景断言全部通过后标记完成，避免中断执行被误判成功。
        try {execute(faqOnly);completed=true;}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally {
            // 恢复数据库授权，验证系统能够从拒绝或依赖故障中恢复。
            restore();
            // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
            doCallRealMethod().when(p.verification).verify(anyString(),anyString(),anyInt(),anyList());
            // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
            doCallRealMethod().when(p.lifecycle).currentPublisherRole(anyLong());
            // 确定本场景的报告或夹具路径，将测试证据保存到指定位置。
            var output=Path.of("target/gates/knowledge-publication-authority-http.json");
            // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
            Files.createDirectories(output.toAbsolutePath().getParent());
            // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
            KnowledgePublicationJourneyHttpIT.JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of(
                    "completed",completed,"requests",requests,"facts",facts,
                    "scope","Current B08 authority around real ES verification and final source/version/audit transaction, extending the preceding FAQ journey",
                    "limitations","Synthetic local models and one real indexed FAQ version; separate-thread grant faults and audit trigger, not arbitrary distributed revocation or production quality/SLA."));
        }
    }
    // 执行给定动作并记录结果，验证发布动作在当前权限和事务边界内完成。
    void execute(String faqOnly)throws Exception {
        // 准备合成账号、角色和业务夹具，使后续场景从固定状态开始。
        seed();
        // 通过真实登录取得管理员身份，后续持续复用该令牌检验授权变化。
        String admin=login("knowledge_authority_admin"),service=login("knowledge_authority_service"),customer=login("knowledge_authority_customer");
        // 调用场景业务接口并保存结果供后续验证。
        int embeddings=KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get(),chats=KnowledgePublicationJourneyHttpIT.CHATS.get();
        // 核对持久化版本号，确认成功动作推进一次且失败操作回滚版本变更。
        assertThat(sourceVersion()).isEqualTo(3);assertThat(audits()).isEqualTo(3);
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            // 先执行仓储或服务的真实实现，保存结果供最终返回，同时允许在返回前注入撤权。
            Object result=inv.callRealMethod();verificationReads.incrementAndGet();
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if(revokeAfterVerification.compareAndSet(true,false)) {
                // 核对调用结果与预期一致，检查业务状态或持久化结果是否按约定变化。
                assertThat(result).isEqualTo(true);
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            }
            // 原样返回真实方法的结果，使探针只改变撤权时机，不改变业务返回值。
            return result;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(p.verification).verify(anyString(),anyString(),anyInt(),anyList());
        // 不携带身份调用，检查匿名访问边界，预期 401（未认证）。
        action("anonymous-publish",kb,"publish",3,null,401);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(String operation:List.of("publish","rollback","disable")) {
            // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
            action("faq-only-"+operation,kb,operation,3,faqOnly,403);
            // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
            action("knowledge-granted-service-cannot-publish-"+operation,kb,operation,3,service,403);
            // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
            action("wrong-role-with-grant-"+operation,kb,operation,3,customer,403);
        }
        // 保存操作前的基准状态，后续比较拒绝、重试或重复请求是否产生额外变化。
        var before=snapshot();
        // 撤销当前参与者的数据库授权，后续使用同一令牌检查即时拒绝。
        revoke();
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        try {for(String operation:List.of("publish","rollback","disable"))action("warm-jwt-revoked-"+operation,kb,operation,3,p.operator,403);}
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        finally {restore();}
        // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(snapshot()).isEqualTo(before);assertThat(audits()).isEqualTo(3);
        // 直接改变测试用户的测试状态，构造并发修改、过期或业务前提变化。
        p.jdbc.update("UPDATE sys_user SET status='DISABLED' WHERE id=924003");
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        try {action("warm-user-disabled",kb,"disable",3,p.operator,403);}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally {p.jdbc.update("UPDATE sys_user SET status='ACTIVE' WHERE id=924003");}
        // 直接改变角色定义的测试状态，构造并发修改、过期或业务前提变化。
        p.jdbc.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='PRODUCT_OPERATOR'");
        // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
        try {action("warm-role-disabled",kb,"disable",3,p.operator,403);}
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        finally {p.jdbc.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='PRODUCT_OPERATOR'");}
        // 断言verificationReads为零，确认失败或拒绝路径没有额外副作用。
        assertThat(verificationReads.get()).isZero();
        // 调用缺失对象分支，验证授权检查与不存在响应的顺序，预期 404（资源不存在或不可见）。
        action("missing-version",9999999,"disable",3,admin,404);
        // 提交不合法输入，验证请求或业务校验，预期 400（请求校验失败）。
        action("invalid-source-counter",kb,"disable",Integer.MAX_VALUE,admin,400);
        // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
        p.jdbc.execute("CREATE TRIGGER reject_knowledge_publication_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.target_type='AI_KNOWLEDGE_VERSION' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic publication audit rejection'; END IF; END");
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用场景业务接口并保存结果供后续验证，预期 503（依赖不可用）。
            action("audit-rejection-rolls-back-disable",kb,"disable",3,p.operator,503);
            // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(snapshot()).isEqualTo(before);assertThat(audits()).isEqualTo(3);
        // 在异常与正常结束时都执行必要的资源释放或状态复位。
        } finally {p.jdbc.execute("DROP TRIGGER reject_knowledge_publication_audit");}
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        accepted(action("disable-after-audit-restored",kb,"disable",3,p.operator,200),"KNOWLEDGE_VERSION_DISABLED","PRODUCT_OPERATOR",4);
        // 保存停用后的结果，供后续步骤读取、传递或核对本次业务结果。
        var disabled=snapshot();
        // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
        revokeAfterVerification.set(true);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
            action("committed-revoke-after-real-es-verification",kb,"rollback",4,p.operator,403);
            // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(snapshot()).isEqualTo(disabled);assertThat(audits()).isEqualTo(4);
        // 无论前一步成功还是失败都恢复数据库授权，避免影响后续恢复检查。
        } finally {restore();}
        // 创建原子开关，控制撤权或故障仅在指定调用中触发。
        var calls=new AtomicInteger();var once=new AtomicBoolean(true);
        // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
        doAnswer(inv -> {
            // 用原子开关保证本次撤权或故障只注入一次，让授权恢复后的请求可以正常执行。
            if(calls.incrementAndGet()==3&&once.compareAndSet(true,false)) {
                // 确认当前是否处于真实事务中，使独立撤权与业务回滚的时序符合测试设计。
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
                // 核对持久化版本号，确认成功动作推进一次且失败操作回滚版本变更。
                assertThat(p.state(kb)).isEqualTo("ACTIVE");assertThat(sourceVersion()).isEqualTo(5);
                // 在独立线程撤销权限并等待提交完成，使业务事务的最终授权检查看到已失效权限。
                CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);
            }
            // 先执行仓储或服务的真实实现，让故障发生在真实业务操作已经到达的边界。
            return inv.callRealMethod();
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }).when(p.lifecycle).currentPublisherRole(anyLong());
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用场景业务接口并保存结果供后续验证，预期 403（当前权限不足）。
            action("committed-revoke-after-version-write",kb,"rollback",4,p.operator,403);
            // 核对仅触发一次的故障开关与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(once.get()).isFalse();assertThat(snapshot()).isEqualTo(disabled);assertThat(audits()).isEqualTo(4);
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        } finally {restore();doCallRealMethod().when(p.lifecycle).currentPublisherRole(anyLong());}
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        accepted(action("administrator-rollback-after-revocation",kb,"rollback",4,admin,200),"KNOWLEDGE_VERSION_ROLLBACK","PLATFORM_ADMIN",5);
        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        var pool=Executors.newFixedThreadPool(2);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
            var a=pool.submit(()->action("concurrent-disable-a",kb,"disable",5,p.operator,200,409));
            // 调用场景业务接口并保存结果供后续验证，预期 409（状态或版本冲突）。
            var b=pool.submit(()->action("concurrent-disable-b",kb,"disable",5,p.operator,200,409));
            // 在限定时间内等待异步结果，使权限撤销或并发提交完成后再继续断言。
            var first=a.get(20,TimeUnit.SECONDS);var second=b.get(20,TimeUnit.SECONDS);
            // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
            assertThat(List.of(first.statusCode(),second.statusCode())).containsExactlyInAnyOrder(200,409);
            // 验证已接受动作返回的业务字段及落库结果。
            accepted(first.statusCode()==200?first:second,"KNOWLEDGE_VERSION_DISABLED","PRODUCT_OPERATOR",6);
        // 无论场景是否成功都关闭执行器，释放测试线程。
        } finally {pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
        // 恢复授权或依赖后重试，确认正常业务能力恢复，预期 200（成功返回业务结果）。
        accepted(action("administrator-restores-active-version",kb,"rollback",6,admin,200),"KNOWLEDGE_VERSION_ROLLBACK","PLATFORM_ADMIN",7);
        // 提交过期版本或冲突输入，验证乐观锁及幂等约束，预期 409（状态或版本冲突）。
        action("stale-source-version-conflict",kb,"disable",6,admin,409);
        // 保存业务接口路径，供后续步骤读取、传递或核对本次业务结果。
        String path="/admin/platform/audit-logs?targetType=AI_KNOWLEDGE_VERSION&limit=20";
        // 调用场景业务接口并保存结果供后续验证，预期 200（成功返回业务结果）。
        var auditRows=data(call("administrator-audit-query","GET",path,admin,null,200));
        // 核对 JSON 中的业务明细，确认实际业务数据符合本场景的期望值。
        assertThat(auditRows.path("items").size()).isEqualTo(7);
        // 使用不具备所需角色的身份调用，检查越权拒绝，预期 403（当前权限不足）。
        call("customer-service-audit-denied","GET",path,service,null,403);
        // 核对持久化版本号，确认成功动作推进一次且失败操作回滚版本变更。
        assertThat(sourceVersion()).isEqualTo(7);assertThat(p.state(kb)).isEqualTo("ACTIVE");assertThat(audits()).isEqualTo(7);
        // 核对verificationReads与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(verificationReads.get()).isEqualTo(4);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get()).isEqualTo(embeddings);
        // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
        assertThat(KnowledgePublicationJourneyHttpIT.CHATS.get()).isEqualTo(chats);
        // 核对共享宿主场景与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(p.es.count(r -> r.index(p.indexes.configuredContract().physicalIndexName())).count()).isEqualTo(1);
        // 断言数据库事实：统计知识分块的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(p.jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_chunk WHERE knowledge_version_id=?",Integer.class,kb)).isEqualTo(1);
        // 断言数据库事实：统计消息引用快照的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(p.jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation WHERE knowledge_version_id=?",Integer.class,kb)).isEqualTo(2);
        // 把newSuccessfulActions、new审计记录行数、总数版本Audits写入校验报告，供统一验收核对。
        facts.putAll(Map.of("newSuccessfulActions",4,"newAuditRows",4,"totalVersionAudits",7,"finalSourceVersion",7,
                "realVerificationReads",4,"postVerificationRevocationBlocked",true,"postWriteRevocationRolledBack",true,
                "newEmbeddingHttpCalls",0,"newChatHttpCalls",0,"persistedCitations",2));
        // 把最终版本状态、ACTIVE、物理索引名EsDocuments写入校验报告，供统一验收核对。
        facts.put("finalVersionStatus","ACTIVE");facts.put("physicalEsDocuments",1);facts.put("concurrentAccepted",1);facts.put("concurrentConflicts",1);
        // 把temporalScope写入校验报告，供统一验收核对。
        facts.put("temporalScope","Preceding journey27HTTP ended sourceVersion3/audits3 with one ACTIVE and2 citations. This authority phase adds4 successful actions/audits andends sourceVersion7/audits7; old snapshot remains phase-local.");
        // 把fixtures写入校验报告，供统一验收核对。
        facts.put("fixtures",List.of("real JWT operator warmed by preceding journey; explicit CS knowledge grant remains insufficient for B08",
                "synthetic admin also has CUSTOMER role, audit selects current PLATFORM_ADMIN rather than cached sort order",
                "audit-rejection trigger removed; role/grant/user fault states restored",
                "real ES verification delegate invoked outside SQL transaction; separate-thread committed permission deletion",
                "third authority read occurs after actual version/source updates, then transaction rolls back"));
    }
    // 验证已接受动作返回的业务字段及落库结果。
    void accepted(HttpResponse<String> response,String action,String role,int version)throws Exception {
        // 解析 JSON 并保存响应根节点，供后续读取业务字段或构造断言。
        var root=KnowledgePublicationJourneyHttpIT.JSON.readTree(response.body());
        // 核对 JSON 中的业务数据节点 / 知识源标识版本，确认实际业务数据符合本场景的期望值。
        assertThat(root.path("data").path("sourceVersion").asInt()).isEqualTo(version);
        // 查询操作审计日志的实际数据，供接口结果或业务状态断言使用。
        var row=p.jdbc.queryForMap("SELECT actor_role_code,trace_id,JSON_EXTRACT(after_json,'$.sourceVersion') AS source_version FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION' AND target_id=? AND action_code=? ORDER BY id DESC LIMIT 1",Long.toString(kb),action);
        // 核对 JSON 中的链路标识，确认实际业务数据符合本场景的期望值。
        assertThat(row.get("actor_role_code")).isEqualTo(role);assertThat(row.get("trace_id")).isEqualTo(root.path("traceId").asText());
        // 核对数据库记录与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(row.get("source_version").toString()).isEqualTo(Integer.toString(version));
    }
    // 核对消息保存的请求标识、轮次或历史证据，确认后续状态转换不改写快照。
    List<Map<String,Object>> snapshot(){return p.jdbc.queryForList("SELECT v.status,v.published_by,v.published_at,v.disabled_at,v.updated_at,s.version,s.updated_at AS source_updated FROM ai_knowledge_version v JOIN ai_knowledge_source s ON s.id=v.source_id WHERE v.id=?",kb);}
    // 读取知识源的乐观锁版本，验证每次动作仅按预期推进一次。
    int sourceVersion(){return p.jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?",Integer.class,source);}
    // 统计或读取本场景审计记录，验证动作与审计原子提交。
    int audits(){return p.jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION' AND target_id=?",Integer.class,Long.toString(kb));}
    // 在数据库中撤销被测参与者的授权，用于确认旧 JWT 不能保留已失效权限。
    void revoke(){p.jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission permission ON permission.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND permission.permission_code='knowledge:manage'");}
    // 恢复本场景撤销的数据库授权，让后续恢复路径可以继续验证。
    void restore(){p.jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,permission.id FROM sys_role r JOIN sys_permission permission ON permission.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    // 写入当前场景需要的合成用户、授权和业务数据，为后续断言建立固定起点。
    void seed(){
        // 保存密码或内容摘要，供后续步骤读取、传递或核对本次业务结果。
        String hash=p.passwords.encode(KnowledgePublicationJourneyHttpIT.PASSWORD);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var row:Map.of(995001L,"knowledge_authority_admin",995002L,"knowledge_authority_service",995003L,"knowledge_authority_customer").entrySet())
            // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
            p.jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (?,?,?,'Synthetic authority','ACTIVE')",row.getKey(),row.getValue(),hash);
        // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
        for(var row:Map.of(995001L,"PLATFORM_ADMIN",995002L,"CUSTOMER_SERVICE",995003L,"CUSTOMER").entrySet())
            // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
            p.jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",row.getKey(),row.getValue());
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        p.jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 995001,id FROM sys_role WHERE role_code='CUSTOMER'");
        // 插入角色定义夹具，建立本场景需要的关联关系和初始状态。
        p.jdbc.update("INSERT INTO sys_role(id,role_code,role_name,status) VALUES (995010,'KNOWLEDGE_AUTHORITY_FIXTURE','Synthetic grant','ACTIVE')");
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        p.jdbc.update("INSERT INTO sys_user_role(user_id,role_id) VALUES (995002,995010),(995003,995010)");
        // 写入角色与权限关联，恢复或准备场景需要的数据库授权。
        p.jdbc.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 995010,id FROM sys_permission WHERE permission_code='knowledge:manage'");
    }
    // 调用真实登录接口并提取访问令牌，后续请求通过该 JWT 表明身份。 参数依次提供登录账号。
    String login(String account)throws Exception{return data(call("login","POST","/auth/login",null,Map.of("account",account,"password",KnowledgePublicationJourneyHttpIT.PASSWORD),200)).path("accessToken").asText();}
    // 封装操作的业务调用与数据读取，供场景组合真实接口并检查响应。
    HttpResponse<String> action(String name,long id,String action,int version,String token,int... expected)throws Exception{return call(name,"POST","/admin/knowledge/versions/"+id+"/"+action,token,com.example.smartmall.test.KnowledgeActionPayloads.body(Long.toString(id),action,version),expected);}
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return KnowledgePublicationJourneyHttpIT.JSON.readTree(response.body()).path("data");}
    // 统一构造 HTTP 请求、附加身份与请求体，并校验响应和记录观测结果。 参数依次提供场景名称、HTTP 方法、业务接口路径、访问令牌、请求或响应体、预期状态码。
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int... expected)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+p.port+"/api/v1"+path)).timeout(Duration.ofSeconds(20));
        // 仅有令牌时附加认证头，空令牌保留匿名路径；提供测试来源，经过跨域或访客写入检查。
        if(token!=null)request.header("Authorization","Bearer "+token);if(!method.equals("GET"))request.header("Origin","http://localhost:5173");
        // 声明 JSON 请求体格式。
        if(body!=null)request.header("Content-Type","application/json");
        // 经真实 HTTP 连接发送请求，读取状态、响应头和正文供场景断言。
        var response=p.http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(KnowledgePublicationJourneyHttpIT.JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isIn(Arrays.stream(expected).boxed().toList());
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(response.statusCode()<300&&path.startsWith("/admin/knowledge/versions/"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 断言响应不泄露密码、数据库细节或外部服务私有诊断内容。
        assertThat(response.body()).doesNotContain(KnowledgePublicationJourneyHttpIT.PASSWORD,"password_hash","jdbc:","synthetic publication audit rejection","SIGNAL SQLSTATE");
        // 返回本步骤取得的结果，供调用方继续核对业务数据或执行最终权限检查。
        return response;
    }
}
