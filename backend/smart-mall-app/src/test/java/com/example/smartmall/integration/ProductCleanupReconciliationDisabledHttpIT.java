// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;
// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;
// 引入专用合成 JWT 密钥，供集成测试签发和验证令牌。
import com.example.smartmall.search.application.*;import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexRemoval;import com.example.smartmall.test.JwtTestKeys;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.*;import java.net.*;import java.net.http.*;import java.nio.file.*;import java.time.*;import java.util.*;
// 引入测试用例、生命周期或容器管理注解。
import org.junit.jupiter.api.*;import org.springframework.beans.factory.annotation.Autowired;import org.springframework.boot.test.context.SpringBootTest;import org.springframework.boot.test.web.server.LocalServerPort;import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.security.crypto.password.PasswordEncoder;import org.springframework.test.annotation.DirtiesContext;import org.springframework.test.context.*;import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
// 引入测试用例、生命周期或容器管理注解。
import org.testcontainers.containers.GenericContainer;import org.testcontainers.containers.MySQLContainer;import org.testcontainers.containers.wait.strategy.Wait;import org.testcontainers.junit.jupiter.Container;import org.testcontainers.junit.jupiter.Testcontainers;
// 由 Testcontainers 管理本类声明的容器生命周期。
@Testcontainers
// 在本类结束后废弃 Spring 上下文，隔离监视桩和连接池状态。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动实际 Spring Boot 测试上下文；随机端口模式通过真实 HTTP 覆盖过滤器与控制器。
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
 // 关闭测试启动横幅；限制测试日志级别；关闭商品索引清理；关闭商品索引重建；关闭商品增量工作线程；关闭知识索引工作线程；关闭RAG 恢复任务；关闭订单超时任务；关闭审计导出任务。
 "spring.main.banner-mode=off","logging.level.root=WARN","smart-mall.search.product-cleanup.enabled=false","smart-mall.search.product-rebuild.enabled=false","smart-mall.search.product-worker.enabled=false","smart-mall.knowledge.index-worker.enabled=false","smart-mall.rag.recovery.enabled=false","smart-mall.trade.order-timeout.enabled=false","smart-mall.admin.audit-export.enabled=false",
 // 关闭对象存储集成；为测试对象存储提供合成认证值；指定本地测试上游或空地址；配置合成上游标识或空值；固定测试向量维度以匹配索引契约；隔离测试索引命名空间。
 "smart-mall.infrastructure.minio.enabled=false","smart-mall.infrastructure.minio.access-key=synthetic","smart-mall.infrastructure.minio.secret-key=synthetic-secret","smart-mall.chat.base-url=","smart-mall.chat.api-key=","smart-mall.embedding.base-url=","smart-mall.embedding.api-key=","smart-mall.embedding.dimensions=2","smart-mall.search.product.embedding-dimensions=2","smart-mall.search.knowledge.embedding-dimensions=2","smart-mall.deployment.elasticsearch-index-prefix=cleanup-reconcile-disabled-it",
 // 限定测试浏览器来源以验证 CORS；配置合成的个人信息加密密钥；配置合成的个人信息摘要密钥；关闭ES 健康检查；关闭Redis 仓储扫描。
 "smart-mall.security.cors.allowed-origins[0]=http://localhost:5173","smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=","smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=","management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 验证索引清理任务的人工核对的集成行为。
