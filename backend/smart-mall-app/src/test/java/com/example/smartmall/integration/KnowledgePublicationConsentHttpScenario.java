package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 使用 Mockito 参数匹配和探针 API，控制目标边界的故障时机。
import static org.mockito.Mockito.*;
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
// 使用时间类型表达 UTC 时间、超时、TTL 与租约期限。
import java.time.*;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.atomic.*;
// 引入 TransactionSynchronizationManager，为本场景提供所需的运行或测试能力。
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Third phase: real second FAQ/index version, explicit consent and transactional reason audit. */
// 补充发布意图确认场景，验证版本、动作、原因和替换目标绑定，并核对审计及 OpenAPI 契约。
final class KnowledgePublicationConsentHttpScenario {
    // 保存共享宿主场景，供后续步骤读取、传递或核对本次业务结果。
    final KnowledgePublicationJourneyHttpIT p;
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    final Map<String,Object> facts=new LinkedHashMap<>();
    // 创建线程安全计数器，统计实际模型、预算或故障调用次数。
    final AtomicInteger verificationReads=new AtomicInteger();
    // 保存本场景参与者或关联标识，供后续跨步骤调用复用。
    long original,source,newer;
    // 保存管理员令牌，供后续步骤读取、传递或核对本次业务结果。
    String admin;
    // 记录本场景是否完整通过，生成报告时区分中途失败与已完成验证。
    boolean completed;
    // 保存宿主场景引用，复用已启动的容器、HTTP 客户端与数据库访问。
    KnowledgePublicationConsentHttpScenario(KnowledgePublicationJourneyHttpIT parent){p=parent;}
    // 按顺序执行本辅助场景的 HTTP 动作、故障注入和数据库断言，复用宿主已启动的真实依赖。
    void run(long kb,long sourceId,String faq,String author,String reviewer)throws Exception {
        // 更新当前场景的业务标识或状态，供下一步请求绑定最新事实。
        original=kb;source=sourceId;
        // 调用场景业务接口并保存结果供后续验证。
        int embeddings=KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get(),chats=KnowledgePublicationJourneyHttpIT.CHATS.get();
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
            doAnswer(inv->{assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();verificationReads.incrementAndGet();return inv.callRealMethod();}).when(p.verification).verify(anyString(),anyString(),anyInt(),anyList());
            // 调用/auth/login 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            admin=data(call("login","POST","/auth/login",null,Map.of("account","knowledge_authority_admin","password",KnowledgePublicationJourneyHttpIT.PASSWORD),200)).path("accessToken").asText();
            // 核对持久化版本号，确认成功动作推进一次且失败操作回滚版本变更。
            assertThat(version()).isEqualTo(7);assertThat(audits()).isEqualTo(7);verifyPriorAudits();verifyOpenApi();
            // 遍历本场景的输入或并发任务，对每项应用同一业务校验。
            for(String action:List.of("publish","rollback","disable")){
                // 保留原始 HTTP 响应，便于检查状态码、响应头或完整事件流。
                raw("missing-confirmation-"+action,original,action,"{\"expectedSourceVersion\":7}",400);
                // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
                var wrong=payload(original,action,7);wrong.put("confirmation",action.toUpperCase(Locale.ROOT)+"_KNOWLEDGE_VERSION:"+(original+1)+":7");sendAction("wrong-target-confirmation-"+action,original,action,p.operator,wrong,400);
                // 把合成业务数据序列化为 JSON，作为后续请求或模拟响应。
                String valid=KnowledgePublicationJourneyHttpIT.JSON.writeValueAsString(payload(original,action,7));raw("duplicate-field-"+action,original,action,valid.replaceFirst("\\{","{\"expectedSourceVersion\":7,"),400);
                // 保留原始 HTTP 响应，便于检查状态码、响应头或完整事件流。
                raw("trailing-value-"+action,original,action,valid+" {}",400);
            }
            // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
            var unexpected=payload(original,"rollback",7);unexpected.put("actorId",995001);sendAction("client-actor-override-denied",original,"rollback",p.operator,unexpected,400);
            // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
            var empty=payload(original,"rollback",7);empty.put("reason","  ");sendAction("empty-rollback-reason-denied",original,"rollback",p.operator,empty,400);
            // 调用场景业务接口并保存结果供后续验证，预期 400（请求校验失败）。
            var huge=payload(original,"rollback",7);huge.put("reason","x".repeat(501));sendAction("oversize-rollback-reason-denied",original,"rollback",p.operator,huge,400);
            // 核对持久化版本号，确认成功动作推进一次且失败操作回滚版本变更。
            assertThat(verificationReads).hasValue(0);assertThat(version()).isEqualTo(7);assertThat(audits()).isEqualTo(7);

            // 调用/admin/cs/faqs/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            var detail=data(call("read-faq-for-next-draft","GET","/admin/cs/faqs/"+faq,author,null,200));int faqVersion=detail.path("faq").path("version").asInt();
            // 调用/admin/cs/faqs/ 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            var draft=data(call("create-real-second-faq-version","POST","/admin/cs/faqs/"+faq+"/versions",author,Map.of("expectedFaqVersion",faqVersion,"question",KnowledgePublicationJourneyHttpIT.QUERY,"answer",KnowledgePublicationJourneyHttpIT.ANSWER+" Synthetic revised warranty information."),200));
            // 调用场景业务接口并保存结果供后续验证。
            String faqVersionId=draft.path("versions").get(0).path("id").asText();
            // 保存业务接口路径，供后续步骤读取、传递或核对本次业务结果。
            String path="/admin/cs/faqs/"+faq+"/versions/"+faqVersionId;
            // 调用/submit 接口并保存结果供后续验证，预期 200（成功返回业务结果）。
            var submitted=data(call("submit-real-second-faq-version","POST",path+"/submit",author,Map.of("expectedFaqVersion",draft.path("faq").path("version").asInt()),200));
            // 调用/approve 接口并保存结果供后续验证，预期 202（接受异步处理）。
            call("approve-real-second-faq-version","POST",path+"/approve",reviewer,Map.of("expectedFaqVersion",submitted.path("faq").path("version").asInt()),202);
            // 查询FAQ 版本的实际数据，供接口结果或业务状态断言使用。
            newer=p.jdbc.queryForObject("SELECT knowledge_version_id FROM ai_faq_version WHERE id=?",Long.class,faqVersionId);
            // 断言数据库事实：查询知识版本的实际数据，供接口结果或业务状态断言使用。
            assertThat(p.jdbc.queryForObject("SELECT source_id FROM ai_knowledge_version WHERE id=?",Long.class,newer)).isEqualTo(source);
            // 核对任务或履约认领仓储与预期一致，检查业务状态或持久化结果是否按约定变化。
            var claims=p.leases.claim("consent-second-version-worker",10);assertThat(claims).hasSize(1);assertThat(claims.getFirst().versionId()).isEqualTo(newer);p.worker.execute(claims.getFirst(),"consent-second-version-worker");
            // 核对持久化版本号，确认成功动作推进一次且失败操作回滚版本变更。
            assertThat(p.state(newer)).isEqualTo("INDEXING");assertThat(version()).isEqualTo(7);
            // 保存publish，供后续步骤读取、传递或核对本次业务结果。
            var publish=sendAction("confirmed-second-version-publication",newer,"publish",p.operator,payload(newer,"publish",7),200);accepted(publish,newer,"PUBLISHED",8,null,original);
            // 核对共享宿主场景与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(p.state(original)).isEqualTo("DISABLED");assertThat(p.state(newer)).isEqualTo("ACTIVE");
            // 向知识版本动作接口发送请求，核对发布、停用或回滚的当前授权和版本条件。
            sendAction("same-confirmed-request-is-stale",newer,"publish",p.operator,payload(newer,"publish",7),409);
            // 保存操作前的基准状态，后续比较拒绝、重试或重复请求是否产生额外变化。
            var before=snapshot();String reason="合成修订回退\n恢复已核对旧资料 😀";
            // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
            p.jdbc.execute("CREATE TRIGGER reject_knowledge_consent_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='KNOWLEDGE_VERSION_ROLLBACK' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic consent audit rejection'; END IF; END");
            // 核对快照与预期一致，检查业务状态或持久化结果是否按约定变化。
            try {sendAction("rollback-reason-audit-failure-rolls-back-both-versions",original,"rollback",p.operator,rollback(8,reason),503);assertThat(snapshot()).isEqualTo(before);assertThat(audits()).isEqualTo(8);}
            // 在异常与正常结束时都执行必要的资源释放或状态复位。
            finally {p.jdbc.execute("DROP TRIGGER reject_knowledge_consent_audit");}
            // 创建原子开关，控制撤权或故障仅在指定调用中触发。
            var roleCalls=new AtomicInteger();var revoked=new AtomicBoolean();
            // 在目标真实方法前后加入测试探针，精确安排读取、写入与并发撤权的先后顺序。
            doAnswer(inv->{if(roleCalls.incrementAndGet()==3){assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();assertThat(p.state(original)).isEqualTo("ACTIVE");assertThat(p.state(newer)).isEqualTo("DISABLED");assertThat(version()).isEqualTo(9);CompletableFuture.runAsync(this::revoke).get(5,TimeUnit.SECONDS);revoked.set(true);}return inv.callRealMethod();}).when(p.lifecycle).currentPublisherRole(anyLong());
            // 核对revoked与预期一致，检查业务状态或持久化结果是否按约定变化。
            try {sendAction("rollback-written-then-current-grant-revoked",original,"rollback",p.operator,rollback(8,reason),403);assertThat(revoked).isTrue();assertThat(snapshot()).isEqualTo(before);assertThat(audits()).isEqualTo(8);}
            // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
            finally {restore();doCallRealMethod().when(p.lifecycle).currentPublisherRole(anyLong());}
            // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
            var pool=Executors.newFixedThreadPool(2);
            // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
            try {
                // 保存首个并发结果，供后续步骤读取、传递或核对本次业务结果。
                var a=pool.submit(()->sendAction("concurrent-confirmed-rollback-a",original,"rollback",p.operator,rollback(8,"  "+reason+"  "),200,409));
                // 保存请求构造器，供后续步骤读取、传递或核对本次业务结果。
                var b=pool.submit(()->sendAction("concurrent-confirmed-rollback-b",original,"rollback",p.operator,rollback(8,"  "+reason+"  "),200,409));
                // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
                var first=a.get(25,TimeUnit.SECONDS);var second=b.get(25,TimeUnit.SECONDS);assertThat(List.of(first.statusCode(),second.statusCode())).containsExactlyInAnyOrder(200,409);
                // 验证已接受动作返回的业务字段及落库结果。
                accepted(first.statusCode()==200?first:second,original,"ROLLBACK",9,reason,newer);
            // 无论场景是否成功都关闭执行器，释放测试线程。
            }finally{pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
            // 核对共享宿主场景与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(p.state(original)).isEqualTo("ACTIVE");assertThat(p.state(newer)).isEqualTo("DISABLED");
            // 保存停用后的结果，供后续步骤读取、传递或核对本次业务结果。
            var disabled=sendAction("confirmed-disable-without-es-verification",original,"disable",p.operator,payload(original,"disable",9),200);accepted(disabled,original,"DISABLED",10,null,null);
            // 调用场景业务接口并保存结果供后续验证。
            var restore=payload(newer,"rollback",10);String adminReason="合成管理员恢复已验证新版本";restore.put("reason",adminReason);
            // 保存恢复授权后的业务结果，供后续步骤读取、传递或核对本次业务结果。
            var restored=sendAction("administrator-confirmed-restore-newer-version",newer,"rollback",admin,restore,200);accepted(restored,newer,"ROLLBACK",11,adminReason,null);
            // 核对共享宿主场景与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(p.state(original)).isEqualTo("DISABLED");assertThat(p.state(newer)).isEqualTo("ACTIVE");
            // 断言数据库事实：统计知识版本的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(p.jdbc.queryForObject("SELECT COUNT(*) FROM ai_knowledge_version WHERE source_id=? AND status='ACTIVE'",Integer.class,source)).isEqualTo(1);
            // 断言数据库事实：统计消息引用快照的匹配记录数，用持久化事实检查成功、回滚或重复写入。
            assertThat(p.jdbc.queryForObject("SELECT COUNT(*) FROM ai_message_citation WHERE knowledge_version_id=?",Integer.class,original)).isEqualTo(2);
            // 核对共享宿主场景与预期一致，检查业务状态或持久化结果是否按约定变化。
            assertThat(p.es.count(r->r.index(p.indexes.configuredContract().physicalIndexName())).count()).isEqualTo(2);
            // 核对 JSON 中的业务明细，确认实际业务数据符合本场景的期望值。
            var logs=data(call("administrator-confirmation-reason-audit-query","GET","/admin/platform/audit-logs?targetType=AI_KNOWLEDGE_VERSION&limit=20",admin,null,200));assertThat(logs.path("items").size()).isEqualTo(11);
            // 核对 JSON 中的reason / reasonSha256 / reason，确认实际业务数据符合本场景的期望值。
            int reasons=0;for(var row:logs.path("items")){var after=KnowledgePublicationJourneyHttpIT.JSON.readTree(row.path("after").asText());assertThat(after.path("confirmationSha256").asText()).matches("[0-9a-f]{64}");if(!after.path("reason").isNull()){reasons++;assertThat(after.path("reasonSha256").asText()).isEqualTo(hash(after.path("reason").asText()));}}
            // 核对持久化版本号，确认成功动作推进一次且失败操作回滚版本变更。
            assertThat(reasons).isEqualTo(5);assertThat(version()).isEqualTo(11);assertThat(audits()).isEqualTo(11);
            // 核对实际服务商请求或预算预占次数，发现意外重试、重复生成或不应发生的模型调用。
            assertThat(KnowledgePublicationJourneyHttpIT.EMBEDDINGS.get()-embeddings).isEqualTo(1);assertThat(KnowledgePublicationJourneyHttpIT.CHATS.get()).isEqualTo(chats);
            // 把newSuccessfulActions、new版本审计记录行数、总数版本审计记录行数写入校验报告，供统一验收核对。
            facts.putAll(Map.of("newSuccessfulActions",4,"newVersionAuditRows",4,"totalVersionAuditRows",11,"finalSourceVersion",11,"versionsInSource",2,"activeVersions",1,"physicalEsDocuments",2,"preservedHistoricalCitations",2,"newEmbeddingHttpCalls",1,"newChatHttpCalls",0));
            // 把realVerificationReads、reasonBearingAudits、normalized回滚ReasonSha256写入校验报告，供统一验收核对。
            facts.put("realVerificationReads",verificationReads.get());facts.put("reasonBearingAudits",5);facts.put("normalizedRollbackReasonSha256",hash(reason));facts.put("rollbackAuditFailureRolledBackBothVersions",true);facts.put("postWriteRevocationRolledBackBothVersions",true);facts.put("concurrentAccepted",1);facts.put("concurrentConflicts",1);
            // 把phase订单写入校验报告，供统一验收核对。
            facts.put("phaseOrder","Journey27 then authority31 then this consent phase. Earlier source3/audits3 and source7/audits7 are phase-local; final here is source11/audits11 with two actual indexed FAQ versions.");completed=true;
        // 将前述探针绑定到这个实际方法签名，确保撤权或故障发生在目标边界。
        }finally {restore();doCallRealMethod().when(p.lifecycle).currentPublisherRole(anyLong());doCallRealMethod().when(p.verification).verify(anyString(),anyString(),anyInt(),anyList());save();}
    }
    // 验证PriorAudits，覆盖当前业务条件及拒绝路径的断言。
    void verifyPriorAudits()throws Exception {for(var row:p.jdbc.queryForList("SELECT action_code,after_json FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION'")){var after=KnowledgePublicationJourneyHttpIT.JSON.readTree(row.get("after_json").toString());assertThat(after.path("confirmationSha256").asText()).matches("[0-9a-f]{64}");assertThat(after.path("confirmedAction").asText()).isNotBlank();}}
    // 验证OpenApi，覆盖当前业务条件及拒绝路径的断言。
    void verifyOpenApi()throws Exception {
        // 断言 HTTP 200，确认成功返回业务结果。
        var response=p.http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+p.port+"/v3/api-docs/admin")).timeout(Duration.ofSeconds(20)).GET().build(),HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case","closed-action-openapi","status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);
        // 解析 JSON 并保存schemas，供后续读取业务字段或构造断言。
        var schemas=KnowledgePublicationJourneyHttpIT.JSON.readTree(response.body()).path("components").path("schemas");
        // 核对 JSON 中的additionalProperties / properties / properties，确认实际业务数据符合本场景的期望值。
        for(String name:List.of("KnowledgeVersionActionRequest","KnowledgeVersionRollbackRequest")){var schema=schemas.path(name);assertThat(schema.path("additionalProperties").asBoolean(true)).isFalse();assertThat(schema.path("properties").has("confirmation")).isTrue();assertThat(schema.path("properties").has("reason")).isEqualTo(name.contains("Rollback"));}
    }
    // 构造带版本、原因和确认字段的知识动作载荷，绑定本次发布意图。
    Map<String,Object> payload(long id,String action,int sourceVersion){return KnowledgeActionPayloads.body(id,action,sourceVersion);}
    // 对指定知识版本发起回滚，验证当前授权、确认意图与知识源版本。
    Map<String,Object> rollback(int sourceVersion,String reason){var body=payload(original,"rollback",sourceVersion);body.put("reason",reason);return body;}
    // 向知识版本动作接口发送请求，核对发布、停用或回滚的当前授权和版本条件。
    HttpResponse<String> sendAction(String name,long id,String action,String token,Object body,int... expected)throws Exception{return call(name,"POST","/admin/knowledge/versions/"+id+"/"+action,token,body,expected);}
    // 保留原始 HTTP 响应，便于检查状态码、响应头或完整事件流。
    void raw(String name,long id,String action,String body,int status)throws Exception{send(name,"POST","/admin/knowledge/versions/"+id+"/"+action,p.operator,body,status);}
    // 验证已接受动作返回的业务字段及落库结果。
    void accepted(HttpResponse<String> response,long id,String suffix,int sourceVersion,String reason,Long previous)throws Exception {
        // 核对 JSON 中的业务数据节点 / 知识源标识版本，确认实际业务数据符合本场景的期望值。
        var root=KnowledgePublicationJourneyHttpIT.JSON.readTree(response.body());assertThat(root.path("data").path("sourceVersion").asInt()).isEqualTo(sourceVersion);
        // 查询操作审计日志的实际数据，供接口结果或业务状态断言使用。
        var row=p.jdbc.queryForMap("SELECT actor_role_code,trace_id,after_json FROM sys_audit_log WHERE action_code=? AND target_id=? ORDER BY id DESC LIMIT 1","KNOWLEDGE_VERSION_"+suffix,Long.toString(id));var after=KnowledgePublicationJourneyHttpIT.JSON.readTree(row.get("after_json").toString());
        // 保存operation，供后续步骤读取、传递或核对本次业务结果。
        String operation=suffix.equals("PUBLISHED")?"PUBLISH":suffix.equals("DISABLED")?"DISABLE":"ROLLBACK";
        // 核对 JSON 中的confirmed操作 / confirmationSha256，确认实际业务数据符合本场景的期望值。
        assertThat(after.path("confirmedAction").asText()).isEqualTo(operation);assertThat(after.path("confirmationSha256").asText()).isEqualTo(hash(operation+"_KNOWLEDGE_VERSION:"+id+":"+(sourceVersion-1)));
        // 核对 JSON 中的reason / reasonSha256 / replaced版本标识，确认实际业务数据符合本场景的期望值。
        assertThat(after.path("reason").asText(null)).isEqualTo(reason);assertThat(after.path("reasonSha256").asText(null)).isEqualTo(reason==null?null:hash(reason));assertThat(after.path("replacedVersionId").asText(null)).isEqualTo(previous==null?null:Long.toString(previous));
        // 核对 JSON 中的链路标识，确认实际业务数据符合本场景的期望值。
        assertThat(row.get("trace_id")).isEqualTo(root.path("traceId").asText());assertThat(row.get("actor_role_code")).isEqualTo(sourceVersion==11?"PLATFORM_ADMIN":"PRODUCT_OPERATOR");
        // 核对HTTP 响应的数量、字段或状态约束，验证当前场景的业务结果。
        assertThat(response.body()).doesNotContain("confirmationSha256","reasonSha256");
    }
    // 对本场景内容计算摘要，验证上传内容或引用证据与持久化摘要一致。
    String hash(String value)throws Exception{return HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));}
    // 核对消息保存的请求标识、轮次或历史证据，确认后续状态转换不改写快照。
    List<Map<String,Object>> snapshot(){return p.jdbc.queryForList("SELECT v.id,v.status,v.published_by,v.published_at,v.disabled_at,v.updated_at,s.version,s.updated_at AS source_updated FROM ai_knowledge_version v JOIN ai_knowledge_source s ON s.id=v.source_id WHERE s.id=? ORDER BY v.id",source);}
    // 直接读取持久化版本号，验证乐观锁推进及失败时的回滚。
    int version(){return p.jdbc.queryForObject("SELECT version FROM ai_knowledge_source WHERE id=?",Integer.class,source);}
    // 统计或读取本场景审计记录，验证动作与审计原子提交。
    int audits(){return p.jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='AI_KNOWLEDGE_VERSION'",Integer.class);}
    // 在数据库中撤销被测参与者的授权，用于确认旧 JWT 不能保留已失效权限。
    void revoke(){p.jdbc.update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission x ON x.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND x.permission_code='knowledge:manage'");}
    // 恢复本场景撤销的数据库授权，让后续恢复路径可以继续验证。
    void restore(){p.jdbc.update("INSERT IGNORE INTO sys_role_permission(role_id,permission_id) SELECT r.id,x.id FROM sys_role r JOIN sys_permission x ON x.permission_code='knowledge:manage' WHERE r.role_code='PRODUCT_OPERATOR'");}
    // 解析响应 JSON 的 data 节点，供业务字段断言使用。
    JsonNode data(HttpResponse<String> response)throws Exception{return KnowledgePublicationJourneyHttpIT.JSON.readTree(response.body()).path("data");}
    // 统一构造 HTTP 请求、附加身份与请求体，并校验响应和记录观测结果。 参数依次提供场景名称、HTTP 方法、业务接口路径、访问令牌、请求或响应体、预期状态码。
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int... expected)throws Exception{return send(name,method,path,token,body==null?null:KnowledgePublicationJourneyHttpIT.JSON.writeValueAsString(body),expected);}
    // 发送测试请求并保留响应，供成功、拒绝和依赖异常路径的断言使用。 参数依次提供场景名称、HTTP 方法、业务接口路径、访问令牌、请求或响应体、预期状态码。
    HttpResponse<String> send(String name,String method,String path,String token,String body,int... expected)throws Exception {
        // 创建指向本场景接口的 HTTP 请求，并设置连接或请求等待时限。
        var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+p.port+"/api/v1"+path)).timeout(Duration.ofSeconds(25));if(token!=null)request.header("Authorization","Bearer "+token);if(!method.equals("GET"))request.header("Origin","http://localhost:5173");if(body!=null)request.header("Content-Type","application/json");
        // 断言实际 HTTP 状态符合场景预期，失败时附上场景名或响应以便定位。
        var response=p.http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isIn(Arrays.stream(expected).boxed().toList());
        // 断言成功响应标记 no-store，避免包含权限或用户数据的结果被缓存。
        if(response.statusCode()<300&&path.startsWith("/admin/knowledge/versions/"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");assertThat(response.body()).doesNotContain(KnowledgePublicationJourneyHttpIT.PASSWORD,"jdbc:","synthetic consent audit rejection","SIGNAL SQLSTATE");return response;
    }
    // 将请求轨迹、场景事实及完成标志写入 target/gates，供统一验收读取。
    void save()throws Exception {var path=Path.of("target/gates/knowledge-publication-consent-http.json");Files.createDirectories(path.toAbsolutePath().getParent());KnowledgePublicationJourneyHttpIT.JSON.writerWithDefaultPrettyPrinter().writeValue(path.toFile(),Map.of("completed",completed,"requests",requests,"facts",facts,"scope","Actual second FAQ draft/review, executor/ES indexing, typed server action consent, reason/confirmation audit, two-version replacement, real audit rejection/current revocation/concurrency","limitations","Synthetic local model/two-dimensional vectors; explicit executor, not scheduler/real provider quality. Separate UI component tests do not constitute deployed browser acceptance. Raw synthetic reasons/confirmation texts/credentials are omitted from this artifact."));}
}
