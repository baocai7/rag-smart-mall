// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;
// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.*;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.*;import java.util.concurrent.*;

// 用历史待人工核对状态作夹具；当前核对入口只读取索引元数据，不执行删除。
/** Legacy review-only state fixtures; the endpoint itself may only read index metadata. */
// 验证索引清理任务的人工核对的集成行为。
final class ProductCleanupReconciliationHttpScenario {
 // 创建保留插入顺序的验收事实映射。
 // 保存 共享重建测试夹具，供本类场景共享。
 // 保存 场景是否走完所有断言的标志，供后续测试步骤使用。
 final ProductRepairWorkflowHost f;final Map<String,Object> facts=new LinkedHashMap<>();boolean completed;
 // 保存 被测接口基础路径、被测接口基础路径，供本类场景共享。
 static final String BASE=ProductCleanupTaskHttpScenario.BASE;
 // 更新共享重建测试夹具，供当前场景后续步骤读取。
 ProductCleanupReconciliationHttpScenario(ProductRepairWorkflowHost f){this.f=f;}
 // 在宿主提供的真实服务与 HTTP 入口上运行可复用验收场景。
 // 参数 admin：管理员访问令牌；operator：商品运营访问令牌；customer：顾客访问令牌。
 void run(String admin,String operator,String customer)throws Exception{
  // 读取实际远程删除调用次数，确认元数据核对没有发起删除。
  // 提供向量调用计数器或合成向量客户端。
  long before=removalInvocations();int models=f.embeddings().get();
  // 准备用户、角色与业务记录的合成夹具。
  long missing=seed(7,"synthetic-old-7");
  // 通过实际 ES 别名 API 原子调整读别名，构造指定活跃代际或别名保护状态。
  // 提供商品索引初始化与契约管理器。
  // 准备用户、角色与业务记录的合成夹具。
  f.productIndexes().provisionVersion(8);f.es().indices().updateAliases(r->r.actions(a->a.add(v->v.index(f.ns()+8).alias("synthetic-reconciliation-retained").isWriteIndex(false))));long replaced=seed(8,"synthetic-old-8");
  // 固定物理索引名、代际、向量维度与契约要求，避免跨代际误写。
  // 准备用户、角色与业务记录的合成夹具。
  String original5=f.indexInventory().inspect(new ProductSearchIndexContract(f.productIndexes().configuredContract().indexPrefix(),5,2)).indexUuid();long present=seed(5,original5);
  // 保存 请求资源路径、missing，供后续测试步骤使用。
  String path=BASE+"/"+missing;
  // 场景 reconciliation-anonymous：以匿名身份验证认证边界，预期 401（未认证拒绝）。
  // 场景 reconciliation-operator：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
  // 场景 reconciliation-customer：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
  f.call("reconciliation-anonymous","GET",path+"/reconciliation-preview",null,null,null,401);f.call("reconciliation-operator","GET",path+"/reconciliation-preview",operator,null,null,403);f.call("reconciliation-customer","GET",path+"/reconciliation-preview",customer,null,null,403);
  // 场景 reconciliation-scope-query：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
  f.call("reconciliation-scope-query","GET",path+"/reconciliation-preview?namespace=other",admin,null,null,400);
  // 断言 observation中的 observation等于 "INDEX_ABSENT"。
  // 通过 HTTP 取得人工核对所需的实时物理索引观察结果。
  // 断言 observation中的 canReconcile为真。
  // 根据实时核对结果构造显式确认内容。
  var observation=preview(admin,missing);assertThat(observation.path("observation").asText()).isEqualTo("INDEX_ABSENT");assertThat(observation.path("canReconcile").asBoolean()).isTrue();var command=confirmation(observation);
  // 场景 reconciliation-duplicate-observation：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
  // 提供场景共用的 JSON 编解码器。
  String encoded=f.mapper().writeValueAsString(command);f.raw("reconciliation-duplicate-observation","POST",path+"/reconcile",admin,encoded.replace("\"observedIndexUuid\":null","\"observedIndexUuid\":null,\"observedIndexUuid\":null"),400);
  // 创建保留插入顺序的验收事实映射。
  // 记录当前业务事实。
  // 场景 reconciliation-not-deletion-confirmation：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
  // 场景 reconciliation-operator-post：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
  var wrong=new LinkedHashMap<>(command);wrong.put("confirmation","DELETE_INDEX");f.call("reconciliation-not-deletion-confirmation","POST",path+"/reconcile",admin,null,wrong,400);f.call("reconciliation-operator-post","POST",path+"/reconcile",operator,null,command,403);
  // 提供核对数据库事实的 JDBC 模板。
  f.jdbc().execute("CREATE TRIGGER reject_reconciliation_http BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='PRODUCT_INDEX_CLEANUP_RECONCILED' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic HTTP reconciliation audit rejection'; END IF; END");
  // 断言 status(missing)等于 "REVIEW_REQUIRED"。
  // 场景 reconciliation-audit-rollback：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
  // 断言 audits(missing)为零。
  // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
  try{f.call("reconciliation-audit-rollback","POST",path+"/reconcile",admin,null,command,503);assertThat(status(missing)).isEqualTo("REVIEW_REQUIRED");assertThat(audits(missing)).isZero();}finally{f.jdbc().execute("DROP TRIGGER reject_reconciliation_http");}
  // 断言 a.get(15,TimeUnit.SECONDS)中的 状态等于 "COMPLETED"。
  // 创建场景所需线程池，支持受控并发或心跳调度。
  // 场景 reconciliation-concurrent-a：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
  // 场景 reconciliation-concurrent-b：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
  // 断言 b.get(15,TimeUnit.SECONDS)中的 状态等于 "COMPLETED"。
  // 无论断言是否成功，都回收测试执行器。
  // 断言 pool.awaitTermination(10,TimeUnit.SECONDS)为真。
  var pool=Executors.newFixedThreadPool(2);try{var a=pool.submit(()->f.json("reconciliation-concurrent-a","POST",path+"/reconcile",admin,null,command,200));var b=pool.submit(()->f.json("reconciliation-concurrent-b","POST",path+"/reconcile",admin,null,command,200));assertThat(a.get(15,TimeUnit.SECONDS).path("status").asText()).isEqualTo("COMPLETED");assertThat(b.get(15,TimeUnit.SECONDS).path("status").asText()).isEqualTo("COMPLETED");}finally{pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
  // 断言 audits(missing)等于 1。
  // 场景 reconciliation-natural-replay：重复提交以检验幂等重放或冲突处理，预期 200（成功响应）。
  assertThat(audits(missing)).isEqualTo(1);f.json("reconciliation-natural-replay","POST",path+"/reconcile",admin,null,command,200);
  // 创建保留插入顺序的验收事实映射。
  // 记录当前业务事实。
  // 场景 reconciliation-changed-replay-conflict：重复提交以检验幂等重放或冲突处理，预期 409（版本、状态或幂等冲突）。
  wrong=new LinkedHashMap<>(command);wrong.put("observedIndexUuid","different");f.call("reconciliation-changed-replay-conflict","POST",path+"/reconcile",admin,null,wrong,409);
  // 撤销当前索引维护权限。
  f.revokeMaintenance();
  // 场景 reconciliation-replay-current-permission：重复提交以检验幂等重放或冲突处理，预期 403（当前权限不足拒绝）。随后由 finally 恢复故障状态。
  // 场景 reconciliation-replay-current-permission：重复提交以检验幂等重放或冲突处理，预期 403（当前权限不足拒绝）。
  // 无论断言是否成功，都恢复当前数据库授权。
  try{f.call("reconciliation-replay-current-permission","POST",path+"/reconcile",admin,null,command,403);}finally{f.restoreMaintenance();}
  // 断言 replacement中的 observation等于 "UUID_REPLACED"。
  // 通过 HTTP 取得人工核对所需的实时物理索引观察结果。
  // 断言 replacement中的 currentIndexHasAliases为真。
  // 计算当前配置项对应的接口路径。
  var replacement=preview(admin,replaced);assertThat(replacement.path("observation").asText()).isEqualTo("UUID_REPLACED");assertThat(replacement.path("currentIndexHasAliases").asBoolean()).isTrue();String observedUuid=replacement.path("observedIndexUuid").asText();
  // 场景 reconciliation-replacement-proof-conflict：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
  // 根据实时核对结果构造显式确认内容。
  // 创建保留插入顺序的验收事实映射。
  // 记录当前业务事实。
  // 场景 reconciliation-replacement-retained：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
  var replacedCommand=confirmation(replacement);wrong=new LinkedHashMap<>(replacedCommand);wrong.put("observedIndexUuid","unobserved");f.call("reconciliation-replacement-proof-conflict","POST",BASE+"/"+replaced+"/reconcile",admin,null,wrong,409);f.json("reconciliation-replacement-retained","POST",BASE+"/"+replaced+"/reconcile",admin,null,replacedCommand,200);
  // 断言 f.indexInventory().inspect(new ProductSearchIndexContract(f.productIndexes().configuredContrac…等于 observedUuid。
  // 断言 audits(replaced)等于 1。
  assertThat(f.indexInventory().inspect(new ProductSearchIndexContract(f.productIndexes().configuredContract().indexPrefix(),8,2)).indexUuid()).isEqualTo(observedUuid);assertThat(audits(replaced)).isEqualTo(1);
  // 断言 live中的 observation等于 "ORIGINAL_PRESENT"。
  // 通过 HTTP 取得人工核对所需的实时物理索引观察结果。
  // 断言 live中的 canReconcile为假。
  // 场景 reconciliation-present-original-rejected：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
  // 断言 status(present)等于 "REVIEW_REQUIRED"。
  // 断言 audits(present)为零。
  var live=preview(admin,present);assertThat(live.path("observation").asText()).isEqualTo("ORIGINAL_PRESENT");assertThat(live.path("canReconcile").asBoolean()).isFalse();f.call("reconciliation-present-original-rejected","POST",BASE+"/"+present+"/reconcile",admin,null,confirmation(live),409);assertThat(status(present)).isEqualTo("REVIEW_REQUIRED");assertThat(audits(present)).isZero();
  // 断言 schema中的 additionalProperties等于 5。
  // 场景 reconciliation-openapi：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
  // 计算当前配置项对应的接口路径。
  // 断言 schema中的 additionalProperties为假。
  // 断言 schema中的 properties等于 5。
  // 断言 schema中的 required包含 "observedIndexUuid"。
  var api=f.mapper().readTree(f.call("reconciliation-openapi","GET","/v3/api-docs/admin",null,null,null,200).body());var schema=api.path("components").path("schemas").path("ProductIndexCleanupAbsenceConfirmation");assertThat(schema.path("additionalProperties").asBoolean(true)).isFalse();assertThat(schema.path("properties").size()).isEqualTo(5);assertThat(schema.path("required").toString()).contains("observedIndexUuid");
  // 断言 removalInvocations()等于 before。
  // 断言 f.embeddings().get()等于 models。
  // 断言 f.es().indices().exists(r->r.index(f.ns()+7)).value()为假。
  // 断言 f.es().indices().exists(r->r.index(f.ns()+g)).value()为真。
  // 核对读别名实际指向预期代际。
  assertThat(removalInvocations()).isEqualTo(before);assertThat(f.embeddings().get()).isEqualTo(models);assertThat(f.es().indices().exists(r->r.index(f.ns()+7)).value()).isFalse();for(int g:List.of(1,3,5,6,8))assertThat(f.es().indices().exists(r->r.index(f.ns()+g)).value()).isTrue();f.aliasIs(6);
  // 记录manualConclusions、manualAuditRows、replacementGenerationRetained、originalPresentGenerationProtected，供最终验收证据核对。
  // 记录explicitFixtures，供最终验收证据核对。
  // 仅在前面的业务断言全部通过后，将场景标记为完成。
  facts.putAll(Map.of("manualConclusions",2,"manualAuditRows",2,"replacementGenerationRetained",8,"originalPresentGenerationProtected",5,"absentGeneration",7,"additionalRemovalCalls",0,"extraModelCalls",0,"activeGeneration",6,"priorDeletionRemovalCalls",before));facts.put("explicitFixtures",List.of("seeded legacy REVIEW_REQUIRED intents7/8/5","old synthetic UUIDs7/8 not historical existence claims","new aliased physical8 retained","audit rejection trigger and permission revoke/restore"));completed=true;
 }
 // 写入当前场景的合成用户、角色与业务记录，为请求和 SQL 断言建立前置状态。
 // 参数 generation：待观察或操作的索引代际；originalUuid：本场景传入的 String 类型参数。
 // 提供核对数据库事实的 JDBC 模板。
 // 按 (source==null) 条件决定是否处理当前请求或退出等待。
 long seed(int generation,String originalUuid){Long source=f.jdbc().query("SELECT id FROM ops_product_index_rebuild WHERE namespace='"+f.deploymentNamespace()+"' AND target_generation=?",r->r.next()?r.getLong(1):null,generation);if(source==null){source=com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();f.jdbc().update("INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,source_generation,target_generation,embedding_dimensions,max_products,max_embedding_calls,status,created_at,finished_at) VALUES (?,?,?,?,UNHEX(REPLACE(?,'-','')),UNHEX(REPEAT('af',32)),6,?,2,1,1,'FAILED',UTC_TIMESTAMP(3)-INTERVAL 9 DAY,UTC_TIMESTAMP(3)-INTERVAL 8 DAY)",source,"PR-"+source,f.deploymentNamespace(),f.adminUserId(),UUID.randomUUID().toString(),generation);f.jdbc().update("UPDATE ops_product_index_state SET last_allocated_generation=GREATEST(last_allocated_generation,?),revision=revision+1 WHERE namespace='"+f.deploymentNamespace()+"'",generation);}
  // 提供核对数据库事实的 JDBC 模板。
  // 保存 当前测试记录标识，供后续测试步骤使用。
  // 返回当前测试记录标识，供场景后续操作或断言复用。
  long id=com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();f.jdbc().update("INSERT INTO ops_product_index_cleanup(id,task_no,namespace,source_job_id,requested_by,authorized_by,request_key,request_hash,target_generation,embedding_dimensions,index_uuid,preview_hash,status,error_code) VALUES (?,?,?,?,?,?,UNHEX(REPLACE(?,'-','')),UNHEX(REPEAT('cd',32)),?,2,?,UNHEX(REPEAT('ab',32)),'REVIEW_REQUIRED','INDEX_IDENTITY_OR_ALIAS_CHANGED')",id,"PC-"+id,f.deploymentNamespace(),source,f.adminUserId(),f.adminUserId(),UUID.randomUUID().toString(),generation,originalUuid);return id;}
 // 通过 HTTP 取得人工核对所需的实时物理索引观察结果。
 // 参数 admin：管理员访问令牌；id：当前操作的业务主键。
 JsonNode preview(String admin,long id)throws Exception{return f.json("reconciliation-read-observation","GET",BASE+"/"+id+"/reconciliation-preview",admin,null,null,200);}
 // 根据实时核对结果构造显式确认内容。
 // 参数 p：本场景传入的 JsonNode 类型参数。
 // 创建保留插入顺序的验收事实映射。
 // 记录当前业务事实。
 // 返回m，供场景后续操作或断言复用。
 Map<String,Object> confirmation(JsonNode p){var m=new LinkedHashMap<String,Object>();m.put("physicalIndex",p.path("physicalIndex").asText());m.put("indexUuid",p.path("indexUuid").asText());m.put("observedIndexUuid",p.hasNonNull("observedIndexUuid")?p.path("observedIndexUuid").asText():null);m.put("observationFingerprint",p.path("observationFingerprint").asText());m.put("confirmation","CONFIRM_ORIGINAL_ABSENT");return m;}
 // 读取或断言业务状态，验证操作的实际流转。
 // 参数 id：当前操作的业务主键。
 String status(long id){return f.jdbc().queryForObject("SELECT status FROM ops_product_index_cleanup WHERE id=?",String.class,id);}
 // 统计目标业务对应的审计行，检查幂等性与事务原子性。
 // 参数 id：当前操作的业务主键。
 int audits(long id){return f.jdbc().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_CLEANUP' AND target_id=? AND action_code='PRODUCT_INDEX_CLEANUP_RECONCILED'",Integer.class,Long.toString(id));}
 // 读取实际远程删除调用次数，确认元数据核对没有发起删除。
 long removalInvocations(){return org.mockito.Mockito.mockingDetails(f.cleanupRemoval()).getInvocations().stream().filter(i->i.getMethod().getName().equals("remove")).count();}
}