class ProductCleanupReconciliationDisabledHttpIT {
 // 创建 JSON 编解码器。
 // 保存 测试登录口令，供本类场景共享。
 static final ObjectMapper JSON=new ObjectMapper();static final String PASSWORD="SyntheticReconcile123!";
 // 声明真实 MySQL 测试容器，固定镜像版本及合成数据库参数。
 @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36").withImagePullPolicy(n->false).withDatabaseName("cleanup_reconcile_disabled_it").withUsername("test").withPassword("synthetic-test");
 // 声明真实 Redis 测试容器，固定依赖环境以验证实际持久化行为。
 @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(n->false).withExposedPorts(6379);
 // 声明真实 Elasticsearch 测试容器，固定依赖环境以验证实际持久化行为。
 @Container static final GenericContainer<?> ES=new GenericContainer<>("smart-mall-elasticsearch:8.15.3-ik").withImagePullPolicy(n->false).withEnv("discovery.type","single-node").withEnv("xpack.security.enabled","false").withEnv("ingest.geoip.downloader.enabled","false").withEnv("ES_JAVA_OPTS","-Xms256m -Xmx256m").withExposedPorts(9200).waitingFor(Wait.forHttp("/").forStatusCode(200).withStartupTimeout(Duration.ofMinutes(2)));
 // 把容器实际地址和合成 JWT 密钥注册为 Spring 测试配置。
 // 参数 r：动态配置注册器或当前响应。
 // 使用测试 MySQL 容器的 JDBC 地址。
 // 使用测试数据库用户名。
 // 使用容器合成数据库口令。
 // 使用 Redis 容器实际宿主地址。
 // 使用 Redis 映射到宿主机的端口。
 // 配置测试 Redis 认证参数。
 // 设置测试 Elasticsearch 地址。
 // 使用测试专用 JWT 私钥进行签名。
 // 使用测试专用 JWT 公钥验证令牌。
 @DynamicPropertySource static void props(DynamicPropertyRegistry r){r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");r.add("spring.elasticsearch.uris",()->"http://"+ES.getHost()+":"+ES.getMappedPort(9200));r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);}
 // 监视真实业务 Bean，保留实际 SQL 并在指定时点注入故障。
 // 注入测试应用实际端口，后续 HTTP 请求据此定位当前实例。
 // 从测试上下文注入直接核对数据库事实的 JDBC 模板。
 // 从测试上下文注入测试用户密码编码器。
 // 从测试上下文注入测试业务配置。
 // 从测试上下文注入测试应用上下文。
 @LocalServerPort int port;@Autowired JdbcTemplate jdbc;@Autowired PasswordEncoder encoder;@Autowired ProductCleanupProperties properties;@Autowired org.springframework.context.ApplicationContext context;@MockitoSpyBean ElasticsearchProductIndexRemoval removal;
 // 创建可追加的场景结果集合。
 // 保存 真实 HTTP 客户端，供本类场景共享。
 // 保存 场景是否走完所有断言的标志，供后续测试步骤使用。
 final HttpClient http=HttpClient.newHttpClient();final List<Map<String,Object>> requests=new ArrayList<>();boolean completed;
 // 在删除工作线程关闭且无模型服务时，验证仅核对元数据仍能结清任务。
 @Test void metadataOnlyResolutionWorksWithDeletionWorkersDisabledAndNoModelProvider()throws Exception{
  // 断言 properties.enabled()为假。
  // 断言 context.getBeansOfType(ProductCleanupExecutor.class)为空集合或空值。
  // 断言 context.getBeansOfType(ProductCleanupScheduler.class)为空集合或空值。
  assertThat(properties.enabled()).isFalse();assertThat(context.getBeansOfType(ProductCleanupExecutor.class)).isEmpty();assertThat(context.getBeansOfType(ProductCleanupScheduler.class)).isEmpty();
  // 向用户账户写入合成前置记录，固定后续接口与事务断言的起点。
  // 向用户角色关联授予 PLATFORM_ADMIN，使当前数据库角色成为权限校验依据。
  jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (995001,'reconcile_disabled_admin',?,'Synthetic observer','ACTIVE')",encoder.encode(PASSWORD));jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 995001,id FROM sys_role WHERE role_code='PLATFORM_ADMIN'");
  // 向商品索引重建任务写入FAILED状态的合成前置记录，固定后续接口与事务断言的起点。
  jdbc.update("INSERT INTO ops_product_index_rebuild(id,job_no,namespace,requested_by,idempotency_key,request_hash,source_generation,target_generation,embedding_dimensions,max_products,max_embedding_calls,status,created_at,finished_at) VALUES (995010,'PR-DISABLED','cleanup-reconcile-disabled-it',995001,UNHEX(REPEAT('01',16)),UNHEX(REPEAT('ab',32)),1,2,2,1,1,'FAILED',UTC_TIMESTAMP(3)-INTERVAL 9 DAY,UTC_TIMESTAMP(3)-INTERVAL 8 DAY)");
  // 向商品索引清理任务写入REVIEW_REQUIRED状态的合成前置记录，固定后续接口与事务断言的起点。
  jdbc.update("INSERT INTO ops_product_index_cleanup(id,task_no,namespace,source_job_id,requested_by,authorized_by,request_key,request_hash,target_generation,embedding_dimensions,index_uuid,preview_hash,status) VALUES (995020,'PC-DISABLED','cleanup-reconcile-disabled-it',995010,995001,995001,UNHEX(REPEAT('02',16)),UNHEX(REPEAT('cd',32)),2,2,'synthetic-disabled-old',UNHEX(REPEAT('ef',32)),'REVIEW_REQUIRED')");
  // 断言 p中的 observation等于 "INDEX_ABSENT"。
  // 场景 login：发送该步骤的真实业务请求并保留响应供后续核对。
  // 保存 base，供后续测试步骤使用。
  // 场景 preview-while-disabled：发送该步骤的真实业务请求并保留响应供后续核对。
  // 创建保留插入顺序的验收事实映射。
  // 记录当前业务事实。
  String token=call("login","POST","/auth/login",null,Map.of("account","reconcile_disabled_admin","password",PASSWORD)).path("accessToken").asText();String base="/admin/catalog/index-cleanups/995020";var p=call("preview-while-disabled","GET",base+"/reconciliation-preview",token,null);assertThat(p.path("observation").asText()).isEqualTo("INDEX_ABSENT");var body=new LinkedHashMap<String,Object>();body.put("physicalIndex",p.path("physicalIndex").asText());body.put("indexUuid",p.path("indexUuid").asText());body.put("observedIndexUuid",null);body.put("observationFingerprint",p.path("observationFingerprint").asText());body.put("confirmation","CONFIRM_ORIGINAL_ABSENT");
  // 断言 call("confirm-while-disabled","POST",base+"/reconcile",token,body)中的 outcome等于 "ABSENT_CONFIRMED"。
  // 断言 call("replay-while-disabled","POST",base+"/reconcile",token,body)中的 状态等于 "COMPLETED"。
  // 核对受监视端口的调用次数或未调用约束。
  // 断言 操作审计记录数等于 1。
  // 仅在前面的业务断言全部通过后，将场景标记为完成。
  assertThat(call("confirm-while-disabled","POST",base+"/reconcile",token,body).path("outcome").asText()).isEqualTo("ABSENT_CONFIRMED");assertThat(call("replay-while-disabled","POST",base+"/reconcile",token,body).path("status").asText()).isEqualTo("COMPLETED");verify(removal,never()).remove(any(),anyString());assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_INDEX_CLEANUP_RECONCILED' AND target_id='995020'",Integer.class)).isEqualTo(1);completed=true;
 }
 // 按给定名称、身份和预期状态发送请求，并检查响应，保留可核对的验收结果。
 // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文。
 // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
 // 仅在提供身份令牌时添加 Bearer 认证头。
 // 按 (method.equals("POST") 条件决定是否处理当前请求或退出等待。
 // 仅在携带请求体时声明 JSON 内容类型，并按指定方法发送内容。
 // 发送真实 HTTP 请求并读取响应，验证过滤器、控制器及服务整条链路。
 // 记录当前请求名称和响应状态，便于归档与定位失败步骤。
 // 断言 HTTP 响应状态码等于 200。
 // 按 (!path.equals("/auth/login") 条件决定是否处理当前请求或退出等待。
 // 解析统一响应并返回业务数据或登录令牌，供后续请求与断言使用。
 JsonNode call(String name,String method,String path,String token,Object body)throws Exception{var r=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1"+path)).timeout(Duration.ofSeconds(20));if(token!=null)r.header("Authorization","Bearer "+token);if(method.equals("POST"))r.header("Origin","http://localhost:5173");if(body!=null)r.header("Content-Type","application/json");var response=http.send(r.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body))).build(),HttpResponse.BodyHandlers.ofString());requests.add(Map.of("case",name,"status",response.statusCode()));assertThat(response.statusCode()).as(name+" "+response.body()).isEqualTo(200);if(!path.equals("/auth/login"))assertThat(response.headers().firstValue("Cache-Control").orElse("")).contains("no-store");return JSON.readTree(response.body()).path("data");}
 // 在用例结束后归档请求状态和业务事实，保留失败时的已完成步骤。
 // 确定当前场景的验收证据或合成资源文件路径。
 // 创建本次验收证据的父目录，供结果写出。
 // 读取操作审计的实际数据库事实，作为接口返回值之外的核对依据。
 @AfterEach void save()throws Exception{var p=Path.of("target/gates/product-index-reconciliation-disabled-http.json");Files.createDirectories(p.toAbsolutePath().getParent());JSON.writerWithDefaultPrettyPrinter().writeValue(p.toFile(),Map.of("completed",completed,"requests",requests,"facts",Map.of("cleanupExecutionEnabled",false,"cleanupExecutorBeans",context.getBeansOfType(ProductCleanupExecutor.class).size(),"cleanupSchedulerBeans",context.getBeansOfType(ProductCleanupScheduler.class).size(),"manualAuditRows",jdbc.queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE action_code='PRODUCT_INDEX_CLEANUP_RECONCILED'",Integer.class),"removalCalls",0,"modelProvidersConfigured",false),"scope","Actual HTTP login/metadata confirmation/replay with deletion workers disabled and no model endpoints; synthetic review intent and missing physical index","limitations","Synthetic legacy scope does not establish historical existence; no actual index deletion in this class"));}
}
