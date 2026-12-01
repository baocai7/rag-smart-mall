// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.*;
// 引入业务错误码与可判定异常相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.error.*;
// 引入当前主体、角色与权限边界相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.security.*;
// 引入追踪标识生成相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Java 验收证据文件路径及归档工具。
import java.nio.file.*;import java.time.*;import java.util.*;import java.util.concurrent.atomic.*;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.*;
// 引入 Spring 真实事务与回滚边界支持。
import org.springframework.transaction.support.TransactionSynchronizationManager;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.containers.GenericContainer;import org.testcontainers.containers.MySQLContainer;import org.testcontainers.junit.jupiter.Container;import org.testcontainers.junit.jupiter.Testcontainers;

// 测试直接组合生产事务和执行器，连接真实 MySQL 与 ES；操作者、历史、租约和故障均由夹具明确控制，不属于运营 HTTP 验收。
/** Production transactions/executor with actual MySQL/ES. Explicit principal/history/lease/fault fixtures, not operator HTTP. */
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 验证索引清理任务与远程删除的集成行为。
class ProductCleanupDeletionIT {
 // 保存 MySQL 测试容器、MySQL 测试容器，供本类场景共享。
 @Container static final MySQLContainer<?> MYSQL=ProductRebuildExecutionIT.MYSQL;
 // 保存 Elasticsearch 测试容器、Elasticsearch 测试容器，供本类场景共享。
 @Container static final GenericContainer<?> ES=ProductRebuildExecutionIT.ES;
 // 复用真实数据库、索引、模型与重建服务夹具，供发布或清理场景组合。
 // 创建线程安全调用计数器。
 // 保存 响应丢失时实际删除次数，供后续测试步骤使用。
 // 保存 来源代际或来源数据，供后续测试步骤使用。
 final ProductRebuildExecutionIT f=new ProductRebuildExecutionIT();final AtomicInteger removalCalls=new AtomicInteger();int responseLossDeletes;long source;
 // 保存 清理任务人工核对服务、被测持久化仓储、清理任务查询与状态服务、被测业务服务、清理候选预览服务，供后续测试步骤使用。
 // 保存 清理任务人工核对服务，供后续测试步骤使用。
 // 保存 被测持久化仓储，供后续测试步骤使用。
 // 保存 清理任务查询与状态服务，供后续测试步骤使用。
 // 保存 被测业务服务，供后续测试步骤使用。
 // 保存 清理候选预览服务，供后续测试步骤使用。
 // 保存 索引实时元数据读取端口，供后续测试步骤使用。
 // 保存 索引物理删除端口，供后续测试步骤使用。
 // 保存 任务执行器，供后续测试步骤使用。
 // 保存 任务轮询调度器，供后续测试步骤使用。
 ProductCleanupReconciliationService reconciliation;ProductCleanupRepository repository;ProductCleanupTaskService tasks;ProductCleanupAdmissionService service;ProductIndexCleanupService previews;ProductIndexInventory inventory;ProductIndexRemoval removal;ProductCleanupExecutor executor;ProductCleanupScheduler scheduler;
 // 初始化共享测试依赖、数据库结构和客户端。
 // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
 // 向用户角色关联授予 PLATFORM_ADMIN，使当前数据库角色成为权限校验依据。
 @BeforeAll static void setup()throws Exception{ProductRebuildExecutionIT.setup();db().update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (950003,'cleanup_admin','synthetic-unused','Synthetic cleanup admin','ACTIVE')");db().update("INSERT INTO sys_user_role(user_id,role_id) SELECT 950003,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");}
 // 建立当前用例隔离的合成数据与服务依赖。
 @BeforeEach void fixture()throws Exception{
  // 更新用户账户的 status='ACTIVE'，构造当前测试需要的状态或故障条件。
  // 建立当前用例隔离的合成数据与服务依赖。
  // 设置原子状态或故障模式。
  // 更新响应丢失时实际删除次数，供当前场景后续步骤读取。
  f.fixture();removalCalls.set(0);responseLossDeletes=0;db().update("UPDATE sys_user SET status='ACTIVE' WHERE id=950003");
  // 依次建立列表中各代际的真实物理索引，构造旧发布历史与当前活跃代际。
  for(int generation:List.of(2,3,4,5,6))f.indexes.provisionVersion(generation);
  // 插入历史发布任务，让索引清理候选满足保留期。
  source=history(1,2);history(1,4);history(3,6);
  // 向商品索引代际路由状态写入合成前置记录，固定后续接口与事务断言的起点。
  db().update("INSERT INTO ops_product_index_state(namespace,active_generation,last_allocated_generation,embedding_dimensions,revision) VALUES (?,6,6,2,10)",f.namespace);
  // 通过实际 ES 别名 API 原子调整读别名，构造指定活跃代际或别名保护状态。
  ProductRebuildExecutionIT.es.indices().updateAliases(r->r.actions(a->a.remove(v->v.index(index(1)).alias(f.namespace+"_product_read").mustExist(true))).actions(a->a.add(v->v.index(index(6)).alias(f.namespace+"_product_read").isWriteIndex(false).filter(q->q.term(t->t.field("status").value("ON_SALE"))))));
  // 创建真实 ES 元数据读取器，核对物理索引存在性、UUID 与别名保护。
  // 包装真实索引观察端口，检查外部元数据读取不持有数据库事务。
  // 返回real.readGeneration(c)，供场景后续操作或断言复用。
  // 读取指定物理索引的真实存在性、UUID 与别名观察结果，供清理授权及人工核对使用。
  // 返回real.inspect(c)，供场景后续操作或断言复用。
  var real=new ElasticsearchProductIndexInventory(ProductRebuildExecutionIT.es);inventory=new ProductIndexInventory(){public int readGeneration(ProductSearchIndexContract c){assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();return real.readGeneration(c);}public Observation inspect(ProductSearchIndexContract c){assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();return real.inspect(c);}};
  // 创建真实 ES 删除适配器，在索引身份和保护条件匹配时删除选中实例。
  // 装配清理任务、授权和人工核对服务。
  wireTasks();setRemoval(new ElasticsearchProductIndexRemoval(ProductRebuildExecutionIT.es,inventory,f.indexes));
 }
 // 插入历史发布任务，让索引清理候选满足保留期。
 // 参数 from：历史发布来源代际；to：历史发布目标代际。
 // 保存 当前测试记录标识，供后续测试步骤使用。
 // 向商品索引重建任务写入PUBLISHED状态的合成前置记录，固定后续接口与事务断言的起点。
 // 返回当前测试记录标识，供场景后续操作或断言复用。
 long history(int from,int to){long id=com.baomidou.mybatisplus.core.toolkit.IdWorker.getId();db().update("INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,source_generation,target_generation,embedding_dimensions,max_products,max_embedding_calls,status,created_at,started_at,finished_at) VALUES (?,?,?,950001,UNHEX(REPLACE(?,'-','')),UNHEX(REPEAT('ab',32)),?,?,2,1,1,'PUBLISHED',UTC_TIMESTAMP(3)-INTERVAL 10 DAY,UTC_TIMESTAMP(3)-INTERVAL 9 DAY,UTC_TIMESTAMP(3)-INTERVAL 8 DAY)",id,"PR-"+id,f.namespace,UUID.randomUUID().toString(),from,to);return id;}
 // 装配清理预览、准入、任务和人工核对服务。
 void wireTasks(){
  // 创建 JdbcProductCleanupRepository，通过真实 SQL 读取或写入相应业务记录。
  // 装配从数据库读取活跃及构建代际的路由服务，避免依赖进程内状态。
  repository=tx(new JdbcProductCleanupRepository(db()));var routing=tx(new ProductIndexRoutingService(new JdbcProductIndexRoutingRepository(db())));
  // 组合当前权限、索引历史和路由状态，生成清理预览所需的一致性快照。
  var snapshots=tx(new ProductIndexCleanupSnapshotService(f.repository,routing,f.indexes,()->Optional.of(new CurrentPrincipal(f.actor.get(),Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))),Clock.systemUTC()));
  // 组合数据库清理快照与实时 ES 元数据，判定候选是否符合删除条件。
  // 装配持久化清理任务服务，在事务内复查当前权限、索引身份与任务状态。
  // 按当前清理功能开关重新装配具有真实事务边界的删除准入服务。
  // 组合任务状态与实时索引观察，以显式确认结清原实例缺失或被替换的任务。
  previews=tx(new ProductIndexCleanupService(snapshots,inventory));tasks=tx(new ProductCleanupTaskService(repository,f.repository,snapshots,f.indexes,Clock.systemUTC(),new TraceIdGenerator()));service=admission(true);reconciliation=tx(new ProductCleanupReconciliationService(tasks,inventory,Clock.systemUTC()));
 }
 // 组合清理任务、候选预览与开关配置，创建具有真实事务边界的删除准入服务。
 // 参数 enabled：是否启用当前数据库角色或操作能力。
 ProductCleanupAdmissionService admission(boolean enabled){return tx(new ProductCleanupAdmissionService(tasks,previews,new ProductCleanupProperties(enabled,1000,0,1000,Duration.ofSeconds(20)),f.indexes));}
 // 替换清理远程删除端口并重建执行器，控制真实删除前后的故障。
 // 参数 delegate：真实远程删除端口。
 // 断言 当前线程是否处于数据库事务中为假。
 // 原子累计一次调用或已完成事件。
 // 返回delegate.remove(c,u)，供场景后续操作或断言复用。
 // 组合任务租约、候选检查和远程删除端口，在登记尝试后执行物理删除。
 // 装配清理任务轮询器，使用真实执行器处理当前可运行的授权意图。
 void setRemoval(ProductIndexRemoval delegate){removal=(c,u)->{assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();removalCalls.incrementAndGet();return delegate.remove(c,u);};executor=tx(new ProductCleanupExecutor(tasks,previews,inventory,removal,f.indexes,new ProductCleanupProperties(true,1000,0,1000,Duration.ofSeconds(20)),f.heartbeat,Clock.systemUTC()));scheduler=new ProductCleanupScheduler(tasks,executor);}
 // 根据预览构造操作命令，绑定请求标识、代际、契约和显式确认。
 // 从清理候选页选取符合当前场景的索引候选。
 // 断言 c.eligible()为真。
 // 构造 ProductCleanupCommand，显式绑定请求标识、预期版本与操作确认，并返回该测试对象。
 ProductCleanupCommand command(){var c=previews.reviewTarget(source).candidate();assertThat(c.eligible()).isTrue();return new ProductCleanupCommand(UUID.randomUUID(),source,c.physicalIndex(),c.indexUuid(),c.candidateFingerprint(),"DELETE_INDEX");}
 // 提交当前显式确认或操作请求，并返回任务结果。
 long request(){return Long.parseLong(service.request(command()).id());}
 // 读取清理任务状态、结果、尝试次数及授权人，核对实际执行事实。
 // 参数 id：当前操作的业务主键。
 Map<String,Object> task(long id){return db().queryForMap("SELECT status,error_code,outcome,delete_attempt_count,retry_attempt_count,authorized_by FROM ops_product_index_cleanup WHERE id=?",id);}
 // 将任务的重试或租约时间调为可处理状态。
 // 参数 id：当前操作的业务主键。
 void due(long id){db().update("UPDATE ops_product_index_cleanup SET next_attempt_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE id=?",id);}
 // 按命名空间与代际计算测试物理索引名。
 // 参数 generation：待观察或操作的索引代际。
 String index(int generation){return f.namespace+"_product_v"+generation;}
 // 检查索引或对象是否真实存在。
 // 参数 generation：待观察或操作的索引代际。
 boolean exists(int generation)throws Exception{return ProductRebuildExecutionIT.es.indices().exists(r->r.index(index(generation))).value();}
 // 返回共享重建夹具使用的真实 JDBC 模板。
 static org.springframework.jdbc.core.JdbcTemplate db(){return ProductRebuildExecutionIT.jdbc;}
 // 给测试手动创建的服务附加 Spring 事务代理。
 // 参数 value：本次设置或核对的目标值。
 static <T>T tx(T value){return ProductRebuildExecutionIT.transactional(value);}
 // 断言业务调用抛出指定错误码，避免只检查异常类型。
 // 参数 run：待核对错误的业务操作；code：预期业务错误码。
 void code(Runnable run,ErrorCode code){assertThatThrownBy(run::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code));}
 // 设置并发屏障或任务租约，固定测试交错顺序。
 // 参数 add：本场景传入的 boolean 类型参数。
 void hold(boolean add)throws Exception{ProductRebuildExecutionIT.es.indices().updateAliases(r->r.actions(a->add?a.add(v->v.index(index(2)).alias("synthetic-cleanup-hold").isWriteIndex(false)):a.remove(v->v.index(index(2)).alias("synthetic-cleanup-hold").mustExist(true))));}
 // 释放用例屏障并回收当前测试线程。
 // 参数 info：测试方法的名称等元信息。
 // 断言 exists(g)为真。
 // 断言 inventory.readGeneration(f.indexes.configuredContract())等于 6。
 // 断言 ProductRebuildExecutionIT.REQUESTS.get()为零。
 // 关闭当前资源或释放并发许可证。
 // 保存 当前场景最后一条任务记录，供后续测试步骤使用。
 // 创建保留插入顺序的验收事实映射。
 // 记录cleanupTasks，供最终验收证据核对。
 // 记录removalPortInvocations，供最终验收证据核对。
 // 记录actualResponseLossDeleteHttpRequests，供最终验收证据核对。
 // 记录sourceHistoryRetained，供最终验收证据核对。
 // 记录reconciliationAuditRows，供最终验收证据核对。
 // 记录finalTarget2Present，供最终验收证据核对。
 // 记录活跃索引代际，供最终验收证据核对。
 // 设置原子状态或故障模式。
 @AfterEach void after(TestInfo info)throws Exception{for(int g:List.of(1,3,4,5,6))assertThat(exists(g)).isTrue();assertThat(inventory.readGeneration(f.indexes.configuredContract())).isEqualTo(6);assertThat(ProductRebuildExecutionIT.REQUESTS.get()).isZero();f.close(info);int last=ProductRebuildExecutionIT.evidence.size()-1;var facts=new LinkedHashMap<String,Object>(ProductRebuildExecutionIT.evidence.get(last));facts.put("cleanupTasks",db().queryForList("SELECT status,outcome,error_code,delete_attempt_count,retry_attempt_count FROM ops_product_index_cleanup WHERE namespace=? ORDER BY id",f.namespace));facts.put("removalPortInvocations",removalCalls.get());facts.put("actualResponseLossDeleteHttpRequests",responseLossDeletes);facts.put("sourceHistoryRetained",db().queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild WHERE namespace=?",Integer.class,f.namespace));facts.put("reconciliationAuditRows",db().queryForObject("SELECT COUNT(*) FROM sys_audit_log a JOIN ops_product_index_cleanup c ON a.target_id=CAST(c.id AS CHAR) WHERE a.target_type='PRODUCT_INDEX_CLEANUP' AND a.action_code='PRODUCT_INDEX_CLEANUP_RECONCILED' AND c.namespace=?",Integer.class,f.namespace));facts.put("finalTarget2Present",exists(2));facts.put("activeGeneration",6);ProductRebuildExecutionIT.evidence.set(last,facts);}
 // 释放测试创建的连接、传输层或线程资源。
 // 确定当前场景的验收证据或合成资源文件路径。
 // 创建本次验收证据的父目录，供结果写出。
 // 将请求与业务事实以可读 JSON 归档到测试输出目录。
 // 按 (ProductRebuildExecutionIT.provider!=null) 条件决定是否处理当前请求或退出等待。
 // 请求中断测试线程池任务并关闭执行器。
 // 按 (ProductRebuildExecutionIT.transport!=null) 条件决定是否处理当前请求或退出等待。
 @AfterAll static void close()throws Exception{var p=Path.of("target/gates/product-index-deletion-db.json");Files.createDirectories(p.toAbsolutePath().getParent());ProductRebuildExecutionIT.JSON.writerWithDefaultPrettyPrinter().writeValue(p.toFile(),Map.of("cases",ProductRebuildExecutionIT.evidence,"scope","Actual MySQL/ES production admission, fenced task store and deletion executor; exact synthetic generation2 only","limitations","Explicit current-principal, old terminal history/initial alias, poll, SQL role/trigger/lease/due-time fixtures. Service reconstruction is not OS process failover; one actual ES DELETE response-loss proxy. No admin HTTP here."));if(ProductRebuildExecutionIT.provider!=null)ProductRebuildExecutionIT.provider.stop(0);ProductRebuildExecutionIT.PROVIDER_THREADS.shutdownNow();if(ProductRebuildExecutionIT.transport!=null)ProductRebuildExecutionIT.transport.close();}
 // 验证显式确认只删除选中旧索引实例，重复请求不再调用远程删除。
 // 根据预览构造操作命令，绑定请求标识、代际、契约和显式确认。
 // 提交显式操作确认并申请任务。
 // 断言 exists(2)为真。
 // 轮询实际调度器，使当前可领取任务进入执行。
 // 断言 task(id)含有键值 "status","COMPLETED"。
 // 断言 exists(2)为假。
 // 断言 service.request(c).id()等于 Long.toString(id)。
 // 按当前清理功能开关重新装配具有真实事务边界的删除准入服务。
 // 断言 removalCalls.get()等于 1。
 // 断言 操作审计记录数等于 3。
 @Test void exactConfirmationDeletesOnlySelectedOldIncarnationAndReplaysWithoutAnotherCall()throws Exception{var c=command();long id=Long.parseLong(service.request(c).id());assertThat(exists(2)).isTrue();scheduler.poll();assertThat(task(id)).containsEntry("status","COMPLETED").containsEntry("outcome","DELETE_CONFIRMED").containsEntry("delete_attempt_count",1L);assertThat(exists(2)).isFalse();assertThat(service.request(c).id()).isEqualTo(Long.toString(id));assertThat(admission(false).request(c).status()).isEqualTo("COMPLETED");scheduler.poll();assertThat(removalCalls.get()).isEqualTo(1);assertThat(db().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_CLEANUP' AND target_id=?",Integer.class,Long.toString(id))).isEqualTo(3);}
 // 让实际删除完成但响应丢失，验证可依据原授权恢复缺失结论且不重复删除。
 // 提交显式操作确认并申请任务。
 // 按当前租约规则领取待处理任务。
 // 限定本次外部资源的使用范围，退出时自动关闭资源。
 // 绑定本次调用的参数：executor.execute(old；所属方、记录范围和预期值由当前场景明确给定。
 // 从 proxy.deleteRequests 读取线程安全的当前值，保存到 响应丢失时实际删除次数。
 // 断言 响应丢失时实际删除次数大于零。
 // 断言 exists(2)为假。
 // 断言 task(id)含有键值 "status","DELETING"。
 // 更新用户账户的 status='DISABLED'，构造当前测试需要的状态或故障条件。
 // 将任务的重试或租约时间调为可处理状态。
 // 装配清理任务、授权和人工核对服务。
 // 创建真实 ES 删除适配器，在索引身份和保护条件匹配时删除选中实例。
 // 轮询实际调度器，使当前可领取任务进入执行。
 // 断言 task(id)含有键值 "status","COMPLETED"。
 // 断言 removalCalls.get()等于 1。
 // 断言 tasks.complete(old,ProductIndexRemoval.Result.DELETE_CONFIRMED)为假。
 @Test void actualDeleteHttpResponseLossRecoversAbsenceWithoutNewPermissionOrDelete()throws Exception{long id=request();var old=tasks.claim("response-loss").orElseThrow();try(var proxy=new ProductCleanupResponseLossFixture()){setRemoval(new ElasticsearchProductIndexRemoval(proxy.client,inventory,f.indexes));executor.execute(old);responseLossDeletes=proxy.deleteRequests.get();assertThat(responseLossDeletes).isPositive();}assertThat(exists(2)).isFalse();assertThat(task(id)).containsEntry("status","DELETING").containsEntry("error_code","DELETE_OUTCOME_UNKNOWN");db().update("UPDATE sys_user SET status='DISABLED' WHERE id=950001");due(id);wireTasks();setRemoval(new ElasticsearchProductIndexRemoval(ProductRebuildExecutionIT.es,inventory,f.indexes));scheduler.poll();assertThat(task(id)).containsEntry("status","COMPLETED").containsEntry("outcome","ABSENT_CONFIRMED").containsEntry("delete_attempt_count",1L);assertThat(removalCalls.get()).isEqualTo(1);assertThat(tasks.complete(old,ProductIndexRemoval.Result.DELETE_CONFIRMED)).isFalse();}
 // 让准入审计失败，验证删除意图回滚且物理索引仍保留。
 // 根据预览构造操作命令，绑定请求标识、代际、契约和显式确认。
 // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
 // 核对操作被拒绝时的具体业务错误码。
 // 断言 商品索引清理任务记录数为零。
 // 断言 exists(2)为真。
 // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
 // 断言 service.request(c).status()等于 "PENDING"。
 @Test void admissionAuditRejectionRollsBackIntentAndKeepsIndex()throws Exception{var c=command();db().execute("CREATE TRIGGER reject_cleanup_request BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='PRODUCT_INDEX_CLEANUP_REQUESTED' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic cleanup audit rejection'; END IF; END");try{code(()->service.request(c),ErrorCode.DEPENDENCY_UNAVAILABLE);assertThat(db().queryForObject("SELECT COUNT(*) FROM ops_product_index_cleanup WHERE namespace=?",Integer.class,f.namespace)).isZero();assertThat(exists(2)).isTrue();}finally{db().execute("DROP TRIGGER reject_cleanup_request");}assertThat(service.request(c).status()).isEqualTo("PENDING");}
 // 让删除尝试审计失败，验证无法触及远程删除端口。
 // 提交显式操作确认并申请任务。
 // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
 // 轮询实际调度器，使当前可领取任务进入执行。
 // 断言 exists(2)为真。
 // 断言 task(id)含有键值 "delete_attempt_count",0L。
 // 断言 removalCalls.get()为零。
 // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
 // 将任务的重试或租约时间调为可处理状态。
 // 断言 task(id)含有键值 "status","COMPLETED"。
 @Test void attemptAuditRejectionCannotReachRemoteDeletion()throws Exception{long id=request();db().execute("CREATE TRIGGER reject_cleanup_attempt BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='PRODUCT_INDEX_CLEANUP_DELETE_ATTEMPT' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic cleanup attempt rejection'; END IF; END");try{scheduler.poll();assertThat(exists(2)).isTrue();assertThat(task(id)).containsEntry("delete_attempt_count",0L).containsEntry("status","DELETING");assertThat(removalCalls.get()).isZero();}finally{db().execute("DROP TRIGGER reject_cleanup_attempt");}due(id);scheduler.poll();assertThat(task(id)).containsEntry("status","COMPLETED").containsEntry("delete_attempt_count",1L);}
 // 让完成审计失败，验证任务保持未知状态并可在撤权后仅恢复已发生事实。
 // 提交显式操作确认并申请任务。
 // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
 // 轮询实际调度器，使当前可领取任务进入执行。
 // 断言 exists(2)为假。
 // 断言 task(id)含有键值 "status","DELETING"。
 // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
 // 更新用户账户的 status='DISABLED'，构造当前测试需要的状态或故障条件。
 // 将任务的重试或租约时间调为可处理状态。
 // 断言 task(id)含有键值 "status","COMPLETED"。
 // 断言 removalCalls.get()等于 1。
 @Test void completionAuditFailureKeepsUnknownStateAndRecoversAfterRevocation()throws Exception{long id=request();db().execute("CREATE TRIGGER reject_cleanup_complete BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='PRODUCT_INDEX_CLEANUP_COMPLETED' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic cleanup completion rejection'; END IF; END");try{scheduler.poll();assertThat(exists(2)).isFalse();assertThat(task(id)).containsEntry("status","DELETING").containsEntry("outcome",null);}finally{db().execute("DROP TRIGGER reject_cleanup_complete");}db().update("UPDATE sys_user SET status='DISABLED' WHERE id=950001");due(id);scheduler.poll();assertThat(task(id)).containsEntry("status","COMPLETED").containsEntry("outcome","ABSENT_CONFIRMED");assertThat(removalCalls.get()).isEqualTo(1);}
 // 新增别名使原确认失效，验证另一名当前有权限管理员可重新授权。
 // 提交显式操作确认并申请任务。
 // 设置并发屏障或任务租约，固定测试交错顺序。
 // 轮询实际调度器，使当前可领取任务进入执行。
 // 断言 task(id)含有键值 "status","REVIEW_REQUIRED"。
 // 断言 exists(2)为真。
 // 更新用户账户的 status='DISABLED'，构造当前测试需要的状态或故障条件。
 // 设置原子状态或故障模式。
 // 从清理候选页选取符合当前场景的索引候选。
 // 构造 ProductCleanupResumeCommand，显式绑定请求标识、预期版本与操作确认。
 // 断言 task(id)含有键值 "status","COMPLETED"。
 // 断言 authorized_by 字段值等于 950003L。
 // 断言 exists(2)为假。
 @Test void newlyAddedAliasRequiresFreshAuthorizationAndCanUseAnotherCurrentAdmin()throws Exception{long id=request();hold(true);scheduler.poll();assertThat(task(id)).containsEntry("status","REVIEW_REQUIRED").containsEntry("delete_attempt_count",0L);assertThat(exists(2)).isTrue();hold(false);db().update("UPDATE sys_user SET status='DISABLED' WHERE id=950001");f.actor.set(950003);var c=previews.reviewTarget(source).candidate();service.resume(id,new ProductCleanupResumeCommand(c.physicalIndex(),c.indexUuid(),c.candidateFingerprint(),"DELETE_INDEX"));scheduler.poll();assertThat(task(id)).containsEntry("status","COMPLETED");assertThat(((Number)task(id).get("authorized_by")).longValue()).isEqualTo(950003L);assertThat(exists(2)).isFalse();}
 // 验证取消操作阻止尚未尝试的租约执行，重复取消保持幂等。
 // 根据预览构造操作命令，绑定请求标识、代际、契约和显式确认。
 // 提交显式操作确认并申请任务。
 // 按当前租约规则领取待处理任务。
 // 断言 service.cancel(id).status()等于 "CANCELLED"。
 // 绑定本次调用的参数：executor.execute(old；所属方、记录范围和预期值由当前场景明确给定。
 // 断言 task(id)含有键值 "status","CANCELLED"。
 // 断言 service.request(c).status()等于 "CANCELLED"。
 // 断言 exists(2)为真。
 // 断言 removalCalls.get()为零。
 @Test void cancellationFencesClaimBeforeAnyAttemptAndNaturallyReplays()throws Exception{var c=command();long id=Long.parseLong(service.request(c).id());var old=tasks.claim("cancelled-worker").orElseThrow();assertThat(service.cancel(id).status()).isEqualTo("CANCELLED");assertThat(service.cancel(id).status()).isEqualTo("CANCELLED");executor.execute(old);assertThat(task(id)).containsEntry("status","CANCELLED").containsEntry("delete_attempt_count",0L);assertThat(service.request(c).status()).isEqualTo("CANCELLED");assertThat(exists(2)).isTrue();assertThat(removalCalls.get()).isZero();}
 // 替换同名物理索引 UUID，验证旧删除意图绝不能删除新实例。
 // 提交显式操作确认并申请任务。
 // 固定物理索引名、代际、向量维度与契约要求，避免跨代际误写。
 // 删除本用例指定的测试物理索引，模拟缺失实例或隔离版本时钟。
 // 初始化指定代际的物理索引。
 // 断言 操作后状态快照不等于 before。
 // 轮询实际调度器，使当前可领取任务进入执行。
 // 断言 task(id)含有键值 "status","REVIEW_REQUIRED"。
 // 断言 exists(2)为真。
 // 断言 removalCalls.get()为零。
 @Test void replacedUuidIsNeverDeletedByOldIntent()throws Exception{long id=request();String before=inventory.inspect(new ProductSearchIndexContract(f.namespace,2,2)).indexUuid();ProductRebuildExecutionIT.es.indices().delete(r->r.index(index(2)));f.indexes.provisionVersion(2);String after=inventory.inspect(new ProductSearchIndexContract(f.namespace,2,2)).indexUuid();assertThat(after).isNotEqualTo(before);scheduler.poll();assertThat(task(id)).containsEntry("status","REVIEW_REQUIRED").containsEntry("error_code","INDEX_IDENTITY_OR_ALIAS_CHANGED");assertThat(exists(2)).isTrue();assertThat(removalCalls.get()).isZero();}
 // 验证到期租约不能删除，已登记的远程调用前崩溃不退还尝试次数。
 // 提交显式操作确认并申请任务。
 // 按当前租约规则领取待处理任务。
 // 保存 r，供后续测试步骤使用。
 // 断言 tasks.permit(old,r)为真。
 // 更新商品索引清理任务的 lease_until=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND，构造当前测试需要的状态或故障条件。
 // 绑定本次调用的参数：executor.execute(old；所属方、记录范围和预期值由当前场景明确给定。
 // 断言 removalCalls.get()为零。
 // 绑定本次调用的参数：executor.execute(next；所属方、记录范围和预期值由当前场景明确给定。
 // 断言 task(id)含有键值 "status","COMPLETED"。
 // 断言 removalCalls.get()等于 1。
 @Test void expiredClaimCannotDeleteAndRegisteredPreCallCrashIsNotRefunded()throws Exception{long id=request();var old=tasks.claim("lost-worker").orElseThrow();var r=previews.reviewForActor(950001,source);assertThat(tasks.permit(old,r)).isTrue();db().update("UPDATE ops_product_index_cleanup SET lease_until=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE id=?",id);var next=tasks.claim("replacement-worker").orElseThrow();executor.execute(old);assertThat(removalCalls.get()).isZero();executor.execute(next);assertThat(task(id)).containsEntry("status","COMPLETED").containsEntry("delete_attempt_count",2L);assertThat(removalCalls.get()).isEqualTo(1);}
 // 验证未知结果累计三次后停止，只有新的显式重新授权才能继续。
 // 提交显式操作确认并申请任务。
 // 将同步或资源故障转为明确的测试失败。
 // 按循环边界逐轮构造或处理测试数据，覆盖批量及并发条件。
 // 将任务的重试或租约时间调为可处理状态。
 // 轮询实际调度器，使当前可领取任务进入执行。
 // 断言 task(id)含有键值 "status","REVIEW_REQUIRED"。
 // 断言 exists(2)为真。
 // 断言 removalCalls.get()等于 3。
 // 从清理候选页选取符合当前场景的索引候选。
 // 构造 ProductCleanupResumeCommand，显式绑定请求标识、预期版本与操作确认。
 // 创建真实 ES 删除适配器，在索引身份和保护条件匹配时删除选中实例。
 // 断言 task(id)含有键值 "status","COMPLETED"。
 @Test void repeatedUnknownAttemptsStopAtThreeUntilFreshExplicitResume()throws Exception{long id=request();setRemoval((c,u)->{throw new IllegalStateException("synthetic outcome unknown; no actual DELETE sent");});for(int n=0;n<3;n++){scheduler.poll();due(id);}scheduler.poll();assertThat(task(id)).containsEntry("status","REVIEW_REQUIRED").containsEntry("error_code","DELETE_RETRY_LIMIT").containsEntry("delete_attempt_count",3L);assertThat(exists(2)).isTrue();assertThat(removalCalls.get()).isEqualTo(3);var c=previews.reviewTarget(source).candidate();service.resume(id,new ProductCleanupResumeCommand(c.physicalIndex(),c.indexUuid(),c.candidateFingerprint(),"DELETE_INDEX"));setRemoval(new ElasticsearchProductIndexRemoval(ProductRebuildExecutionIT.es,inventory,f.indexes));scheduler.poll();assertThat(task(id)).containsEntry("status","COMPLETED").containsEntry("delete_attempt_count",4L).containsEntry("retry_attempt_count",1L);}
 // 验证签名中的角色不能代替数据库当前权限，撤权阻止新的远程删除。
 // 根据预览构造操作命令，绑定请求标识、代际、契约和显式确认。
 // 设置原子状态或故障模式。
 // 核对操作被拒绝时的具体业务错误码。
 // 提交显式操作确认并申请任务。
 // 更新用户账户的 status='DISABLED'，构造当前测试需要的状态或故障条件。
 // 轮询实际调度器，使当前可领取任务进入执行。
 // 断言 task(id)含有键值 "status","REVIEW_REQUIRED"。
 // 断言 exists(2)为真。
 // 断言 removalCalls.get()为零。
 @Test void signedClaimsDoNotReplaceCurrentDatabasePermissionAndRevocationStopsNewDelete()throws Exception{var c=command();f.actor.set(950002);code(()->service.request(c),ErrorCode.ACCESS_DENIED);f.actor.set(950001);long id=Long.parseLong(service.request(c).id());db().update("UPDATE sys_user SET status='DISABLED' WHERE id=950001");scheduler.poll();assertThat(task(id)).containsEntry("status","REVIEW_REQUIRED").containsEntry("error_code","PERMISSION_REVOKED").containsEntry("delete_attempt_count",0L);assertThat(exists(2)).isTrue();assertThat(removalCalls.get()).isZero();code(()->service.request(c),ErrorCode.ACCESS_DENIED);}
 // 验证过期预览版本与同键改变范围均不能创建额外删除意图。
 // 根据预览构造操作命令，绑定请求标识、代际、契约和显式确认。
 // 更新商品索引代际路由状态的 revision=revision+1，构造当前测试需要的状态或故障条件。
 // 核对操作被拒绝时的具体业务错误码。
 // 提交显式操作确认并申请任务。
 // 构造 ProductCleanupCommand，显式绑定请求标识、预期版本与操作确认。
 // 断言 商品索引清理任务记录数等于 1。
 @Test void stalePreviewRevisionAndChangedSameKeyScopeCannotCreateAnotherIntent(){var old=command();db().update("UPDATE ops_product_index_state SET revision=revision+1 WHERE namespace=?",f.namespace);code(()->service.request(old),ErrorCode.STATE_CONFLICT);var fresh=command();service.request(fresh);code(()->service.request(new ProductCleanupCommand(fresh.requestId(),fresh.sourceJobId(),fresh.physicalIndex(),fresh.indexUuid(),"b".repeat(64),"DELETE_INDEX")),ErrorCode.STATE_CONFLICT);assertThat(db().queryForObject("SELECT COUNT(*) FROM ops_product_index_cleanup WHERE namespace=?",Integer.class,f.namespace)).isEqualTo(1);}
 // 验证数据库约束拒绝空完成结果与缺失终态时间。
 // 提交显式操作确认并申请任务。
 // 验证该故障路径被拒绝，并抛出 org.springframework.dao.DataAccessException。
 // 断言 task(id)含有键值 "status","PENDING"。
 // 断言 商品索引重建任务记录数等于 3。
 @Test void databaseRejectsNullCompletionOutcomeAndMissingTerminalTime(){long id=request();assertThatThrownBy(()->db().update("UPDATE ops_product_index_cleanup SET status='COMPLETED',outcome=NULL,finished_at=UTC_TIMESTAMP(3) WHERE id=?",id)).isInstanceOf(org.springframework.dao.DataAccessException.class);assertThatThrownBy(()->db().update("UPDATE ops_product_index_cleanup SET status='CANCELLED',finished_at=NULL WHERE id=?",id)).isInstanceOf(org.springframework.dao.DataAccessException.class);assertThat(task(id)).containsEntry("status","PENDING").containsEntry("outcome",null);assertThat(db().queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild WHERE namespace=?",Integer.class,f.namespace)).isEqualTo(3);}

 // 建立需要人工核对的清理任务。
 // 提交显式操作确认并申请任务。
 // 按当前租约规则领取待处理任务。
 // 断言 tasks.reviewRequired(claim,ProductCleanupFailure.DEPENDENCY_UNAVAILABLE)为真。
 // 返回当前测试记录标识，供场景后续操作或断言复用。
 long reviewTask(){long id=request();var claim=tasks.claim("manual-review-fixture").orElseThrow();assertThat(tasks.reviewRequired(claim,ProductCleanupFailure.DEPENDENCY_UNAVAILABLE)).isTrue();return id;}
 // 把核对预览中的原 UUID、当前 UUID 和观察指纹绑定到人工缺失确认。
 // 参数 p：本场景传入的 ProductCleanupReconciliationService.ReconciliationPreview 类型参数。
 ProductCleanupAbsenceConfirmation absence(ProductCleanupReconciliationService.ReconciliationPreview p){return new ProductCleanupAbsenceConfirmation(p.physicalIndex(),p.indexUuid(),p.observedIndexUuid(),p.observationFingerprint(),"CONFIRM_ORIGINAL_ABSENT");}
 // 通过夹具主动删除旧物理索引，模拟外部完成删除。
 void externalDelete2()throws Exception{ProductRebuildExecutionIT.es.indices().delete(r->r.index(index(2)));}
 // 统计人工核对审计记录，检查重复确认不会重复落库。
 // 参数 id：当前操作的业务主键。
 int reconciliationAudit(long id){return db().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_CLEANUP' AND target_id=? AND action_code='PRODUCT_INDEX_CLEANUP_RECONCILED'",Integer.class,Long.toString(id));}
 // 包装真实索引观察端口，在第二次读取后阻塞，以构造重新授权与核对的并发交错。
 // 参数 entered：报告已到达故障点的同步信号；release：允许阻塞步骤继续的同步信号。
 // 创建线程安全调用计数器。
 // 包装真实索引观察端口，检查外部元数据读取不持有数据库事务，并返回该测试对象。
 // 读取指定物理索引的真实存在性、UUID 与别名观察结果，供清理授权及人工核对使用。
 // 按 (reads.incrementAndGet() 条件决定是否处理当前请求或退出等待。
 // 按 (!release.await(15,java.util.concurrent.TimeUnit.SECONDS) 条件决定是否处理当前请求或退出等待。
 // 捕获并发等待中断，按测试约定恢复中断标记并退出等待。
 // 将当前异常向外传播，使依赖故障或同步失败不能被误判为正常结果。
 // 返回o，供场景后续操作或断言复用。
 ProductIndexInventory blockedSecondRead(java.util.concurrent.CountDownLatch entered,java.util.concurrent.CountDownLatch release){var reads=new AtomicInteger();return new ProductIndexInventory(){public int readGeneration(ProductSearchIndexContract c){return inventory.readGeneration(c);}public Observation inspect(ProductSearchIndexContract c){var o=inventory.inspect(c);if(reads.incrementAndGet()==2){entered.countDown();try{if(!release.await(15,java.util.concurrent.TimeUnit.SECONDS))throw new IllegalStateException("Synthetic observation barrier timed out");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException("Synthetic observation interrupted");}}return o;}};}
 // 并发提交人工缺失结论，验证幂等且从不调用删除端口。
 // 建立需要人工核对的清理任务。
 // 通过夹具主动删除旧物理索引，模拟外部完成删除。
 // 把核对预览中的原 UUID、当前 UUID 和观察指纹绑定到人工缺失确认。
 // 创建场景所需线程池，支持受控并发或心跳调度。
 // 将本次观察结果加入集合。
 // 创建并发信号闩以固定测试交错顺序。
 // 在指定超时内等待并发屏障或业务条件成立。
 // 返回reconciliation.confirm(id,c).status()，供场景后续操作或断言复用。
 // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
 // 释放对应信号闩，让等待线程继续处理。
 // 断言 a.get(10,java.util.concurrent.TimeUnit.SECONDS)等于 "COMPLETED"。
 // 断言 b.get(10,java.util.concurrent.TimeUnit.SECONDS)等于 "COMPLETED"。
 // 断言 reconciliationAudit(id)等于 1。
 // 断言 task(id)含有键值 "outcome","ABSENT_CONFIRMED"。
 // 断言 reconciliation.confirm(id,c).status()等于 "COMPLETED"。
 // 构造 ProductCleanupAbsenceConfirmation 测试对象，并传入本场景需要的参数。
 // 断言 removalCalls.get()为零。
 @Test void manualAbsentConclusionIsConcurrentIdempotentAndNeverCallsRemoval()throws Exception{long id=reviewTask();externalDelete2();var c=absence(reconciliation.preview(id));var pool=java.util.concurrent.Executors.newFixedThreadPool(2);f.threads.add(pool);var start=new java.util.concurrent.CountDownLatch(1);java.util.concurrent.Callable<String> resolve=()->{start.await();return reconciliation.confirm(id,c).status();};var a=pool.submit(resolve);var b=pool.submit(resolve);start.countDown();assertThat(a.get(10,java.util.concurrent.TimeUnit.SECONDS)).isEqualTo("COMPLETED");assertThat(b.get(10,java.util.concurrent.TimeUnit.SECONDS)).isEqualTo("COMPLETED");assertThat(reconciliationAudit(id)).isEqualTo(1);assertThat(task(id)).containsEntry("outcome","ABSENT_CONFIRMED").containsEntry("delete_attempt_count",0L);assertThat(reconciliation.confirm(id,c).status()).isEqualTo("COMPLETED");code(()->reconciliation.confirm(id,new ProductCleanupAbsenceConfirmation(c.physicalIndex(),c.indexUuid(),"changed",c.observationFingerprint(),"CONFIRM_ORIGINAL_ABSENT")),ErrorCode.STATE_CONFLICT);assertThat(removalCalls.get()).isZero();}
 // 验证人工确认索引被替换时保留带别名的新实例与原授权证据。
 // 建立需要人工核对的清理任务。
 // 通过夹具主动删除旧物理索引，模拟外部完成删除。
 // 初始化指定代际的物理索引。
 // 设置并发屏障或任务租约，固定测试交错顺序。
 // 通过 HTTP 取得人工核对所需的实时物理索引观察结果。
 // 断言 p.observation()等于 "UUID_REPLACED"。
 // 断言 p.currentIndexHasAliases()为真。
 // 保存 replacement，供后续测试步骤使用。
 // 设置原子状态或故障模式。
 // 确认已读回的索引版本并推进数据库结果。
 // 断言 result.status()等于 "COMPLETED"。
 // 断言 result.authorizedBy()等于 "950001"。
 // 断言 exists(2)为真。
 // 断言 inventory.inspect(new ProductSearchIndexContract(f.namespace,2,2)).indexUuid()等于 replacement。
 // 断言 操作审计的 actor_user_id 查询值等于 950003L。
 // 断言 removalCalls.get()为零。
 @Test void manualReplacementConclusionRetainsAliasedReplacementAndOriginalAuthorization()throws Exception{long id=reviewTask();externalDelete2();f.indexes.provisionVersion(2);hold(true);var p=reconciliation.preview(id);assertThat(p.observation()).isEqualTo("UUID_REPLACED");assertThat(p.currentIndexHasAliases()).isTrue();String replacement=p.observedIndexUuid();f.actor.set(950003);var result=reconciliation.confirm(id,absence(p));assertThat(result.status()).isEqualTo("COMPLETED");assertThat(result.authorizedBy()).isEqualTo("950001");assertThat(exists(2)).isTrue();assertThat(inventory.inspect(new ProductSearchIndexContract(f.namespace,2,2)).indexUuid()).isEqualTo(replacement);assertThat(db().queryForObject("SELECT actor_user_id FROM sys_audit_log WHERE target_type='PRODUCT_INDEX_CLEANUP' AND target_id=? AND action_code='PRODUCT_INDEX_CLEANUP_RECONCILED'",Long.class,Long.toString(id))).isEqualTo(950003L);assertThat(removalCalls.get()).isZero();}
 // 验证关闭但仍存在的原索引不能被误判为已不存在。
 // 建立需要人工核对的清理任务。
 // 关闭当前资源或释放并发许可证。
 // 通过 HTTP 取得人工核对所需的实时物理索引观察结果。
 // 断言 p.observation()等于 "ORIGINAL_PRESENT"。
 // 断言 p.canReconcile()为假。
 // 核对操作被拒绝时的具体业务错误码。
 // 断言 task(id)含有键值 "status","REVIEW_REQUIRED"。
 // 断言 reconciliationAudit(id)为零。
 // 断言 removalCalls.get()为零。
 @Test void closedOriginalIsStillPresentAndCannotBeConcludedAbsent()throws Exception{long id=reviewTask();ProductRebuildExecutionIT.es.indices().close(r->r.index(index(2)));var p=reconciliation.preview(id);assertThat(p.observation()).isEqualTo("ORIGINAL_PRESENT");assertThat(p.canReconcile()).isFalse();code(()->reconciliation.confirm(id,absence(p)),ErrorCode.STATE_CONFLICT);assertThat(task(id)).containsEntry("status","REVIEW_REQUIRED");assertThat(reconciliationAudit(id)).isZero();assertThat(removalCalls.get()).isZero();}
 // 让人工结论审计失败，验证任务回滚且同一确认可以重试。
 // 建立需要人工核对的清理任务。
 // 通过夹具主动删除旧物理索引，模拟外部完成删除。
 // 把核对预览中的原 UUID、当前 UUID 和观察指纹绑定到人工缺失确认。
 // 安装合成故障触发器，在指定写入阶段主动拒绝 SQL，以检验整笔事务是否回滚。
 // 核对操作被拒绝时的具体业务错误码。
 // 断言 task(id)含有键值 "status","REVIEW_REQUIRED"。
 // 断言 reconciliationAudit(id)为零。
 // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
 // 断言 reconciliation.confirm(id,c).status()等于 "COMPLETED"。
 // 断言 reconciliationAudit(id)等于 1。
 // 断言 removalCalls.get()为零。
 @Test void manualConclusionAuditFailureRollsBackTaskAndSameConfirmationCanRetry()throws Exception{long id=reviewTask();externalDelete2();var c=absence(reconciliation.preview(id));db().execute("CREATE TRIGGER reject_cleanup_reconcile BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.action_code='PRODUCT_INDEX_CLEANUP_RECONCILED' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic reconciliation audit rejection'; END IF; END");try{code(()->reconciliation.confirm(id,c),ErrorCode.DEPENDENCY_UNAVAILABLE);assertThat(task(id)).containsEntry("status","REVIEW_REQUIRED").containsEntry("outcome",null);assertThat(reconciliationAudit(id)).isZero();}finally{db().execute("DROP TRIGGER reject_cleanup_reconcile");}assertThat(reconciliation.confirm(id,c).status()).isEqualTo("COMPLETED");assertThat(reconciliationAudit(id)).isEqualTo(1);assertThat(removalCalls.get()).isZero();}
 // 并发重新授权后，验证旧的缺失观察不能覆盖新的任务状态。
 // 建立需要人工核对的清理任务。
 // 保存 eligible，供后续测试步骤使用。
 // 通过夹具主动删除旧物理索引，模拟外部完成删除。
 // 把核对预览中的原 UUID、当前 UUID 和观察指纹绑定到人工缺失确认。
 // 创建并发信号闩以固定测试交错顺序。
 // 组合任务状态与实时索引观察，以显式确认结清原实例缺失或被替换的任务。
 // 创建场景所需线程池，支持受控并发或心跳调度。
 // 将本次观察结果加入集合。
 // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
 // 断言 entered.await(10,java.util.concurrent.TimeUnit.SECONDS)为真。
 // 绑定当前物理索引、UUID 和候选指纹，构造新的显式删除授权。
 // 无论断言是否成功，都释放阻塞线程。
 // 断言 future.get(10,java.util.concurrent.TimeUnit.SECONDS)等于 ErrorCode.STATE_CONFLICT。
 // 断言 task(id)含有键值 "status","PENDING"。
 // 断言 reconciliationAudit(id)为零。
 // 轮询实际调度器，使当前可领取任务进入执行。
 // 断言 task(id)含有键值 "status","COMPLETED"。
 // 断言 removalCalls.get()为零。
 @Test void concurrentReauthorizationCannotBeOverwrittenByOldAbsenceObservation()throws Exception{long id=reviewTask();var eligible=previews.reviewTarget(source);externalDelete2();var c=absence(reconciliation.preview(id));var entered=new java.util.concurrent.CountDownLatch(1);var release=new java.util.concurrent.CountDownLatch(1);var observer=tx(new ProductCleanupReconciliationService(tasks,blockedSecondRead(entered,release),Clock.systemUTC()));var pool=java.util.concurrent.Executors.newSingleThreadExecutor();f.threads.add(pool);var future=pool.submit(()->{try{observer.confirm(id,c);return null;}catch(ApiException e){return e.errorCode();}});try{assertThat(entered.await(10,java.util.concurrent.TimeUnit.SECONDS)).isTrue();tasks.resume(id,eligible);}finally{release.countDown();}assertThat(future.get(10,java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(ErrorCode.STATE_CONFLICT);assertThat(task(id)).containsEntry("status","PENDING");assertThat(reconciliationAudit(id)).isZero();scheduler.poll();assertThat(task(id)).containsEntry("status","COMPLETED").containsEntry("outcome","ABSENT_CONFIRMED");assertThat(removalCalls.get()).isZero();}
 // 读取元数据后撤权，验证最终写入被阻止，另一名管理员可重新确认。
 // 建立需要人工核对的清理任务。
 // 通过夹具主动删除旧物理索引，模拟外部完成删除。
 // 把核对预览中的原 UUID、当前 UUID 和观察指纹绑定到人工缺失确认。
 // 创建并发信号闩以固定测试交错顺序。
 // 组合任务状态与实时索引观察，以显式确认结清原实例缺失或被替换的任务。
 // 创建场景所需线程池，支持受控并发或心跳调度。
 // 将本次观察结果加入集合。
 // 向独立线程提交操作，构造并发领取、写入或权限变更的交错。
 // 断言 entered.await(10,java.util.concurrent.TimeUnit.SECONDS)为真。
 // 更新用户账户的 status='DISABLED'，构造当前测试需要的状态或故障条件。
 // 无论断言是否成功，都释放阻塞线程。
 // 断言 future.get(10,java.util.concurrent.TimeUnit.SECONDS)等于 ErrorCode.ACCESS_DENIED。
 // 断言 task(id)含有键值 "status","REVIEW_REQUIRED"。
 // 设置原子状态或故障模式。
 // 断言 reconciliation.confirm(id,c).status()等于 "COMPLETED"。
 // 断言 reconciliationAudit(id)等于 1。
 // 断言 removalCalls.get()为零。
 @Test void permissionRevokedAfterMetadataReadStopsFinalMutationUntilAnotherAdminConfirms()throws Exception{long id=reviewTask();externalDelete2();var c=absence(reconciliation.preview(id));var entered=new java.util.concurrent.CountDownLatch(1);var release=new java.util.concurrent.CountDownLatch(1);var observer=tx(new ProductCleanupReconciliationService(tasks,blockedSecondRead(entered,release),Clock.systemUTC()));var pool=java.util.concurrent.Executors.newSingleThreadExecutor();f.threads.add(pool);var future=pool.submit(()->{try{observer.confirm(id,c);return null;}catch(ApiException e){return e.errorCode();}});try{assertThat(entered.await(10,java.util.concurrent.TimeUnit.SECONDS)).isTrue();db().update("UPDATE sys_user SET status='DISABLED' WHERE id=950001");}finally{release.countDown();}assertThat(future.get(10,java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(ErrorCode.ACCESS_DENIED);assertThat(task(id)).containsEntry("status","REVIEW_REQUIRED");f.actor.set(950003);assertThat(reconciliation.confirm(id,c).status()).isEqualTo("COMPLETED");assertThat(reconciliationAudit(id)).isEqualTo(1);assertThat(removalCalls.get()).isZero();}
 // 改变实时索引元数据，验证旧凭据被拒且替换实例必须重新观察。
 // 建立需要人工核对的清理任务。
 // 通过夹具主动删除旧物理索引，模拟外部完成删除。
 // 把核对预览中的原 UUID、当前 UUID 和观察指纹绑定到人工缺失确认。
 // 创建线程安全调用计数器。
 // 包装真实索引观察端口，检查外部元数据读取不持有数据库事务。
 // 读取指定物理索引的真实存在性、UUID 与别名观察结果，供清理授权及人工核对使用。
 // 按 (reads.incrementAndGet() 条件决定是否处理当前请求或退出等待。
 // 返回o，供场景后续操作或断言复用。
 // 组合任务状态与实时索引观察，以显式确认结清原实例缺失或被替换的任务。
 // 核对操作被拒绝时的具体业务错误码。
 // 断言 task(id)含有键值 "status","REVIEW_REQUIRED"。
 // 通过 HTTP 取得人工核对所需的实时物理索引观察结果。
 // 断言 fresh.observation()等于 "UUID_REPLACED"。
 // 断言 reconciliation.confirm(id,absence(fresh)).status()等于 "COMPLETED"。
 // 断言 exists(2)为真。
 // 断言 removalCalls.get()为零。
 @Test void changedLiveMetadataRejectsOldProofAndReplacementNeedsFreshObservation()throws Exception{long id=reviewTask();externalDelete2();var c=absence(reconciliation.preview(id));var reads=new AtomicInteger();ProductIndexInventory changing=new ProductIndexInventory(){public int readGeneration(ProductSearchIndexContract index){return inventory.readGeneration(index);}public Observation inspect(ProductSearchIndexContract index){var o=inventory.inspect(index);if(reads.incrementAndGet()==1)f.indexes.provisionVersion(2);return o;}};var observer=tx(new ProductCleanupReconciliationService(tasks,changing,Clock.systemUTC()));code(()->observer.confirm(id,c),ErrorCode.STATE_CONFLICT);assertThat(task(id)).containsEntry("status","REVIEW_REQUIRED");var fresh=reconciliation.preview(id);assertThat(fresh.observation()).isEqualTo("UUID_REPLACED");assertThat(reconciliation.confirm(id,absence(fresh)).status()).isEqualTo("COMPLETED");assertThat(exists(2)).isTrue();assertThat(removalCalls.get()).isZero();}

 // 验证已取消且原实例缺失的任务可直接结清，无需恢复删除。
 // 提交显式操作确认并申请任务。
 // 断言 service.cancel(id).status()等于 "CANCELLED"。
 // 通过夹具主动删除旧物理索引，模拟外部完成删除。
 // 通过 HTTP 取得人工核对所需的实时物理索引观察结果。
 // 断言 p.canReconcile()为真。
 // 断言 reconciliation.confirm(id,absence(p)).status()等于 "COMPLETED"。
 // 断言 task(id)含有键值 "outcome","ABSENT_CONFIRMED"。
 // 断言 removalCalls.get()为零。
 // 断言 reconciliationAudit(id)等于 1。
 @Test void cancelledMissingOriginalCanBeConcludedWithoutResumingDeletion()throws Exception{long id=request();assertThat(service.cancel(id).status()).isEqualTo("CANCELLED");externalDelete2();var p=reconciliation.preview(id);assertThat(p.canReconcile()).isTrue();assertThat(reconciliation.confirm(id,absence(p)).status()).isEqualTo("COMPLETED");assertThat(task(id)).containsEntry("outcome","ABSENT_CONFIRMED").containsEntry("delete_attempt_count",0L);assertThat(removalCalls.get()).isZero();assertThat(reconciliationAudit(id)).isEqualTo(1);}

}
