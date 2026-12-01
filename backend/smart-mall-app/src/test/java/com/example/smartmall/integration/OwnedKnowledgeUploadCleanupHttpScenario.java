// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.*;
// 引入 com.example.smartmall.file.domain.KnowledgeUploadCleanupRepository.Task，用于本场景的依赖装配。
import com.example.smartmall.file.domain.KnowledgeUploadCleanupRepository.Task;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.*;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.*;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.*;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.atomic.*;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.support.TransactionSynchronizationManager;

// 在真实上传夹具之后运行第二阶段清理场景，并单独记录本阶段观察结果。
/** Second phase of the real upload fixture; its observations are recorded independently. */
// 验证所属知识附件的显式清理的集成行为。
final class OwnedKnowledgeUploadCleanupHttpScenario {
    // 保存 被测接口基础路径，供本类场景共享。
    static final String BASE="/admin/knowledge/uploads";
    // 保存 p，供本类场景共享。
    final KnowledgeUploadRegistrationHost p;
    // 保存 faq、顾客访问令牌，供本类场景共享。
    final String faq,customer;
    // 创建可追加的场景结果集合。
    final List<Map<String,Object>> requests=Collections.synchronizedList(new ArrayList<>());
    // 创建保留插入顺序的验收事实映射。
    final Map<String,Object> facts=new LinkedHashMap<>();
    // 创建线程安全调用计数器。
    final AtomicInteger heads=new AtomicInteger(),deleteCalls=new AtomicInteger(),completedDeletes=new AtomicInteger(),lostCommits=new AtomicInteger();
    // 创建线程安全故障模式引用。
    final AtomicReference<String> mode=new AtomicReference<>("NORMAL");
    // 创建原子故障开关。
    final AtomicBoolean loseCommit=new AtomicBoolean(),headBlocked=new AtomicBoolean();
    // 创建并发信号闩以固定测试交错顺序。
    volatile CountDownLatch putApplied=new CountDownLatch(1),releasePut=new CountDownLatch(1),headEntered=new CountDownLatch(1),releaseHead=new CountDownLatch(1);
    // 保存 目标代际或目标对象，供后续测试步骤使用。
    volatile long target;
    // 保存 complete，供后续测试步骤使用。
    boolean complete;
    // 保存 p、faq、p、p、faq，供后续测试步骤使用。
    // 保存 p、faq、p、p，供后续测试步骤使用。
    // 更新faq，供当前场景后续步骤读取。
    // 更新顾客访问令牌，供当前场景后续步骤读取。
    OwnedKnowledgeUploadCleanupHttpScenario(KnowledgeUploadRegistrationHost p,String faq,String customer){this.p=p;this.faq=faq;this.customer=customer;}
    // 在宿主提供的真实服务与 HTTP 入口上运行可复用验收场景。
    void run()throws Exception {
        // 配置本次知识附件清理场景的依赖与故障控制。
        configure();
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try {
            // 核对公开接口文档契约。
            verifyOpenApi();
            // 从业务返回数据中提取标识。
            // 更新目标代际或目标对象，供当前场景后续步骤读取。
            long retained=id("retained-failed-object-content");target=retained;
            // 场景 anonymous-list：以匿名身份验证认证边界，预期 401（未认证拒绝）。
            call("anonymous-list","GET",BASE,null,null,401);
            // 场景 faq-only-list：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
            call("faq-only-list","GET",BASE,faq,null,403);
            // 场景 wrong-role-list：用不具备操作角色的令牌验证权限边界，预期 403（当前权限不足拒绝）。
            call("wrong-role-list","GET",BASE,customer,null,403);
            // 场景 operator-owned-list：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            call("operator-owned-list","GET",BASE+"?limit=2",p.operator(),null,200);
            // 场景 owned-keyset-first：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            var page=data(call("owned-keyset-first","GET",BASE+"?limit=2",p.operator(),null,200));
            // 断言 分页返回结果中的 结果列表等于 2。
            assertThat(page.path("items").size()).isEqualTo(2);
            // 场景 owned-keyset-next：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            var next=data(call("owned-keyset-next","GET",BASE+"?limit=2&cursor="+page.path("nextCursor").asText(),p.operator(),null,200));
            // 断言 下一时点或下一轮结果中的 结果列表、文件标识不等于 page.path("items"。
            assertThat(next.path("items").get(0).path("fileId").asText()).isNotEqualTo(page.path("items").get(0).path("fileId").asText());
            // 场景 foreign-admin-cannot-inspect：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
            call("foreign-admin-cannot-inspect","GET",BASE+"/"+retained,p.admin(),null,404);
            // 场景 foreign-service-cannot-inspect：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
            call("foreign-service-cannot-inspect","GET",BASE+"/"+retained,p.service(),null,404);
            // 场景 warm-current-grant-revoked：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
            // 撤销数据库当前授权，使已签发令牌进入权限失效场景。
            // 无论断言是否成功，都恢复当前数据库授权。
            p.revoke();try {call("warm-current-grant-revoked","GET",BASE,p.operator(),null,403);}finally{p.restore();}
            // 设置原子状态或故障模式。
            mode.set("REVOKE_AFTER_LIST_READ");
            // 场景 permission-revoked-after-owned-list：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。
            // 恢复数据库授权，以验证权限恢复后的正常路径。
            // 设置原子状态或故障模式。
            call("permission-revoked-after-owned-list","GET",BASE,p.operator(),null,403);p.restore();mode.set("NORMAL");
            // 设置原子状态或故障模式。
            mode.set("REVOKE_AFTER_DETAIL_READ");
            // 场景 permission-revoked-after-owned-detail：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。
            // 恢复数据库授权，以验证权限恢复后的正常路径。
            // 设置原子状态或故障模式。
            call("permission-revoked-after-owned-detail","GET",BASE+"/"+retained,p.operator(),null,403);p.restore();mode.set("NORMAL");
            // 设置原子状态或故障模式。
            mode.set("REVOKE_AFTER_DETAIL_READ");
            // 场景 permission-revoked-after-missing-detail：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。
            // 恢复数据库授权，以验证权限恢复后的正常路径。
            // 设置原子状态或故障模式。
            call("permission-revoked-after-missing-detail","GET",BASE+"/999999999",p.operator(),null,403);p.restore();mode.set("NORMAL");
            // 从预览中提取清理确认所绑定的指纹。
            String fingerprint=fingerprint(retained,p.operator());
            // 场景 extra-bucket-rejected：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
            raw("extra-bucket-rejected",retained,p.operator(),"{\"fingerprint\":\""+fingerprint+"\",\"confirmation\":\"DELETE_UNREGISTERED_UPLOAD\",\"bucket\":\"override\"}",400);
            // 场景 duplicate-confirmation-rejected：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
            raw("duplicate-confirmation-rejected",retained,p.operator(),"{\"fingerprint\":\""+fingerprint+"\",\"confirmation\":\"DELETE_UNREGISTERED_UPLOAD\",\"confirmation\":\"DELETE_UNREGISTERED_UPLOAD\"}",400);
            // 场景 trailing-value-rejected：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
            raw("trailing-value-rejected",retained,p.operator(),p.mapper().writeValueAsString(body(fingerprint))+" {}",400);
            // 场景 unknown-list-query：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
            call("unknown-list-query","GET",BASE+"?bucket=override",p.operator(),null,400);
            // 场景 duplicate-list-limit：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
            call("duplicate-list-limit","GET",BASE+"?limit=1&limit=2",p.operator(),null,400);
            // 场景 noncanonical-id：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
            call("noncanonical-id","GET",BASE+"/01",p.operator(),null,400);
            // 场景 wrong-fingerprint：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
            cleanup("wrong-fingerprint",retained,p.operator(),"0".repeat(64),409);
            // 场景 recent-failure-protected：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
            cleanup("recent-failure-protected",retained,p.operator(),fingerprint,409);
            // 断言 heads的当前值为 0。
            // 断言 deleteCalls的当前值为 0。
            // 断言 taskCount()为零。
            assertThat(heads).hasValue(0);assertThat(deleteCalls).hasValue(0);assertThat(taskCount()).isZero();
            // 提供核对数据库事实的 JDBC 模板。
            long active=p.jdbc().queryForObject("SELECT id FROM sys_file_object WHERE status='ACTIVE' AND created_by="+p.operatorUserId()+" ORDER BY id LIMIT 1",Long.class);
            // 场景 registered-active-protected：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
            cleanup("registered-active-protected",active,p.operator(),fingerprint(active,p.operator()),409);
            // 断言 taskCount()为零。
            assertThat(taskCount()).isZero();

            // 真实 multipart PUT 已写入 MinIO，但上传调用方尚未收到确认，用于构造结果未知窗口。
            // A real multipart PUT has reached MinIO but its caller has not received acknowledgement.
            // 创建场景所需线程池，支持受控并发或心跳调度。
            // 设置原子状态或故障模式。
            mode.set("STALL_PUT");var pool=Executors.newFixedThreadPool(3);
            // 场景 stalled-upload-resume-is-fenced：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
            Future<HttpResponse<String>> uploading=pool.submit(()->upload("stalled-upload-resume-is-fenced",p.operator(),"stalled-live-upload-content",409));
            // 进入需要故障恢复或异常断言保护的测试步骤。
            try {
                // 断言 putApplied.await(10,TimeUnit.SECONDS)为真。
                assertThat(putApplied.await(10,TimeUnit.SECONDS)).isTrue();
                // 从业务返回数据中提取标识。
                // 更新目标代际或目标对象，供当前场景后续步骤读取。
                long stalled=id("stalled-live-upload-content");target=stalled;
                // 断言 state(stalled)等于 "UPLOADING"。
                assertThat(state(stalled)).isEqualTo("UPLOADING");
                // 场景 recent-inflight-upload-protected：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
                cleanup("recent-inflight-upload-protected",stalled,p.operator(),fingerprint(stalled,p.operator()),409);
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                // 设置原子状态或故障模式。
                p.cleanupClock().advance(Duration.ofMinutes(11));mode.set("NORMAL");
                // 安装仅用于测试的审计失败触发器。
                rejectAudit("KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED");
                // 进入需要故障恢复或异常断言保护的测试步骤。
                try {cleanup("request-audit-failure-rolls-back-stale-transition",stalled,p.operator(),fingerprint(stalled,p.operator()),503);}
                // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
                finally {dropTrigger();}
                // 断言 state(stalled)等于 "UPLOADING"。
                // 断言 taskCount()为零。
                assertThat(state(stalled)).isEqualTo("UPLOADING");assertThat(taskCount()).isZero();
                // 从预览中提取清理确认所绑定的指纹。
                // 设置原子状态或故障模式。
                String staleFingerprint=fingerprint(stalled,p.operator());mode.set("BLOCK_HEAD");
                // 场景 old-lease-observes-new-completed-receipt：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
                var old=pool.submit(()->cleanup("old-lease-observes-new-completed-receipt",stalled,p.operator(),staleFingerprint,200));
                // 断言 headEntered.await(10,TimeUnit.SECONDS)为真。
                assertThat(headEntered.await(10,TimeUnit.SECONDS)).isTrue();
                // 断言 state(stalled)等于 "FAILED"。
                assertThat(state(stalled)).isEqualTo("FAILED");
                // 场景 simultaneous-cleanup-busy：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
                cleanup("simultaneous-cleanup-busy",stalled,p.operator(),staleFingerprint,409);
                // 场景 list-responsive-during-head：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
                call("list-responsive-during-head","GET",BASE,p.operator(),null,200);
                // 计算固定测试时刻、有效期或超时参数，保证时间边界可控。
                // 设置原子状态或故障模式。
                p.cleanupClock().advance(Duration.ofSeconds(61));mode.set("NORMAL");
                // 场景 expired-lease-reclaimed-once：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
                var reclaimed=data(cleanup("expired-lease-reclaimed-once",stalled,p.operator(),staleFingerprint,200));
                // 断言 reclaimed中的 deleteAttemptCount等于 1。
                assertThat(reclaimed.path("deleteAttemptCount").asInt()).isEqualTo(1);
                // 在有限超时内取得异步结果，确保并发操作实际完成。
                // 释放对应信号闩，让等待线程继续处理。
                releaseHead.countDown();old.get(10,TimeUnit.SECONDS);releasePut.countDown();uploading.get(10,TimeUnit.SECONDS);
                // 断言 p.registrations()等于 4。
                // 断言 state(stalled)等于 "DELETED"。
                assertThat(p.registrations()).isEqualTo(4);assertThat(state(stalled)).isEqualTo("DELETED");
                // 断言 receipts(stalled)等于 1。
                assertThat(receipts(stalled)).isEqualTo(1);
            // 断言 pool.awaitTermination(10,TimeUnit.SECONDS)为真。
            // 无论断言是否成功，都释放阻塞线程。
            // 释放对应信号闩，让等待线程继续处理。
            // 请求中断测试线程池任务并关闭执行器。
            // 设置原子状态或故障模式。
            } finally {releaseHead.countDown();releasePut.countDown();pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();mode.set("NORMAL");}

            // 更新目标代际或目标对象，供当前场景后续步骤读取。
            target=retained;
            // 场景 foreign-admin-cannot-cleanup：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
            cleanup("foreign-admin-cannot-cleanup","POST",retained,p.admin(),fingerprint,404);
            // 设置原子状态或故障模式。
            mode.set("REVOKE_AFTER_VALIDATE_READ");
            // 保存 beforeValidateHeads、beforeValidateDeletes，供后续测试步骤使用。
            int beforeValidateHeads=heads.get(),beforeValidateDeletes=deleteCalls.get();
            // 场景 permission-revoked-after-validate-read：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。
            cleanup("permission-revoked-after-validate-read",retained,p.operator(),fingerprint,403);
            // 断言 state(retained)等于 "FAILED"。
            // 断言 exists(retained)为真。
            assertThat(state(retained)).isEqualTo("FAILED");assertThat(exists(retained)).isTrue();
            // 断言 heads的当前值为 beforeValidateHeads。
            // 断言 deleteCalls的当前值为 beforeValidateDeletes。
            // 断言 receipts(retained)为零。
            assertThat(heads).hasValue(beforeValidateHeads);assertThat(deleteCalls).hasValue(beforeValidateDeletes);assertThat(receipts(retained)).isZero();
            // 断言 p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",Stri…等于 "PENDING"。
            assertThat(p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",String.class,retained)).isEqualTo("PENDING");
            // 断言 p.jdbc().queryForObject("SELECT delete_attempt_count FROM ops_knowledge_upload_cleanup WHERE f…为零。
            assertThat(p.jdbc().queryForObject("SELECT delete_attempt_count FROM ops_knowledge_upload_cleanup WHERE file_id=?",Integer.class,retained)).isZero();
            // 恢复数据库授权，以验证权限恢复后的正常路径。
            // 设置原子状态或故障模式。
            p.restore();mode.set("NORMAL");
            // 设置原子状态或故障模式。
            mode.set("REVOKE_AFTER_DELETE_ATTEMPT_AUDIT");
            // 从 deleteCalls 读取线程安全的当前值，保存到 beforeAttemptDeletes。
            int beforeAttemptDeletes=deleteCalls.get();
            // 场景 permission-revoked-after-delete-attempt-audit：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。
            cleanup("permission-revoked-after-delete-attempt-audit",retained,p.operator(),fingerprint,403);
            // 断言 state(retained)等于 "FAILED"。
            // 断言 exists(retained)为真。
            assertThat(state(retained)).isEqualTo("FAILED");assertThat(exists(retained)).isTrue();
            // 断言 deleteCalls的当前值为 beforeAttemptDeletes。
            // 断言 receipts(retained)为零。
            assertThat(deleteCalls).hasValue(beforeAttemptDeletes);assertThat(receipts(retained)).isZero();
            // 断言 p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",Stri…等于 "PENDING"。
            assertThat(p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",String.class,retained)).isEqualTo("PENDING");
            // 断言 p.jdbc().queryForObject("SELECT delete_attempt_count FROM ops_knowledge_upload_cleanup WHERE f…为零。
            assertThat(p.jdbc().queryForObject("SELECT delete_attempt_count FROM ops_knowledge_upload_cleanup WHERE file_id=?",Integer.class,retained)).isZero();
            // 恢复数据库授权，以验证权限恢复后的正常路径。
            // 设置原子状态或故障模式。
            p.restore();mode.set("NORMAL");
            // 场景 retained-failed-object-deleted：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            var cleaned=data(cleanup("retained-failed-object-deleted",retained,p.operator(),fingerprint,200));
            // 断言 cleaned中的 outcome等于 "DELETE_CONFIRMED"。
            assertThat(cleaned.path("outcome").asText()).isEqualTo("DELETE_CONFIRMED");
            // 保存 beforeHeads、beforeDeletes，供后续测试步骤使用。
            int beforeHeads=heads.get(),beforeDeletes=deleteCalls.get();
            // 设置原子状态或故障模式。
            mode.set("REVOKE_AFTER_CLAIM_COMPLETED_READ");
            // 场景 permission-revoked-after-completed-claim-read：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。
            cleanup("permission-revoked-after-completed-claim-read",retained,p.operator(),fingerprint,403);
            // 断言 heads的当前值为 beforeHeads。
            // 断言 deleteCalls的当前值为 beforeDeletes。
            // 断言 receipts(retained)等于 1。
            assertThat(heads).hasValue(beforeHeads);assertThat(deleteCalls).hasValue(beforeDeletes);assertThat(receipts(retained)).isEqualTo(1);
            // 恢复数据库授权，以验证权限恢复后的正常路径。
            // 设置原子状态或故障模式。
            p.restore();mode.set("NORMAL");
            // 场景 natural-replay-without-storage：重复提交以检验幂等重放或冲突处理，预期 200（成功响应）。
            cleanup("natural-replay-without-storage",retained,p.operator(),fingerprint,200);
            // 断言 heads的当前值为 beforeHeads。
            // 断言 deleteCalls的当前值为 beforeDeletes。
            // 断言 receipts(retained)等于 1。
            assertThat(heads).hasValue(beforeHeads);assertThat(deleteCalls).hasValue(beforeDeletes);assertThat(receipts(retained)).isEqualTo(1);

            // 从业务返回数据中提取标识。
            // 更新目标代际或目标对象，供当前场景后续步骤读取。
            long absent=id("audit-rejected-content");target=absent;
            // 从预览中提取清理确认所绑定的指纹。
            // 设置原子状态或故障模式。
            String absentFingerprint=fingerprint(absent,p.operator());mode.set("REVOKE_AFTER_CLAIM_AUDIT");
            // 统计当前附件的清理任务记录。
            int beforeClaimHeads=heads.get(),beforeClaimDeletes=deleteCalls.get(),beforeClaimTasks=taskCount();
            // 场景 permission-revoked-after-claim-audit：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。
            cleanup("permission-revoked-after-claim-audit",absent,p.operator(),absentFingerprint,403);
            // 断言 state(absent)等于 "FAILED"。
            // 断言 taskCount()等于 beforeClaimTasks。
            assertThat(state(absent)).isEqualTo("FAILED");assertThat(taskCount()).isEqualTo(beforeClaimTasks);
            // 断言 p.jdbc().queryForObject("SELECT COUNT(*) FROM ops_knowledge_upload_cleanup WHERE file_id=?",In…为零。
            assertThat(p.jdbc().queryForObject("SELECT COUNT(*) FROM ops_knowledge_upload_cleanup WHERE file_id=?",Integer.class,absent)).isZero();
            // 断言 heads的当前值为 beforeClaimHeads。
            // 断言 deleteCalls的当前值为 beforeClaimDeletes。
            assertThat(heads).hasValue(beforeClaimHeads);assertThat(deleteCalls).hasValue(beforeClaimDeletes);
            // 恢复数据库授权，以验证权限恢复后的正常路径。
            // 设置原子状态或故障模式。
            p.restore();mode.set("NORMAL");
            // 场景 initially-absent-no-delete：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            var absentView=data(cleanup("initially-absent-no-delete",absent,p.operator(),absentFingerprint,200));
            // 断言 absentView中的 outcome等于 "ABSENT_CONFIRMED"。
            // 断言 absentView中的 deleteAttemptCount为零。
            assertThat(absentView.path("outcome").asText()).isEqualTo("ABSENT_CONFIRMED");assertThat(absentView.path("deleteAttemptCount").asInt()).isZero();

            // 从业务返回数据中提取标识。
            // 更新目标代际或目标对象，供当前场景后续步骤读取。
            // 恢复本次场景指定的合成存储对象。
            // 设置原子状态或故障模式。
            long exhausted=id("put-ack-loss-content");target=exhausted;restoreObject(exhausted,"put-ack-loss-content");mode.set("NOOP_DELETE");
            // 从预览中提取清理确认所绑定的指纹。
            String exhaustedFingerprint=fingerprint(exhausted,p.operator());
            // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
            for(int n=1;n<=3;n++)cleanup("bounded-delete-attempt-"+n,exhausted,p.operator(),exhaustedFingerprint,503);
            // 从 deleteCalls 读取线程安全的当前值，保存到 budgetCount 业务计数。
            int budgetCount=deleteCalls.get();
            // 断言 deleteCalls的当前值为 budgetCount。
            // 场景 no-fourth-delete：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
            cleanup("no-fourth-delete",exhausted,p.operator(),exhaustedFingerprint,409);assertThat(deleteCalls).hasValue(budgetCount);
            // 断言 p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",Stri…等于 "REVIEW_REQUIRED"。
            assertThat(p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",String.class,exhausted)).isEqualTo("REVIEW_REQUIRED");
            // 移除测试对象以模拟外部已经删除。
            // 设置原子状态或故障模式。
            removeFixtureObject(exhausted);mode.set("NORMAL");
            // 场景 budget-exhausted-can-confirm-absence：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            var reviewed=data(cleanup("budget-exhausted-can-confirm-absence",exhausted,p.operator(),exhaustedFingerprint,200));
            // 断言 reviewed中的 deleteAttemptCount等于 3。
            // 断言 deleteCalls的当前值为 budgetCount。
            assertThat(reviewed.path("deleteAttemptCount").asInt()).isEqualTo(3);assertThat(deleteCalls).hasValue(budgetCount);

            // 从业务返回数据中提取标识。
            // 更新目标代际或目标对象，供当前场景后续步骤读取。
            // 恢复本次场景指定的合成存储对象。
            // 设置原子状态或故障模式。
            long ack=id("post-put-revoke-content");target=ack;restoreObject(ack,"post-put-revoke-content");mode.set("DELETE_ACK_LOSS");
            // 场景 delete-applied-acknowledgement-lost：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            // 从 deleteCalls 读取线程安全的当前值，保存到 ackBefore。
            int ackBefore=deleteCalls.get();cleanup("delete-applied-acknowledgement-lost",ack,p.operator(),fingerprint(ack,p.operator()),200);
            // 断言 deleteCalls的当前值为 ackBefore+1。
            // 断言 receipts(ack)等于 1。
            // 设置原子状态或故障模式。
            assertThat(deleteCalls).hasValue(ackBefore+1);assertThat(receipts(ack)).isEqualTo(1);mode.set("NORMAL");

            // 从业务返回数据中提取标识。
            // 更新目标代际或目标对象，供当前场景后续步骤读取。
            // 恢复本次场景指定的合成存储对象。
            // 设置原子状态或故障模式。
            long revoked=id("post-put-disable-content");target=revoked;restoreObject(revoked,"post-put-disable-content");mode.set("REVOKE_AFTER_HEAD");
            // 场景 permission-revoked-after-head：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。
            // 从 deleteCalls 读取线程安全的当前值，保存到 revokeBefore。
            int revokeBefore=deleteCalls.get();cleanup("permission-revoked-after-head",revoked,p.operator(),fingerprint(revoked,p.operator()),403);
            // 断言 deleteCalls的当前值为 revokeBefore。
            // 断言 state(revoked)等于 "FAILED"。
            // 断言 exists(revoked)为真。
            assertThat(deleteCalls).hasValue(revokeBefore);assertThat(state(revoked)).isEqualTo("FAILED");assertThat(exists(revoked)).isTrue();
            // 场景 restored-current-grant-can-resume：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            // 恢复数据库授权，以验证权限恢复后的正常路径。
            // 设置原子状态或故障模式。
            p.restore();mode.set("NORMAL");cleanup("restored-current-grant-can-resume",revoked,p.operator(),fingerprint(revoked,p.operator()),200);

            // 从业务返回数据中提取标识。
            // 更新目标代际或目标对象，供当前场景后续步骤读取。
            // 恢复本次场景指定的合成存储对象。
            // 设置原子状态或故障模式。
            long referenced=id("changed-source-content");target=referenced;restoreObject(referenced,"changed-source-content");mode.set("REFERENCE_AFTER_HEAD");
            // 从 deleteCalls 读取线程安全的当前值，保存到 refBefore。
            int refBefore=deleteCalls.get();
            // 断言 deleteCalls的当前值为 refBefore。
            // 场景 reference-added-after-head-protected：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
            // 断言 exists(referenced)为真。
            try {cleanup("reference-added-after-head-protected",referenced,p.operator(),fingerprint(referenced,p.operator()),409);assertThat(deleteCalls).hasValue(refBefore);assertThat(exists(referenced)).isTrue();}
            // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
            // 提供核对数据库事实的 JDBC 模板。
            // 设置原子状态或故障模式。
            finally {p.jdbc().update("UPDATE sys_user SET avatar_file_id=NULL WHERE id="+p.operatorUserId());mode.set("NORMAL");}
            // 场景 unreferenced-resume：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            cleanup("unreferenced-resume",referenced,p.operator(),fingerprint(referenced,p.operator()),200);

            // 从业务返回数据中提取标识。
            // 更新目标代际或目标对象，供当前场景后续步骤读取。
            // 恢复本次场景指定的合成存储对象。
            // 安装仅用于测试的审计失败触发器。
            long audit=id("post-register-write-revoke-content");target=audit;restoreObject(audit,"post-register-write-revoke-content");rejectAudit("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED");
            // 从 deleteCalls 读取线程安全的当前值，保存到 auditBefore。
            int auditBefore=deleteCalls.get();
            // 进入需要故障恢复或异常断言保护的测试步骤。
            try {cleanup("completion-audit-failure-retains-recoverable-intent",audit,p.operator(),fingerprint(audit,p.operator()),503);}
            // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
            finally {dropTrigger();}
            // 断言 state(audit)等于 "FAILED"。
            // 断言 receipts(audit)为零。
            // 断言 exists(audit)为假。
            assertThat(state(audit)).isEqualTo("FAILED");assertThat(receipts(audit)).isZero();assertThat(exists(audit)).isFalse();
            // 断言 p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",Stri…等于 "PENDING"。
            assertThat(p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",String.class,audit)).isEqualTo("PENDING");
            // 断言 deleteCalls的当前值为 auditBefore+1。
            // 场景 completion-audit-retry-confirms-absence：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            cleanup("completion-audit-retry-confirms-absence",audit,p.operator(),fingerprint(audit,p.operator()),200);assertThat(deleteCalls).hasValue(auditBefore+1);

            // 从业务返回数据中提取标识。
            // 更新目标代际或目标对象，供当前场景后续步骤读取。
            // 恢复本次场景指定的合成存储对象。
            long postAudit=id("post-register-audit-revoke-content");target=postAudit;restoreObject(postAudit,"post-register-audit-revoke-content");
            // 从预览中提取清理确认所绑定的指纹。
            // 设置原子状态或故障模式。
            String postAuditFingerprint=fingerprint(postAudit,p.operator());mode.set("REVOKE_AFTER_COMPLETION_AUDIT");
            // 从 deleteCalls 读取线程安全的当前值，保存到 postAuditDeletes。
            int postAuditDeletes=deleteCalls.get();
            // 场景 permission-revoked-after-completion-audit：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。
            cleanup("permission-revoked-after-completion-audit",postAudit,p.operator(),postAuditFingerprint,403);
            // 断言 state(postAudit)等于 "FAILED"。
            // 断言 receipts(postAudit)为零。
            // 断言 exists(postAudit)为假。
            assertThat(state(postAudit)).isEqualTo("FAILED");assertThat(receipts(postAudit)).isZero();assertThat(exists(postAudit)).isFalse();
            // 断言 p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",Stri…等于 "PENDING"。
            assertThat(p.jdbc().queryForObject("SELECT status FROM ops_knowledge_upload_cleanup WHERE file_id=?",String.class,postAudit)).isEqualTo("PENDING");
            // 断言 deleteCalls的当前值为 postAuditDeletes+1。
            assertThat(deleteCalls).hasValue(postAuditDeletes+1);
            // 恢复数据库授权，以验证权限恢复后的正常路径。
            // 设置原子状态或故障模式。
            p.restore();mode.set("NORMAL");
            // 场景 completion-audit-authority-retry-confirms-absence：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            var recoveredAuthority=data(cleanup("completion-audit-authority-retry-confirms-absence",postAudit,p.operator(),postAuditFingerprint,200));
            // 断言 recoveredAuthority中的 outcome等于 "ABSENT_CONFIRMED"。
            // 断言 deleteCalls的当前值为 postAuditDeletes+1。
            assertThat(recoveredAuthority.path("outcome").asText()).isEqualTo("ABSENT_CONFIRMED");assertThat(deleteCalls).hasValue(postAuditDeletes+1);

            // 从业务返回数据中提取标识。
            // 更新目标代际或目标对象，供当前场景后续步骤读取。
            // 设置原子状态或故障模式。
            long concurrent=id("Concurrent identical synthetic knowledge bytes.");target=concurrent;loseCommit.set(true);mode.set("REVOKE_AFTER_COMPLETED_READ");
            // 场景 permission-revoked-after-completed-receipt-read：在仓储操作已发生后撤权，验证最终复查及事务保护，预期 403（当前权限不足拒绝）。
            cleanup("permission-revoked-after-completed-receipt-read",concurrent,p.operator(),fingerprint(concurrent,p.operator()),403);
            // 断言 lostCommits的当前值为 1。
            // 断言 receipts(concurrent)等于 1。
            // 断言 state(concurrent)等于 "DELETED"。
            assertThat(lostCommits).hasValue(1);assertThat(receipts(concurrent)).isEqualTo(1);assertThat(state(concurrent)).isEqualTo("DELETED");
            // 恢复数据库授权，以验证权限恢复后的正常路径。
            // 设置原子状态或故障模式。
            p.restore();mode.set("NORMAL");
            // 场景 actual-completion-commit-acknowledgement-lost：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            cleanup("actual-completion-commit-acknowledgement-lost",concurrent,p.operator(),fingerprint(concurrent,p.operator()),200);

            // 显式获权的服务角色也只能清理自己上传失败的附件。
            // Explicitly granted service role can clean only its own failed real upload.
            // 场景 service-failed-upload-retained：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
            // 设置原子状态或故障模式。
            mode.set("FAIL_OWN_UPLOAD");upload("service-failed-upload-retained",p.service(),"service-owned-failed-content",503);mode.set("NORMAL");
            // 从业务返回数据中提取标识。
            // 更新目标代际或目标对象，供当前场景后续步骤读取。
            long owned=id("service-owned-failed-content");target=owned;
            // 场景 operator-cannot-clean-service-file：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
            cleanup("operator-cannot-clean-service-file",owned,p.operator(),"0".repeat(64),404);
            // created_at 使用 SQL 实时时钟；已向前推进的测试时钟超过静默期，所以该夹具满足时间门槛。
            // Created_at comes from SQL wall clock; the advanced fixture clock already exceeds the quiet period.
            // 场景 explicit-service-grant-cleans-owned-upload：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            cleanup("explicit-service-grant-cleans-owned-upload",owned,p.service(),fingerprint(owned,p.service()),200);
            // 断言 p.jdbc().queryForObject("SELECT actor_role_code FROM sys_audit_log WHERE target_id=(SELECT CAS…等于 "CUSTOMER_SERVICE"。
            assertThat(p.jdbc().queryForObject("SELECT actor_role_code FROM sys_audit_log WHERE target_id=(SELECT CAST(id AS CHAR) FROM ops_knowledge_upload_cleanup WHERE file_id=?) AND action_code='KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED'",String.class,owned)).isEqualTo("CUSTOMER_SERVICE");

            // 场景 administrator-cleanup-audit-query：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            var auditRows=data(call("administrator-cleanup-audit-query","GET","/admin/platform/audit-logs?actionCode=KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED&targetType=KNOWLEDGE_UPLOAD_CLEANUP&limit=20",p.admin(),null,200));
            // 断言 auditRows中的 结果列表等于 11。
            assertThat(auditRows.path("items").size()).isEqualTo(11);
            // 遍历返回页中的业务记录，逐项核对可见性或选择符合条件的候选。
            for(var row:auditRows.path("items"))assertThat(row.path("after").asText()).doesNotContain("objectKey",p.bucket(),"originalName","content","fingerprint");
            // 场景 service-cleanup-audit-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
            call("service-cleanup-audit-denied","GET","/admin/platform/audit-logs?targetType=KNOWLEDGE_UPLOAD_CLEANUP&limit=20",p.service(),null,403);
            // 断言 p.registrations()等于 4。
            // 断言 p.receiptAudits()等于 4。
            // 断言 p.objectCount()等于 4。
            assertThat(p.registrations()).isEqualTo(4);assertThat(p.receiptAudits()).isEqualTo(4);assertThat(p.objectCount()).isEqualTo(4);
            // 断言 p.jdbc().queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='ACTIVE'",Integer.c…等于 4。
            assertThat(p.jdbc().queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='ACTIVE'",Integer.class)).isEqualTo(4);
            // 断言 p.jdbc().queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='DELETED'",Integer.…等于 11。
            assertThat(p.jdbc().queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE status='DELETED'",Integer.class)).isEqualTo(11);
            // 断言 taskCount()等于 11。
            // 断言 p.jdbc().queryForObject("SELECT COUNT(*) FROM ops_knowledge_upload_cleanup WHERE status='COMPL…等于 11。
            assertThat(taskCount()).isEqualTo(11);assertThat(p.jdbc().queryForObject("SELECT COUNT(*) FROM ops_knowledge_upload_cleanup WHERE status='COMPLETED'",Integer.class)).isEqualTo(11);
            // 逐个处理 p.jdbc().queryForList("SELECT f.object_key,f.sha256 FROM sys_file_object f JOIN ai_knowledge_v…，验证每条记录或等待每个并发结果。
            for(var row:p.jdbc().queryForList("SELECT f.object_key,f.sha256 FROM sys_file_object f JOIN ai_knowledge_version v ON v.file_id=f.id")){
                // 对 UTF-8 内容计算摘要，用于内容一致性或幂等键比较。
                try(var stream=p.minio().getObject(io.minio.GetObjectArgs.builder().bucket(p.bucket()).object(row.get("object_key").toString()).build())){assertThat(java.security.MessageDigest.getInstance("SHA-256").digest(stream.readAllBytes())).isEqualTo((byte[])row.get("sha256"));}
            }
            // 断言 p.budget().snapshot().embeddingUsed()为零。
            // 断言 p.budget().snapshot().chatUsed()为零。
            assertThat(p.budget().snapshot().embeddingUsed()).isZero();assertThat(p.budget().snapshot().chatUsed()).isZero();
            // 记录completedIntents、completionAuditRows、deletedMetadata、protectedRegisteredFiles，供最终验收证据核对。
            facts.putAll(Map.of("completedIntents",11,"completionAuditRows",11,"deletedMetadata",11,"protectedRegisteredFiles",4,"protectedRegisteredObjects",4,"registeredVersionsUnchanged",4,"headCalls",heads.get(),"deleteCalls",deleteCalls.get(),"physicalDeleteDelegates",completedDeletes.get(),"lostCommitAcknowledgementsAfterActualCommit",lostCommits.get()));
            // 记录fixtureOnlyObjectRestores、fixtureOnlyObjectRemoval，供最终验收证据核对。
            // 记录fixtureOnlyObjectRestores，供最终验收证据核对。
            // 记录fixtureOnlyObjectRemoval，供最终验收证据核对。
            facts.put("fixtureOnlyObjectRestores",6);facts.put("fixtureOnlyObjectRemoval",1);
            // 记录maxDeletePermissionsPerIntent、naturalReplayAdditionalStorageCalls、模型预算尝试数，供最终验收证据核对。
            // 记录maxDeletePermissionsPerIntent，供最终验收证据核对。
            // 记录naturalReplayAdditionalStorageCalls，供最终验收证据核对。
            // 记录模型预算尝试数，供最终验收证据核对。
            facts.put("maxDeletePermissionsPerIntent",3);facts.put("naturalReplayAdditionalStorageCalls",0);facts.put("modelBudgetAttempts",0);
            // 记录logicalClockAdvanceSeconds、phaseOrder，供最终验收证据核对。
            // 记录logicalClockAdvanceSeconds，供最终验收证据核对。
            // 记录phaseOrder，供最终验收证据核对。
            facts.put("logicalClockAdvanceSeconds",721);facts.put("phaseOrder","registration-http.json facts precede cleanup; this file records the subsequent cleanup phase");
            // 更新complete，供当前场景后续步骤读取。
            complete=true;
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        }finally {save();}
    }
    // 核对接口文档公开的请求与响应契约。
    void verifyOpenApi()throws Exception {
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        var request=HttpRequest.newBuilder(java.net.URI.create("http://127.0.0.1:"+p.port()+"/v3/api-docs/admin")).timeout(Duration.ofSeconds(20)).GET().build();
        // 发送测试 HTTP 请求或本地桩响应，保持调用结果可验证。
        var response=p.http().send(request,HttpResponse.BodyHandlers.ofString());
        // 断言 HTTP 响应状态码等于 200。
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        requests.add(Map.of("case","openapi-closed-cleanup-contract","status",response.statusCode()));assertThat(response.statusCode()).isEqualTo(200);
        // 提供场景共用的 JSON 编解码器。
        // 计算当前配置项对应的接口路径。
        var document=p.mapper().readTree(response.body());var schemas=document.path("components").path("schemas");
        // 断言 input中的 additionalProperties为假。
        // 计算当前配置项对应的接口路径。
        var input=schemas.path("OwnedKnowledgeUploadCleanupRequest");assertThat(input.path("additionalProperties").asBoolean(true)).isFalse();
        // 创建可追加的场景结果集合。
        // 计算当前配置项对应的接口路径。
        // 断言 fields恰好包含 "fingerprint","confirmation"。
        var fields=new ArrayList<String>();input.path("properties").fieldNames().forEachRemaining(fields::add);assertThat(fields).containsExactlyInAnyOrder("fingerprint","confirmation");
        // 断言 view中的 additionalProperties为假。
        // 计算当前配置项对应的接口路径。
        var view=schemas.path("OwnedKnowledgeUploadView");assertThat(view.path("additionalProperties").asBoolean(true)).isFalse();
        // 断言 view中的 properties为真。
        // 断言 view中的 properties为假。
        assertThat(view.path("properties").has("fingerprint")).isTrue();assertThat(view.path("properties").has("objectKey")).isFalse();assertThat(view.path("properties").has("leaseToken")).isFalse();
        // 选取document中的 paths、/api/v1/admin/knowledge/uploads/{fileId}/cleanup、post、requestBody、消息内容、application/json、schema、$ref作为断言对象，后续检查其值、状态或可见性。
        assertThat(document.path("paths").path("/api/v1/admin/knowledge/uploads/{fileId}/cleanup").path("post").path("requestBody").path("content").path("application/json").path("schema").path("$ref").asText()).endsWith("/OwnedKnowledgeUploadCleanupRequest");
    }
    // 配置本次知识附件清理场景的依赖与故障控制。
    void configure(){
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 确认外部调用发生在数据库事务之外。
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            // 从 合成上游当前故障模式 读取线程安全的当前值，保存到 当前状态。
            assertNoTransaction();Object answer=inv.callRealMethod();String current=mode.get();
            // 断言 releasePut.await(20,TimeUnit.SECONDS)为真。
            // 按 (current.equals("STALL_PUT") 条件决定是否处理当前请求或退出等待。
            if(current.equals("STALL_PUT")){putApplied.countDown();assertThat(releasePut.await(20,TimeUnit.SECONDS)).isTrue();}
            // 按 (current.equals("FAIL_OWN_UPLOAD") 条件决定是否处理当前请求或退出等待。
            if(current.equals("FAIL_OWN_UPLOAD"))throw new IllegalStateException("synthetic retained own put");
            // 返回answer，供场景后续操作或断言复用。
            return answer;
        // 把故障回调绑定到指定的监视方法。
        }).when(p.objects()).put(anyString(),anyString(),any(),anyString());
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 将同步或资源故障转为明确的测试失败。
            // 确认外部调用发生在数据库事务之外。
            // 按 (mode.get() 条件决定是否处理当前请求或退出等待。
            assertNoTransaction();if(mode.get().equals("FAIL_OWN_UPLOAD"))throw new IllegalStateException("synthetic retained own delete");
            // 原子累计一次调用或已完成事件。
            // 保存 存储键或测试幂等键，供后续测试步骤使用。
            deleteCalls.incrementAndGet();String key=inv.getArgument(1);
            // 提供核对数据库事实的 JDBC 模板。
            var row=p.jdbc().queryForMap("SELECT f.status,c.status AS cleanup_status,c.delete_attempt_count FROM sys_file_object f JOIN ops_knowledge_upload_cleanup c ON c.file_id=f.id WHERE f.object_key=? AND f.bucket=?",key,p.bucket());
            // 断言 状态 字段值等于 "FAILED"。
            // 断言 cleanup_status 字段值等于 "RUNNING"。
            // 断言 delete_attempt_count 字段值位于范围 1,3。
            assertThat(row.get("status")).isEqualTo("FAILED");assertThat(row.get("cleanup_status")).isEqualTo("RUNNING");assertThat(Integer.parseInt(row.get("delete_attempt_count").toString())).isBetween(1,3);
            // 断言 p.jdbc().queryForObject("SELECT COUNT(*) FROM ai_knowledge_version v JOIN sys_file_object f ON…为零。
            assertThat(p.jdbc().queryForObject("SELECT COUNT(*) FROM ai_knowledge_version v JOIN sys_file_object f ON f.id=v.file_id WHERE f.object_key=? AND f.bucket=?",Integer.class,key,p.bucket())).isZero();
            // 按 (mode.get() 条件决定是否处理当前请求或退出等待。
            if(mode.get().equals("NOOP_DELETE"))return null;
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            // 原子累计一次调用或已完成事件。
            Object result=inv.callRealMethod();completedDeletes.incrementAndGet();
            // 按 (mode.get() 条件决定是否处理当前请求或退出等待。
            // 返回本次实际结果，供调用方继续处理和校验。
            if(mode.get().equals("DELETE_ACK_LOSS"))throw new IllegalStateException("synthetic delete acknowledgement lost");return result;
        // 把故障回调绑定到指定的监视方法。
        }).when(p.objects()).delete(anyString(),anyString());
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 确认外部调用发生在数据库事务之外。
            // 原子累计一次调用或已完成事件。
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            // 从 合成上游当前故障模式 读取线程安全的当前值，保存到 当前状态。
            assertNoTransaction();heads.incrementAndGet();Object result=inv.callRealMethod();String current=mode.get();
            // 断言 releaseHead.await(20,TimeUnit.SECONDS)为真。
            // 通过原子条件只触发一次当前故障，避免递归或重复撤权干扰后续恢复。
            if(current.equals("BLOCK_HEAD")&&headBlocked.compareAndSet(false,true)){headEntered.countDown();assertThat(releaseHead.await(20,TimeUnit.SECONDS)).isTrue();}
            // 按 (current.equals("REVOKE_AFTER_HEAD") 条件决定是否处理当前请求或退出等待。
            // 撤销数据库当前授权，使已签发令牌进入权限失效场景。
            if(current.equals("REVOKE_AFTER_HEAD")){mode.set("NORMAL");p.revoke();}
            // 按 (current.equals("REFERENCE_AFTER_HEAD") 条件决定是否处理当前请求或退出等待。
            // 提供核对数据库事实的 JDBC 模板。
            if(current.equals("REFERENCE_AFTER_HEAD")){mode.set("NORMAL");p.jdbc().update("UPDATE sys_user SET avatar_file_id=? WHERE id="+p.operatorUserId(),target);}
            // 返回本次实际结果，供调用方继续处理和校验。
            return result;
        // 把故障回调绑定到指定的监视方法。
        }).when(p.presence()).exists(anyString(),anyString());
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 保存 业务状态、验收用例名称，供后续测试步骤使用。
            // 保存 业务状态，供后续测试步骤使用。
            // 保存 验收用例名称，供后续测试步骤使用。
            org.springframework.transaction.TransactionStatus status=inv.getArgument(0);String name=TransactionSynchronizationManager.getCurrentTransactionName();
            // 原子切换故障标记，确保该注入点只触发一次。
            boolean lose=status.isNewTransaction()&&name!=null&&name.endsWith("KnowledgeUploadCleanupTransactions.complete")&&loseCommit.compareAndSet(true,false);
            // 断言 status.isCompleted()为真。
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            // 原子累计一次调用或已完成事件。
            // 将当前异常向外传播，使依赖故障或同步失败不能被误判为正常结果。
            // 返回answer，供场景后续操作或断言复用。
            Object answer=inv.callRealMethod();if(lose){assertThat(status.isCompleted()).isTrue();lostCommits.incrementAndGet();throw new org.springframework.transaction.TransactionSystemException("synthetic cleanup commit acknowledgement lost");}return answer;
        // 把故障回调绑定到指定的监视方法。
        }).when(p.transactions()).commit(any(org.springframework.transaction.TransactionStatus.class));
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            Object result=inv.callRealMethod();
            // 按 (mode.get() 条件决定是否处理当前请求或退出等待。
            // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
            if(mode.get().equals("REVOKE_AFTER_LIST_READ")){mode.set("NORMAL");CompletableFuture.runAsync(p::revoke).get(5,TimeUnit.SECONDS);}
            // 返回本次实际结果，供调用方继续处理和校验。
            return result;
        // 把故障回调绑定到指定的监视方法。
        }).when(p.cleanups()).listOwned(anyLong(),anyString(),nullable(Long.class),anyInt());
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            Object result=inv.callRealMethod();
            // 按 (mode.get() 条件决定是否处理当前请求或退出等待。
            // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
            if(mode.get().equals("REVOKE_AFTER_DETAIL_READ")){mode.set("NORMAL");CompletableFuture.runAsync(p::revoke).get(5,TimeUnit.SECONDS);}
            // 返回本次实际结果，供调用方继续处理和校验。
            return result;
        // 把故障回调绑定到指定的监视方法。
        }).when(p.cleanups()).findOwned(anyLong(),anyLong(),anyString(),anyBoolean());
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            Object result=inv.callRealMethod();
            // 当 mode.get().equals("REVOKE_AFTER_VALIDATE_READ")&&Boolean.TRUE.equals(inv.getArgument(1))&&result instanceof T… 成立时进入该场景分支。
            if(mode.get().equals("REVOKE_AFTER_VALIDATE_READ")&&Boolean.TRUE.equals(inv.getArgument(1))&&result instanceof Task task&&"RUNNING".equals(task.status())){
                // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
                // 设置原子状态或故障模式。
                mode.set("NORMAL");CompletableFuture.runAsync(p::revoke).get(5,TimeUnit.SECONDS);
            }
            // 当 mode.get().equals("REVOKE_AFTER_COMPLETED_READ")&&result instanceof Task task&&"COMPLETED".equals(task.status… 成立时进入该场景分支。
            if(mode.get().equals("REVOKE_AFTER_COMPLETED_READ")&&result instanceof Task task&&"COMPLETED".equals(task.status())){
                // 保存 验收用例名称，供后续测试步骤使用。
                String name=TransactionSynchronizationManager.getCurrentTransactionName();
                // 当 name!=null&&name.endsWith("KnowledgeUploadCleanupTransactions.completedIfRecorded") 成立时进入该场景分支。
                if(name!=null&&name.endsWith("KnowledgeUploadCleanupTransactions.completedIfRecorded")){
                    // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
                    // 设置原子状态或故障模式。
                    mode.set("NORMAL");CompletableFuture.runAsync(p::revoke).get(5,TimeUnit.SECONDS);
                }
            }
            // 当 mode.get().equals("REVOKE_AFTER_CLAIM_COMPLETED_READ")&&Boolean.TRUE.equals(inv.getArgument(1))&&result insta… 成立时进入该场景分支。
            if(mode.get().equals("REVOKE_AFTER_CLAIM_COMPLETED_READ")&&Boolean.TRUE.equals(inv.getArgument(1))&&result instanceof Task claimTask&&"COMPLETED".equals(claimTask.status())){
                // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
                // 设置原子状态或故障模式。
                mode.set("NORMAL");CompletableFuture.runAsync(p::revoke).get(5,TimeUnit.SECONDS);
            }
            // 返回本次实际结果，供调用方继续处理和校验。
            return result;
        // 把故障回调绑定到指定的监视方法。
        }).when(p.cleanups()).findTask(anyLong(),anyBoolean());
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv -> {
            // 保存 action、当前状态，供后续测试步骤使用。
            // 保存 action，供后续测试步骤使用。
            // 从 合成上游当前故障模式 读取线程安全的当前值，保存到 当前状态。
            String action=inv.getArgument(0);String current=mode.get();
            // 保存 任务租约或认领结果，供后续测试步骤使用。
            boolean claim=current.equals("REVOKE_AFTER_CLAIM_AUDIT")&&"KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED".equals(action);
            // 保存 attempt，供后续测试步骤使用。
            boolean attempt=current.equals("REVOKE_AFTER_DELETE_ATTEMPT_AUDIT")&&"KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED".equals(action);
            // 保存 索引完成确认服务，供后续测试步骤使用。
            boolean completion=current.equals("REVOKE_AFTER_COMPLETION_AUDIT")&&"KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED".equals(action);
            // 按 (!claim&&!attempt&&!completion) 条件决定是否处理当前请求或退出等待。
            // 返回空值，表示当前路径没有需要交付给调用方的结果。
            if(!claim&&!attempt&&!completion){inv.callRealMethod();return null;}
            // 断言 当前线程是否处于数据库事务中为真。
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            // 统计目标业务对应的审计行，检查幂等性与事务原子性。
            int audits=audits(action,target);
            // 执行被监视对象的真实方法，再由故障回调控制返回前后的撤权窗口。
            inv.callRealMethod();
            // 断言 audits(action,target)等于 audits+1。
            assertThat(audits(action,target)).isEqualTo(audits+1);
            // 设置原子状态或故障模式。
            mode.set("NORMAL");
            // 在另一线程提交数据库撤权，并等待其完成，确保最终权限复查能观察独立提交。
            CompletableFuture.runAsync(p::revoke).get(5,TimeUnit.SECONDS);
            // 返回空值，表示当前路径没有需要交付给调用方的结果。
            return null;
        // 把故障回调绑定到指定的监视方法。
        }).when(p.cleanups()).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
    }
    // 断言外部对象存储或索引调用发生在数据库事务外。
    void assertNoTransaction(){assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();}
    // 从业务返回数据中提取标识。
    // 参数 content：消息或文档内容。
    long id(String content){return p.jdbc().queryForObject("SELECT id FROM sys_file_object WHERE sha256=UNHEX(SHA2(?,256)) AND status IN ('FAILED','UPLOADING')",Long.class,content);}
    // 读取当前业务状态，供请求前后事实比较。
    // 参数 id：当前操作的业务主键。
    String state(long id){return p.jdbc().queryForObject("SELECT status FROM sys_file_object WHERE id=?",String.class,id);}
    // 统计当前附件的清理任务记录。
    int taskCount(){return p.jdbc().queryForObject("SELECT COUNT(*) FROM ops_knowledge_upload_cleanup",Integer.class);}
    // 统计或读取附件清理结果回执。
    // 参数 id：当前操作的业务主键。
    int receipts(long id){return audits("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED",id);}
    // 统计目标业务对应的审计行，检查幂等性与事务原子性。
    // 参数 action：需要触发并核对错误的业务调用；id：当前操作的业务主键。
    int audits(String action,long id){return p.jdbc().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code=? AND target_id=(SELECT CAST(id AS CHAR) FROM ops_knowledge_upload_cleanup WHERE file_id=?)",Integer.class,action,id);}
    // 生成当前夹具的对象存储键。
    // 参数 id：当前操作的业务主键。
    String key(long id){return p.jdbc().queryForObject("SELECT object_key FROM sys_file_object WHERE id=?",String.class,id);}
    // 检查索引或对象是否真实存在。
    // 参数 id：当前操作的业务主键。
    // 读取远程对象元信息。
    // 返回本次并发尝试的成功或拒绝标记，供主测试统计。
    // 捕获同步或依赖异常，将故障转为测试失败并保留原因。
    // 将当前异常向外传播，使依赖故障或同步失败不能被误判为正常结果。
    boolean exists(long id)throws Exception {try{p.minio().statObject(io.minio.StatObjectArgs.builder().bucket(p.bucket()).object(key(id)).build());return true;}catch(io.minio.errors.ErrorResponseException absent){if(absent.errorResponse().code().equals("NoSuchKey"))return false;throw absent;}}
    // 恢复清理测试所需的合成对象字节。
    // 参数 id：当前操作的业务主键；content：消息或文档内容。
    // 把合成文本按 UTF-8 编码为传输或摘要计算所需字节。
    // 以合成文件字节创建输入流，供对象存储上传或图片解析。
    void restoreObject(long id,String content)throws Exception {byte[] bytes=content.getBytes(java.nio.charset.StandardCharsets.UTF_8);p.minio().putObject(io.minio.PutObjectArgs.builder().bucket(p.bucket()).object(key(id)).contentType("text/plain").stream(new java.io.ByteArrayInputStream(bytes),bytes.length,-1).build());}
    // 移除场景主动创建的对象，以模拟外部存储状态变化。
    // 参数 id：当前操作的业务主键。
    void removeFixtureObject(long id)throws Exception {p.minio().removeObject(io.minio.RemoveObjectArgs.builder().bucket(p.bucket()).object(key(id)).build());}
    // 安装合成数据库触发器，让指定审计写入失败。
    // 参数 action：需要触发并核对错误的业务调用。
    void rejectAudit(String action){p.jdbc().execute("CREATE TRIGGER reject_knowledge_cleanup_audit BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='"+action+"' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic cleanup audit rejection'; END IF; END");}
    // 撤掉场景安装的故障触发器。
    void dropTrigger(){p.jdbc().execute("DROP TRIGGER reject_knowledge_cleanup_audit");}
    // 从预览中提取清理确认所绑定的指纹。
    // 参数 id：当前操作的业务主键；token：当前身份的 Bearer 令牌，空值表示匿名。
    String fingerprint(long id,String token)throws Exception{return data(call("owned-detail","GET",BASE+"/"+id,token,null,200)).path("fingerprint").asText();}
    // 构造本场景业务请求的明确字段，绑定预期版本、会话状态或确认指纹。
    // 参数 fp：附件清理确认指纹。
    Map<String,String> body(String fp){return Map.of("fingerprint",fp,"confirmation","DELETE_UNREGISTERED_UPLOAD");}
    // 调用显式附件清理入口并检查其返回。
    // 参数 name：验收步骤名称；id：当前操作的业务主键；token：当前身份的 Bearer 令牌，空值表示匿名；fp：附件清理确认指纹；expected：预期业务值或 HTTP 状态。
    HttpResponse<String> cleanup(String name,long id,String token,String fp,int... expected)throws Exception{return cleanup(name,"POST",id,token,fp,expected);}
    // 调用显式附件清理入口并检查其返回。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；id：当前操作的业务主键；token：当前身份的 Bearer 令牌，空值表示匿名；fp：附件清理确认指纹；expected：预期业务值或 HTTP 状态。
    HttpResponse<String> cleanup(String name,String method,long id,String token,String fp,int... expected)throws Exception{return call(name,method,BASE+"/"+id+"/cleanup",token,body(fp),expected);}
    // 解析统一响应包并返回 data 业务节点。
    // 参数 response：实际 HTTP 响应。
    JsonNode data(HttpResponse<String> response)throws Exception{return p.mapper().readTree(response.body()).path("data");}
    // 原样发送 JSON 文本，以覆盖格式错误、额外字段等输入边界。
    // 参数 name：验收步骤名称；id：当前操作的业务主键；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；expected：预期 HTTP 状态码。
    HttpResponse<String> raw(String name,long id,String token,String body,int... expected)throws Exception{return send(name,"POST",BASE+"/"+id+"/cleanup",token,body,"application/json",expected);}
    // 按给定名称、身份和预期状态发送请求，并检查响应，保留可核对的验收结果。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；expected：预期 HTTP 状态码。
    HttpResponse<String> call(String name,String method,String path,String token,Object body,int... expected)throws Exception{return send(name,method,path,token,body==null?null:p.mapper().writeValueAsString(body),"application/json",expected);}
    // 组装或发送含实际文件字节的 multipart 上传请求。
    // 参数 name：验收步骤名称；token：当前身份的 Bearer 令牌，空值表示匿名；content：消息或文档内容；expected：预期业务值或 HTTP 状态。
    HttpResponse<String> upload(String name,String token,String content,int... expected)throws Exception {
        // 保存 multipart 字段分隔标记、请求负载、事件业务数据、验收用例名称、filename，供后续测试步骤使用。
        // 保存 multipart 字段分隔标记，供后续测试步骤使用。
        // 保存 请求负载、事件业务数据、验收用例名称、filename，供后续测试步骤使用。
        String boundary="CleanupSynthetic"+UUID.randomUUID();String body="--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"guide.txt\"\r\nContent-Type: text/plain\r\n\r\n"+content+"\r\n--"+boundary+"--\r\n";
        // 返回send(name,"POST","/admin/knowledge/sources/"+p.source()+"/versions",token,body,"multipart/form…，供场景后续操作或断言复用。
        return send(name,"POST","/admin/knowledge/sources/"+p.source()+"/versions",token,body,"multipart/form-data; boundary="+boundary,expected);
    }
    // 发送测试 HTTP 请求或本地桩响应，保持调用结果可验证。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；type：SSE 事件类型；expected：预期 HTTP 状态码。
    HttpResponse<String> send(String name,String method,String path,String token,String body,String type,int... expected)throws Exception {
        // 为请求设置 Bearer 令牌，让真实过滤器执行身份及当前权限检查。
        // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
        // 仅在提供身份令牌时添加 Bearer 认证头。
        var request=HttpRequest.newBuilder(p.uri(path)).timeout(Duration.ofSeconds(30));if(token!=null)request.header("Authorization","Bearer "+token);
        // 仅在携带请求体时声明 JSON 内容类型，并按指定方法发送内容。
        // 按 (!method.equals("GET") 条件决定是否处理当前请求或退出等待。
        if(!method.equals("GET"))request.header("Origin","http://localhost:5173");if(body!=null)request.header("Content-Type",type);
        // 发送测试 HTTP 请求或本地桩响应，保持调用结果可验证。
        var response=p.http().send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
        // 选取HTTP 响应状态码作为断言对象，后续检查其值、状态或可见性。
        // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
        requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isIn(Arrays.stream(expected).boxed().toList());
        // 按 (response.statusCode() 条件决定是否处理当前请求或退出等待。
        if(response.statusCode()<300&&!name.contains("audit"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
        // 返回HTTP 响应，供场景后续操作或断言复用。
        assertThat(response.body()).doesNotContain(p.password(),p.access(),p.secret(),p.bucket(),"objectKey","leaseToken","jdbc:","synthetic cleanup audit rejection","synthetic delete acknowledgement");return response;
    }
    // 在用例结束后归档请求状态和业务事实，保留失败时的已完成步骤。
    // 确定当前场景的验收证据或合成资源文件路径。
    // 创建本次验收证据的父目录，供结果写出。
    // 将请求与业务事实以可读 JSON 归档到测试输出目录。
    void save()throws Exception {var file=Path.of(p.cleanupGate());Files.createDirectories(file.toAbsolutePath().getParent());p.mapper().writerWithDefaultPrettyPrinter().writeValue(file.toFile(),Map.of("completed",complete,"requests",requests,"facts",facts,"scope","Actual JWT/multipart/MySQL/Redis/private MinIO; logical test clock quiet/lease expiry; bounded explicit owned cleanup; all production HEAD/DELETE delegates outside SQL transactions","limitations","Synthetic TXT and injected acknowledgement/audit/grant/reference faults; paused live PUT is resumed, no OS death; no actual ten-minute wait, arbitrary late PUT, external ABA, multi-instance/SLA or UI acceptance"));}
}
