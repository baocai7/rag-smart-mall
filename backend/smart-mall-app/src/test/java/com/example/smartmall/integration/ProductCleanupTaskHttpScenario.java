// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.*;import com.example.smartmall.search.domain.*;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;

// 延续真实修复及预览场景；各次物理删除都由生产调度器执行。
/** Continuation of real repair/preview fixture. Production schedulers perform every deletion. */
// 验证索引清理任务与远程删除的集成行为。
final class ProductCleanupTaskHttpScenario {
 // 创建保留插入顺序的验收事实映射。
 // 保存 被测接口基础路径，供本类场景共享。
 // 保存 共享重建测试夹具，供本类场景共享。
 // 保存 场景是否走完所有断言的标志，供后续测试步骤使用。
 static final String BASE="/admin/catalog/index-cleanups";final ProductRepairWorkflowHost f;final Map<String,Object> facts=new LinkedHashMap<>();boolean completed;
 // 更新共享重建测试夹具，供当前场景后续步骤读取。
 ProductCleanupTaskHttpScenario(ProductRepairWorkflowHost f){this.f=f;}
 // 在宿主提供的真实服务与 HTTP 入口上运行可复用验收场景。
 // 参数 admin：管理员访问令牌；operator：商品运营访问令牌；customer：顾客访问令牌。
 void run(String admin,String operator,String customer)throws Exception{
  // 断言 f.context().getBeansOfType(ProductCleanupScheduler.class)的数量为 1。
  assertThat(f.context().getBeansOfType(ProductCleanupScheduler.class)).hasSize(1);
  // 创建并发信号闩以固定测试交错顺序。
  // 创建原子故障开关。
  // 创建线程安全调用计数器。
  var entered2=new CountDownLatch(1);var release2=new CountDownLatch(1);var entered4=new CountDownLatch(1);var release4=new CountDownLatch(1);var block2=new AtomicBoolean(true);var block4=new AtomicBoolean(true);var removalInvocations=new AtomicInteger();
  // 断言 release2.await(15,TimeUnit.SECONDS)为真。
  doAnswer(i->{var index=(ProductSearchIndexContract)i.getArgument(0);removalInvocations.incrementAndGet();if(index.version()==2&&block2.compareAndSet(true,false)){entered2.countDown();assertThat(release2.await(15,TimeUnit.SECONDS)).isTrue();}return i.callRealMethod();}).when(f.cleanupRemoval()).remove(any(),anyString());
  // 断言 release4.await(15,TimeUnit.SECONDS)为真。
  doAnswer(i->{var claim=(ProductCleanupClaim)i.getArgument(0);if(claim.task().generation()==4&&block4.compareAndSet(true,false)){entered4.countDown();assertThat(release4.await(15,TimeUnit.SECONDS)).isTrue();}return i.callRealMethod();}).when(f.cleanupExecutor()).execute(any());
  // 进入需要故障恢复或异常断言保护的测试步骤。
  try{
   // 场景 deletion-anonymous-history：以匿名身份验证认证边界，预期 401（未认证拒绝）。
   // 场景 deletion-operator-history：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
   // 场景 deletion-customer-history：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
   f.call("deletion-anonymous-history","GET",BASE,null,null,null,401);f.call("deletion-operator-history","GET",BASE,operator,null,null,403);f.call("deletion-customer-history","GET",BASE,customer,null,null,403);
   // 从清理候选页选取符合当前场景的索引候选。
   // 提交显式操作确认并申请任务。
   // 提供场景共用的 JSON 编解码器。
   var candidate2=candidate(admin,2);var candidate4=candidate(admin,4);var request2=request(candidate2);String encoded=f.mapper().writeValueAsString(request2);
   // 场景 deletion-duplicate-field：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
   f.raw("deletion-duplicate-field","POST",BASE,admin,encoded.replace("\"confirmation\":\"DELETE_INDEX\"","\"confirmation\":\"DELETE_INDEX\",\"confirmation\":\"DELETE_INDEX\""),400);
   // 创建保留插入顺序的验收事实映射。
   // 记录当前业务事实。
   // 场景 deletion-confirmation-exact：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
   // 场景 deletion-query-scope：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
   // 场景 deletion-operator-cannot-confirm：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
   var wrong=new LinkedHashMap<>(request2);wrong.put("confirmation","DELETE");f.call("deletion-confirmation-exact","POST",BASE,admin,null,wrong,400);f.call("deletion-query-scope","POST",BASE+"?namespace=other",admin,null,request2,400);f.call("deletion-operator-cannot-confirm","POST",BASE,operator,null,request2,403);
   // 创建保留插入顺序的验收事实映射。
   // 记录当前业务事实。
   // 场景 deletion-uuid-conflict：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
   wrong=new LinkedHashMap<>(request2);wrong.put("indexUuid","wrong-uuid");f.call("deletion-uuid-conflict","POST",BASE,admin,null,wrong,409);
   // 场景 deletion-active-protected：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
   // 从清理候选页选取符合当前场景的索引候选。
   // 创建保留插入顺序的验收事实映射。
   // 记录当前业务事实。
   var active=candidate(admin,6);wrong=new LinkedHashMap<>(request(active));wrong.put("candidateFingerprint","a".repeat(64));f.call("deletion-active-protected","POST",BASE,admin,null,wrong,409);
   // 撤销当前索引维护权限。
   f.revokeMaintenance();
   // 场景 deletion-current-permission-revoked：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
   // 场景 deletion-current-permission-revoked：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
   // 无论断言是否成功，都恢复当前数据库授权。
   try{f.call("deletion-current-permission-revoked","POST",BASE,admin,null,request2,403);}finally{f.restoreMaintenance();}
   // 创建场景所需线程池，支持受控并发或心跳调度。
   // 保存 task2，供后续测试步骤使用。
   var pool=Executors.newFixedThreadPool(2);String task2;
   // 断言 b.get(15,TimeUnit.SECONDS)中的 主键等于 task2。
   // 场景 deletion-concurrent-admission-a：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
   // 场景 deletion-concurrent-admission-b：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
   // 在有限超时内取得异步结果，确保并发操作实际完成。
   // 无论断言是否成功，都回收测试执行器。
   // 断言 pool.awaitTermination(10,TimeUnit.SECONDS)为真。
   try{var a=pool.submit(()->f.json("deletion-concurrent-admission-a","POST",BASE,admin,null,request2,202));var b=pool.submit(()->f.json("deletion-concurrent-admission-b","POST",BASE,admin,null,request2,202));task2=a.get(15,TimeUnit.SECONDS).path("id").asText();assertThat(b.get(15,TimeUnit.SECONDS).path("id").asText()).isEqualTo(task2);}finally{pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
   // 断言 entered2.await(15,TimeUnit.SECONDS)为真。
   assertThat(entered2.await(15,TimeUnit.SECONDS)).isTrue();
   // 断言 running中的 reservedDeleteAttempts等于 1。
   // 场景 deletion-during-remote-guard：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
   var running=f.json("deletion-during-remote-guard","GET",BASE+"/"+task2,admin,null,null,200);assertThat(running.path("reservedDeleteAttempts").asInt()).isEqualTo(1);
   // 提供核对数据库事实的 JDBC 模板。
   // 在指定超时内等待并发屏障或业务条件成立。
   var hb=f.jdbc().queryForObject("SELECT heartbeat_at FROM ops_product_index_cleanup WHERE id=?",java.sql.Timestamp.class,task2);f.await("cleanup-independent-heartbeat",()->f.jdbc().queryForObject("SELECT heartbeat_at FROM ops_product_index_cleanup WHERE id=?",java.sql.Timestamp.class,task2).after(hb));
   // 场景 deletion-too-late-to-cancel：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
   f.call("deletion-too-late-to-cancel","POST",BASE+"/"+task2+"/cancel",admin,null,Map.of("confirmed",true),409);
   // 断言 exists(2)为真。
   // 设置并发屏障或任务租约，固定测试交错顺序。
   // 释放对应信号闩，让等待线程继续处理。
   // 在指定超时内等待并发屏障或业务条件成立。
   hold(true);release2.countDown();f.await("cleanup-new-alias-review",()->status(task2).equals("REVIEW_REQUIRED"));assertThat(exists(2)).isTrue();
   // 场景 deletion-resume-still-protected：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
   // 设置并发屏障或任务租约，固定测试交错顺序。
   f.call("deletion-resume-still-protected","POST",BASE+"/"+task2+"/resume",admin,null,resume(candidate2),409);hold(false);
   // 断言 exists(2)为假。
   // 从清理候选页选取符合当前场景的索引候选。
   // 场景 deletion-explicit-reauthorization：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
   // 在指定超时内等待并发屏障或业务条件成立。
   var refreshed=candidate(admin,2);f.json("deletion-explicit-reauthorization","POST",BASE+"/"+task2+"/resume",admin,null,resume(refreshed),202);f.await("cleanup-exact-generation2-deleted",()->status(task2).equals("COMPLETED"));assertThat(exists(2)).isFalse();
   // 断言 done中的 outcome等于 "DELETE_CONFIRMED"。
   // 场景 deletion-completed-detail：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
   // 断言 done中的 reservedDeleteAttempts等于 2。
   // 断言 f.json("deletion-original-request-replay","POST",BASE,admin,null,request2,202)中的 主键等于 task2。
   var done=f.json("deletion-completed-detail","GET",BASE+"/"+task2,admin,null,null,200);assertThat(done.path("outcome").asText()).isEqualTo("DELETE_CONFIRMED");assertThat(done.path("reservedDeleteAttempts").asInt()).isEqualTo(2);assertThat(f.json("deletion-original-request-replay","POST",BASE,admin,null,request2,202).path("id").asText()).isEqualTo(task2);
   // 断言 entered4.await(15,TimeUnit.SECONDS)等于 "CANCELLED"。
   // 提交显式操作确认并申请任务。
   // 场景 deletion-cancellable-task：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
   // 断言 entered4.await(15,TimeUnit.SECONDS)为真。
   // 场景 deletion-cancel-before-first-permit：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
   // 场景 deletion-cancel-natural-replay：重复提交以检验幂等重放或冲突处理，预期 200（成功响应）。
   // 释放对应信号闩，让等待线程继续处理。
   // 断言 exists(4)为真。
   // 断言 f.json("deletion-cancelled-request-replay","POST",BASE,admin,null,request4,202)中的 状态等于 "CANCELLED"。
   var request4=request(candidate4);String task4=f.json("deletion-cancellable-task","POST",BASE,admin,null,request4,202).path("id").asText();assertThat(entered4.await(15,TimeUnit.SECONDS)).isTrue();f.json("deletion-cancel-before-first-permit","POST",BASE+"/"+task4+"/cancel",admin,null,Map.of("confirmed",true),200);f.json("deletion-cancel-natural-replay","POST",BASE+"/"+task4+"/cancel",admin,null,Map.of("confirmed",true),200);release4.countDown();assertThat(exists(4)).isTrue();assertThat(f.json("deletion-cancelled-request-replay","POST",BASE,admin,null,request4,202).path("status").asText()).isEqualTo("CANCELLED");
   // 断言 exists(4)为假。
   // 从清理候选页选取符合当前场景的索引候选。
   // 场景 deletion-reconfirm-cancelled-task：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
   // 在指定超时内等待并发屏障或业务条件成立。
   var fresh4=candidate(admin,4);f.json("deletion-reconfirm-cancelled-task","POST",BASE+"/"+task4+"/resume",admin,null,resume(fresh4),202);f.await("cleanup-exact-generation4-deleted",()->status(task4).equals("COMPLETED"));assertThat(exists(4)).isFalse();
   // 断言 first中的 结果列表、主键等于 task4。
   // 场景 deletion-history-page1：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
   // 场景 deletion-history-page2：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
   // 断言 下一时点或下一轮结果中的 结果列表、主键等于 task2。
   // 断言 next.hasNonNull("nextCursor")为假。
   var first=f.json("deletion-history-page1","GET",BASE+"?limit=1",admin,null,null,200);var next=f.json("deletion-history-page2","GET",BASE+"?limit=1&cursor="+first.path("nextCursor").asText(),admin,null,null,200);assertThat(first.path("items").get(0).path("id").asText()).isEqualTo(task4);assertThat(next.path("items").get(0).path("id").asText()).isEqualTo(task2);assertThat(next.hasNonNull("nextCursor")).isFalse();
   // 断言 schema中的 additionalProperties等于 6。
   // 场景 deletion-openapi：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
   // 计算当前配置项对应的接口路径。
   // 断言 schema中的 additionalProperties为假。
   // 断言 schema中的 properties等于 6。
   // 断言 api中的 paths、post、responses为真。
   var api=f.mapper().readTree(f.call("deletion-openapi","GET","/v3/api-docs/admin",null,null,null,200).body());var schema=api.path("components").path("schemas").path("ProductIndexDeletionRequest");assertThat(schema.path("additionalProperties").asBoolean(true)).isFalse();assertThat(schema.path("properties").size()).isEqualTo(6);assertThat(api.path("paths").path("/api/v1"+BASE).path("post").path("responses").has("202")).isTrue();
   // 断言 f.json("deletion-current-search-unchanged","GET","/search/products?q=RepairProduct&mode=bm25",null,null,null,200)中的 结果列表等于 3。
   assertThat(f.json("deletion-current-search-unchanged","GET","/search/products?q=RepairProduct&mode=bm25",null,null,null,200).path("items").size()).isEqualTo(3);
   // 断言 exists(g)等于 8。
   // 断言 exists(g)为真。
   // 断言 exists(7)为假。
   // 核对读别名实际指向预期代际。
   // 断言 f.embeddings().get()等于 8。
   for(int g:List.of(1,3,5,6))assertThat(exists(g)).isTrue();assertThat(exists(7)).isFalse();f.aliasIs(6);assertThat(f.embeddings().get()).isEqualTo(8);
   // 断言 f.jdbc().queryForObject("SELECT COUNT(*) FROM ops_product_index_cleanup WHERE namespace=?",Int…等于 2。
   // 断言 f.jdbc().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_C…等于 11。
   assertThat(f.jdbc().queryForObject("SELECT COUNT(*) FROM ops_product_index_cleanup WHERE namespace=?",Integer.class,f.deploymentNamespace())).isEqualTo(2);assertThat(f.jdbc().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_CLEANUP'",Integer.class)).isEqualTo(11);
   // 记录completedCleanupTasks、actualDeletedGenerations、retainedGenerations、活跃索引代际，供最终验收证据核对。
   // 记录explicitFixtures，供最终验收证据核对。
   // 仅在前面的业务断言全部通过后，将场景标记为完成。
   facts.putAll(Map.of("completedCleanupTasks",2,"actualDeletedGenerations",List.of(2,4),"retainedGenerations",List.of(1,3,5,6),"activeGeneration",6,"reservedDeleteAttempts",3,"removalPortInvocations",removalInvocations.get(),"extraModelCalls",0,"manualWorkerCalls",0,"independentHeartbeatObserved",true,"cleanupAuditRows",11));facts.put("explicitFixtures",List.of("port and worker barriers","new alias on confirmed target2 then removal","database maintenance permission revoke/restore","preexisting preview history fixtures"));completed=true;
  // 无论断言是否成功，都释放阻塞线程。
  // 释放对应信号闩，让等待线程继续处理。
  }finally{release2.countDown();release4.countDown();}
 }
 // 从清理候选页选取符合当前场景的索引候选。
 // 参数 admin：管理员访问令牌；generation：待观察或操作的索引代际。
 // 场景 deletion-read-fresh-candidates：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
 // 遍历返回页中的业务记录，逐项核对可见性或选择符合条件的候选。
 // 当前测试前置条件或等待结果不成立，直接报告断言失败。
 JsonNode candidate(String admin,int generation)throws Exception{var page=f.json("deletion-read-fresh-candidates","GET",f.cleanupPath(),admin,null,null,200);for(var c:page.path("items"))if(c.path("generation").asInt()==generation)return c;throw new AssertionError("Synthetic cleanup candidate missing");}
 // 提交当前显式确认或操作请求，并返回任务结果。
 // 参数 c：本次索引契约或清理候选。
 Map<String,Object> request(JsonNode c){return Map.of("requestId",UUID.randomUUID().toString(),"sourceJobId",c.path("jobId").asText(),"physicalIndex",c.path("physicalIndex").asText(),"indexUuid",c.path("indexUuid").asText(),"candidateFingerprint",c.path("candidateFingerprint").asText(),"confirmation","DELETE_INDEX");}
 // 绑定当前物理索引、UUID 和候选指纹，构造新的显式删除授权。
 // 参数 c：本次索引契约或清理候选。
 Map<String,Object> resume(JsonNode c){return Map.of("physicalIndex",c.path("physicalIndex").asText(),"indexUuid",c.path("indexUuid").asText(),"candidateFingerprint",c.path("candidateFingerprint").asText(),"confirmation","DELETE_INDEX");}
 // 读取或断言业务状态，验证操作的实际流转。
 // 参数 id：当前操作的业务主键。
 String status(String id){return f.jdbc().queryForObject("SELECT status FROM ops_product_index_cleanup WHERE id=?",String.class,id);}
 // 检查索引或对象是否真实存在。
 // 参数 generation：待观察或操作的索引代际。
 boolean exists(int generation)throws Exception{return f.es().indices().exists(r->r.index(f.ns()+generation)).value();}
 // 设置并发屏障或任务租约，固定测试交错顺序。
 // 参数 add：本场景传入的 boolean 类型参数。
 void hold(boolean add)throws Exception{f.es().indices().updateAliases(r->r.actions(a->add?a.add(v->v.index(f.ns()+2).alias("synthetic-delete-http-hold").isWriteIndex(false)):a.remove(v->v.index(f.ns()+2).alias("synthetic-delete-http-hold").mustExist(true))));}
}
