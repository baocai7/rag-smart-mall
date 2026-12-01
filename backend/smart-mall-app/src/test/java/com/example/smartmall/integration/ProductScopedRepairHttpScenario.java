// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 AssertJ 断言，用于核对业务结果、异常及持久化事实。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 监视与桩工具，控制调用时点、故障结果或端口调用次数。
import static org.mockito.Mockito.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.*;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.domain.*;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.atomic.AtomicBoolean;

// 在单独记录的管理员和清理阶段之后，追加商品运营角色的修复验收。
/** Appends product-operator repair after the separately observed administrator/cleanup phases. */
// 验证限定单商品的索引修复的集成行为。
final class ProductScopedRepairHttpScenario {
    // 保存 共享重建测试夹具，供本类场景共享。
    final ProductRepairWorkflowHost f;
    // 创建保留插入顺序的验收事实映射。
    final Map<String,Object> facts=new LinkedHashMap<>();
    // 保存 场景是否走完所有断言的标志，供后续测试步骤使用。
    boolean completed;
    // 更新共享重建测试夹具，供当前场景后续步骤读取。
    ProductScopedRepairHttpScenario(ProductRepairWorkflowHost f){this.f=f;}
    // 生成指定商品的索引修复接口基础路径。
    // 参数 product：目标商品公开标识。
    String base(String product){return "/admin/catalog/products/"+product+"/index-repairs";}

    // 在宿主提供的真实服务与 HTTP 入口上运行可复用验收场景。
    // 参数 admin：管理员访问令牌；operator：商品运营访问令牌；customer：顾客访问令牌；target：被附加事务边界的服务实例；other：其他用户访问令牌；draft：本场景传入的 String 类型参数。
    void run(String admin,String operator,String customer,String target,String other,String draft)throws Exception {
        // 提供向量调用计数器或合成向量客户端。
        // 从监视端口调用记录统计实际物理删除次数。
        int models=f.embeddings().get();long removalBefore=removals();
        // 前置阶段曾为非管理员额外授予维护权限；本阶段验证单商品修复不依赖该额外权限。
        // Prior phases deliberately granted maintenance to a non-admin. This phase proves it is unnecessary.
        // 提供核对数据库事实的 JDBC 模板。
        f.jdbc().update("DELETE rp FROM sys_role_permission rp JOIN sys_role r ON r.id=rp.role_id JOIN sys_permission p ON p.id=rp.permission_id WHERE r.role_code='PRODUCT_OPERATOR' AND p.permission_code='maintenance:manage'");
        // 生成指定商品的索引修复接口基础路径。
        String path=base(target);
        // 场景 anonymous：以匿名身份验证认证边界，预期 401（未认证拒绝）。
        call("anonymous","GET",path+"/preview",null,null,401);
        // 场景 customer：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        call("customer","GET",path+"/preview",customer,null,403);
        // 场景 query-namespace：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        call("query-namespace","GET",path+"/preview?namespace=other",operator,null,400);
        // 场景 preview：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var preview=json("preview","GET",path+"/preview",operator,null,200);
        // 根据预览构造操作命令，绑定请求标识、代际、契约和显式确认。
        var command=command(preview);
        // 创建保留插入顺序的验收事实映射。
        // 记录当前业务事实。
        var wrong=new LinkedHashMap<>(command);wrong.put("productId",other);
        // 场景 body-target-override：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        call("body-target-override","POST",path,operator,wrong,400);
        // 场景 scoped-repair-duplicate-json：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        f.raw("scoped-repair-duplicate-json","POST",path,operator,f.mapper().writeValueAsString(command).replace("\"REPAIR\"","\"REPAIR\",\"confirmation\":\"REPAIR\""),400);
        // 场景 administrator-full-preview-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 403（当前权限不足拒绝）。
        call("administrator-full-preview-denied","GET",f.basePath()+"/preview",operator,null,403);
        // 提供核对数据库事实的 JDBC 模板。
        String full=f.jdbc().queryForObject("SELECT id FROM ops_product_index_rebuild WHERE namespace='"+f.deploymentNamespace()+"' AND target_generation=2",String.class);
        // 场景 full-job-hidden：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        call("full-job-hidden","GET",path+"/"+full,operator,null,404);
        // 场景 full-cancel-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        call("full-cancel-denied","POST",path+"/"+full+"/cancel",operator,Map.of("confirmed",true),404);
        // 场景 full-publish-denied：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        call("full-publish-denied","POST",path+"/"+full+"/publish",operator,publication(f.json("scoped-repair-full-admin-detail","GET",f.basePath()+"/"+full,admin,null,null,200)),404);

        // 提供真实测试 Elasticsearch 客户端。
        var oldTarget=f.es().get(r->r.index(f.ns()+6).id(target),Map.class);
        // 创建保留插入顺序的验收事实映射。
        // 记录当前业务事实。
        var corruption=new LinkedHashMap<String,Object>(oldTarget.source());corruption.put("title","Synthetic same-version target corruption");
        // 向指定测试代际写入特定版本内容，模拟索引漂移。
        f.overwrite(6,target,oldTarget.version(),corruption);
        // 提供真实测试 Elasticsearch 客户端。
        var otherBefore=f.es().get(r->r.index(f.ns()+6).id(other),Map.class).source();
        // 统计索引重建任务数量，验证拒绝或幂等请求未多建任务。
        int beforeTasks=countTasks();
        // 提供核对数据库事实的 JDBC 模板。
        f.jdbc().execute("CREATE TRIGGER reject_scoped_repair_request BEFORE INSERT ON sys_audit_log FOR EACH ROW BEGIN IF NEW.actor_user_id="+f.operatorUserId()+" AND NEW.action_code='PRODUCT_REPAIR_REQUESTED' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic scoped repair audit rejection'; END IF; END");
        // 断言 数据库索引任务数等于 beforeTasks。
        // 场景 admission-audit-rollback：发送该步骤的真实业务请求并保留响应供后续核对，预期 503（依赖不可用拒绝）。
        try{call("admission-audit-rollback","POST",path,operator,command,503);assertThat(countTasks()).isEqualTo(beforeTasks);}
        // 无论断言是否成功，都执行本场景的资源或故障状态恢复。
        finally{f.jdbc().execute("DROP TRIGGER reject_scoped_repair_request");}
        // 创建场景所需线程池，支持受控并发或心跳调度。
        // 保存 索引任务标识或任务记录，供后续测试步骤使用。
        var pool=Executors.newFixedThreadPool(2);String job;
        // 进入需要故障恢复或异常断言保护的测试步骤。
        // 场景 concurrent-a：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
        // 场景 concurrent-b：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
        try{var a=pool.submit(()->json("concurrent-a","POST",path,operator,command,202));var b=pool.submit(()->json("concurrent-b","POST",path,operator,command,202));
            // 断言 b.get(20,TimeUnit.SECONDS)中的 主键等于 job。
            // 在有限超时内取得异步结果，确保并发操作实际完成。
            job=a.get(20,TimeUnit.SECONDS).path("id").asText();assertThat(b.get(20,TimeUnit.SECONDS).path("id").asText()).isEqualTo(job);
        // 断言 pool.awaitTermination(10,TimeUnit.SECONDS)为真。
        // 无论断言是否成功，都回收测试执行器。
        }finally{pool.shutdownNow();assertThat(pool.awaitTermination(10,TimeUnit.SECONDS)).isTrue();}
        // 在指定超时内等待并发屏障或业务条件成立。
        // 核对读别名实际指向预期代际。
        f.await("scoped repair ready",()->"READY".equals(f.status(job)));f.aliasIs(6);
        // 场景 ready-detail：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var ready=json("ready-detail","GET",path+"/"+job,operator,null,200);
        // 断言 ready中的 待修复商品标识等于 target。
        // 断言 ready中的 reservedEmbeddingCalls等于 1。
        assertThat(ready.path("repairProductId").asText()).isEqualTo(target);assertThat(ready.path("reservedEmbeddingCalls").asInt()).isEqualTo(1);
        // 断言 f.embeddings().get()-models等于 1。
        assertThat(f.embeddings().get()-models).isEqualTo(1);
        // 断言 数据库索引任务数等于 beforeTasks+1。
        // 断言 audits(job,"PRODUCT_REPAIR_REQUESTED")等于 1。
        assertThat(countTasks()).isEqualTo(beforeTasks+1);assertThat(audits(job,"PRODUCT_REPAIR_REQUESTED")).isEqualTo(1);
        // 场景 other-product-detail：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        call("other-product-detail","GET",base(other)+"/"+job,operator,null,404);
        // 场景 other-product-cancel：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        call("other-product-cancel","POST",base(other)+"/"+job+"/cancel",operator,Map.of("confirmed",true),404);
        // 场景 other-product-publish：发送该步骤的真实业务请求并保留响应供后续核对，预期 404（资源不存在或不可见）。
        call("other-product-publish","POST",base(other)+"/"+job+"/publish",operator,publication(ready),404);
        // 场景 generic-publish-confirmation：发送该步骤的真实业务请求并保留响应供后续核对，预期 400（参数或格式校验失败）。
        call("generic-publish-confirmation","POST",path+"/"+job+"/publish",operator,f.publication(ready),400);
        // 断言 json("request-replay","POST",path,operator,command,202)中的 主键等于 job。
        assertThat(json("request-replay","POST",path,operator,command,202).path("id").asText()).isEqualTo(job);
        // 场景 same-key-other-product：发送该步骤的真实业务请求并保留响应供后续核对，预期 409（版本、状态或幂等冲突）。
        call("same-key-other-product","POST",base(other),operator,command,409);

        // 创建并发信号闩以固定测试交错顺序。
        // 创建原子故障开关。
        var publicationEntered=new CountDownLatch(1);var publicationRelease=new CountDownLatch(1);var blockPublication=new AtomicBoolean(true);
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->{var claim=(ProductPublicationClaim)inv.getArgument(0);if(claim.job().id()==Long.parseLong(job)&&blockPublication.compareAndSet(true,false)){
                // 将同步或资源故障转为明确的测试失败。
                // 释放对应信号闩，让等待线程继续处理。
                // 按 (!publicationRelease.await(10,TimeUnit.SECONDS) 条件决定是否处理当前请求或退出等待。
                publicationEntered.countDown();if(!publicationRelease.await(10,TimeUnit.SECONDS))throw new IllegalStateException("Synthetic publication barrier expired.");}
            // 返回inv.callRealMethod();}).when(f.publicationExecutor()).execute(any())，供场景后续操作或断言复用。
            // 返回inv.callRealMethod()，供场景后续操作或断言复用。
            // 把故障回调绑定到指定的监视方法。
            return inv.callRealMethod();}).when(f.publicationExecutor()).execute(any());
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try{
            // 场景 publish-intent：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
            call("publish-intent","POST",path+"/"+job+"/publish",operator,publication(ready),202);
            // 断言 publicationEntered.await(10,TimeUnit.SECONDS)为真。
            // 启用或禁用数据库中的运营角色，验证当前角色状态立即影响请求。
            // 释放对应信号闩，让等待线程继续处理。
            assertThat(publicationEntered.await(10,TimeUnit.SECONDS)).isTrue();setOperatorRole(false);publicationRelease.countDown();
            // 在指定超时内等待并发屏障或业务条件成立。
            f.await("revoked operator publication deferred",()->"PUBLISH_PERMISSION_REVOKED".equals(f.jdbc().queryForObject("SELECT error_code FROM ops_product_index_rebuild WHERE id=?",String.class,job)));
            // 场景 warm-jwt-revoked-detail：沿用预热过的 JWT，验证当前数据库授权仍然生效，预期 403（当前权限不足拒绝）。
            // 核对读别名实际指向预期代际。
            f.aliasIs(6);call("warm-jwt-revoked-detail","GET",path+"/"+job,operator,null,403);
            // 场景 current-admin-reauthorize-repair：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
            call("current-admin-reauthorize-repair","POST",path+"/"+job+"/publish",admin,publication(ready),202);
            // 在指定超时内等待并发屏障或业务条件成立。
            f.await("reauthorized repair published",()->"PUBLISHED".equals(f.status(job)));
        // 无论断言是否成功，都释放阻塞线程。
        // 启用或禁用数据库中的运营角色，验证当前角色状态立即影响请求。
        // 恢复指定监视方法的真实实现。
        }finally{publicationRelease.countDown();setOperatorRole(true);doCallRealMethod().when(f.publicationExecutor()).execute(any());}
        // 断言 published等于 9。
        // 计算当前配置项对应的接口路径。
        // 核对读别名实际指向预期代际。
        int published=ready.path("targetGeneration").asInt();assertThat(published).isEqualTo(9);f.aliasIs(published);
        // 提供真实测试 Elasticsearch 客户端。
        var repaired=f.es().get(r->r.index(f.ns()+published).id(target),Map.class);
        // 断言 商品标题 字段值等于 oldTarget.source(。
        // 断言 repaired.version()等于 oldTarget.version()。
        assertThat(repaired.source().get("title")).isEqualTo(oldTarget.source().get("title"));assertThat(repaired.version()).isEqualTo(oldTarget.version());
        // 断言 f.es().get(r->r.index(f.ns()+published).id(other),Map.class).source()等于 otherBefore。
        assertThat(f.es().get(r->r.index(f.ns()+published).id(other),Map.class).source()).isEqualTo(otherBefore);
        // 断言 f.jdbc().queryForObject("SELECT version FROM mall_product WHERE id=?",Integer.class,target)等于 4。
        assertThat(f.jdbc().queryForObject("SELECT version FROM mall_product WHERE id=?",Integer.class,target)).isEqualTo(4);
        // 断言 json("published-replay","POST",path+"/"+job+"/publish",operator,publication(ready),202)中的 状态等于 "PUBLISHED"。
        assertThat(json("published-replay","POST",path+"/"+job+"/publish",operator,publication(ready),202).path("status").asText()).isEqualTo("PUBLISHED");
        // 断言 f.jdbc().queryForObject("SELECT actor_role_code FROM sys_audit_log WHERE action_code='PRODUCT_…等于 "PRODUCT_OPERATOR"。
        assertThat(f.jdbc().queryForObject("SELECT actor_role_code FROM sys_audit_log WHERE action_code='PRODUCT_REPAIR_REQUESTED' AND target_id=?",String.class,job)).isEqualTo("PRODUCT_OPERATOR");
        // 断言 f.jdbc().queryForObject("SELECT actor_role_code FROM sys_audit_log WHERE action_code='PRODUCT_…等于 "PRODUCT_OPERATOR"。
        assertThat(f.jdbc().queryForObject("SELECT actor_role_code FROM sys_audit_log WHERE action_code='PRODUCT_REPAIR_PUBLISH_REQUESTED' AND target_id=?",String.class,job)).isEqualTo("PRODUCT_OPERATOR");
        // 断言 audits(job,"PRODUCT_REPAIR_PUBLICATION_REAUTHORIZED")等于 1。
        assertThat(audits(job,"PRODUCT_REPAIR_PUBLICATION_REAUTHORIZED")).isEqualTo(1);

        // 创建并发信号闩以固定测试交错顺序。
        // 创建原子故障开关。
        var buildEntered=new CountDownLatch(1);var buildRelease=new CountDownLatch(1);var blockBuild=new AtomicBoolean(true);
        // 为指定仓储调用安装故障回调，在真实方法前后控制并发交错。
        doAnswer(inv->{var claim=(ProductRebuildClaim)inv.getArgument(0);if(claim.job().requestedBy()==f.operatorUserId()&&blockBuild.compareAndSet(true,false)){
                // 将同步或资源故障转为明确的测试失败。
                // 释放对应信号闩，让等待线程继续处理。
                // 按 (!buildRelease.await(10,TimeUnit.SECONDS) 条件决定是否处理当前请求或退出等待。
                buildEntered.countDown();if(!buildRelease.await(10,TimeUnit.SECONDS))throw new IllegalStateException("Synthetic build barrier expired.");}
            // 返回inv.callRealMethod();}).when(f.rebuildExecutor()).execute(any())，供场景后续操作或断言复用。
            // 返回inv.callRealMethod()，供场景后续操作或断言复用。
            // 把故障回调绑定到指定的监视方法。
            return inv.callRealMethod();}).when(f.rebuildExecutor()).execute(any());
        // 保存 revoked，供后续测试步骤使用。
        String revoked;
        // 进入需要故障恢复或异常断言保护的测试步骤。
        try{
            // 场景 revocation-preview：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
            var next=command(json("revocation-preview","GET",path+"/preview",operator,null,200));
            // 场景 revocation-request：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
            revoked=json("revocation-request","POST",path,operator,next,202).path("id").asText();
            // 断言 buildEntered.await(10,TimeUnit.SECONDS)为真。
            // 启用或禁用数据库中的运营角色，验证当前角色状态立即影响请求。
            // 释放对应信号闩，让等待线程继续处理。
            assertThat(buildEntered.await(10,TimeUnit.SECONDS)).isTrue();setOperatorRole(false);buildRelease.countDown();
            // 在指定超时内等待并发屏障或业务条件成立。
            // 保存 当前测试记录标识、revoked，供后续测试步骤使用。
            String id=revoked;f.await("operator reservation revoked",()->"FAILED".equals(f.status(id)));
            // 断言 f.jdbc().queryForObject("SELECT embedding_call_count FROM ops_product_index_rebuild WHERE id=?…为零。
            assertThat(f.jdbc().queryForObject("SELECT embedding_call_count FROM ops_product_index_rebuild WHERE id=?",Integer.class,revoked)).isZero();
            // 断言 f.embeddings().get()-models等于 1。
            assertThat(f.embeddings().get()-models).isEqualTo(1);
        // 无论断言是否成功，都释放阻塞线程。
        // 启用或禁用数据库中的运营角色，验证当前角色状态立即影响请求。
        // 恢复指定监视方法的真实实现。
        }finally{buildRelease.countDown();setOperatorRole(true);doCallRealMethod().when(f.rebuildExecutor()).execute(any());}
        // 场景 cancel-preview：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var cancelCommand=command(json("cancel-preview","GET",path+"/preview",operator,null,200));
        // 场景 cancel-request：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
        String cancelled=json("cancel-request","POST",path,operator,cancelCommand,202).path("id").asText();
        // 在指定超时内等待并发屏障或业务条件成立。
        f.await("operator cancel ready",()->"READY".equals(f.status(cancelled)));
        // 场景 cancel：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        call("cancel","POST",path+"/"+cancelled+"/cancel",operator,Map.of("confirmed",true),200);
        // 场景 cancel-replay：重复提交以检验幂等重放或冲突处理，预期 200（成功响应）。
        call("cancel-replay","POST",path+"/"+cancelled+"/cancel",operator,Map.of("confirmed",true),200);
        // 断言 audits(cancelled,"PRODUCT_REPAIR_CANCELLED")等于 1。
        // 核对读别名实际指向预期代际。
        assertThat(audits(cancelled,"PRODUCT_REPAIR_CANCELLED")).isEqualTo(1);f.aliasIs(published);

        // 场景 tombstone-preview：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        // 生成指定商品的索引修复接口基础路径。
        String tombBase=base(draft);var tombCommand=command(json("tombstone-preview","GET",tombBase+"/preview",operator,null,200));
        // 场景 tombstone-request：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
        String tomb=json("tombstone-request","POST",tombBase,operator,tombCommand,202).path("id").asText();
        // 在指定超时内等待并发屏障或业务条件成立。
        f.await("operator tombstone ready",()->"READY".equals(f.status(tomb)));
        // 场景 tombstone-ready：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var tombReady=json("tombstone-ready","GET",tombBase+"/"+tomb,operator,null,200);
        // 场景 tombstone-publish：发送该步骤的真实业务请求并保留响应供后续核对，预期 202（异步任务受理）。
        call("tombstone-publish","POST",tombBase+"/"+tomb+"/publish",operator,publication(tombReady),202);
        // 在指定超时内等待并发屏障或业务条件成立。
        f.await("operator tombstone published",()->"PUBLISHED".equals(f.status(tomb)));
        // 断言 当前活跃索引代际等于 12。
        // 计算当前配置项对应的接口路径。
        // 核对读别名实际指向预期代际。
        int active=tombReady.path("targetGeneration").asInt();assertThat(active).isEqualTo(12);f.aliasIs(active);
        // 断言 f.embeddings().get()-models等于 2。
        assertThat(f.embeddings().get()-models).isEqualTo(2);
        // 断言 状态 字段值等于 "OFF_SALE"。
        assertThat(f.es().get(r->r.index(f.ns()+active).id(draft),Map.class).source().get("status")).isEqualTo("OFF_SALE");
        // 断言 分页返回结果中的 结果列表等于 1。
        // 场景 history-page：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var page=json("history-page","GET",path+"?limit=1",operator,null,200);assertThat(page.path("items").size()).isEqualTo(1);
        // 选取cursor作为断言对象，后续检查其值、状态或可见性。
        // 计算当前配置项对应的接口路径。
        String cursor=page.path("nextCursor").asText();assertThat(cursor).isNotBlank();
        // 场景 history-cursor：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var history=json("history-cursor","GET",path+"?limit=20&cursor="+cursor,operator,null,200);
        // 断言 列表中的当前业务记录中的 operation等于 "PRODUCT_REPAIR"。
        // 断言 列表中的当前业务记录中的 待修复商品标识等于 target。
        for(var item:history.path("items")){assertThat(item.path("operation").asText()).isEqualTo("PRODUCT_REPAIR");assertThat(item.path("repairProductId").asText()).isEqualTo(target);}
        // 场景 scoped-repair-openapi：发送该步骤的真实业务请求并保留响应供后续核对，预期 200（成功响应）。
        var api=f.mapper().readTree(f.call("scoped-repair-openapi","GET","/v3/api-docs/admin",null,null,null,200).body());
        // 断言 api中的 components、schemas、ProductScopedIndexRepairRequest、properties等于 6。
        assertThat(api.path("components").path("schemas").path("ProductScopedIndexRepairRequest").path("properties").size()).isEqualTo(6);
        // 断言 api中的 components、schemas、ProductScopedIndexRepairRequest、additionalProperties为假。
        assertThat(api.path("components").path("schemas").path("ProductScopedIndexRepairRequest").path("additionalProperties").asBoolean(true)).isFalse();
        // 断言 removals()等于 removalBefore。
        // 断言 f.budget().snapshot().embeddingUsed()等于 f.embeddings(。
        assertThat(removals()).isEqualTo(removalBefore);assertThat(f.budget().snapshot().embeddingUsed()).isEqualTo(f.embeddings().get());
        // 记录operatorRepairTasks、successfulRepairPublications、cancelledRepairs、revokedBeforeReservation，供最终验收证据核对。
        facts.putAll(Map.of("operatorRepairTasks",4,"successfulRepairPublications",2,"cancelledRepairs",1,"revokedBeforeReservation",1,
                // 设置extraEmbeddingHttpCalls、extraRemovalPortCalls、manualWorkerCalls、unchangedTargetBusinessVersion、活跃索引代际等结构化参数或证据字段。
                "extraEmbeddingHttpCalls",2,"extraRemovalPortCalls",0,"manualWorkerCalls",0,"unchangedTargetBusinessVersion",4,"activeGeneration",active,"originalAdminPhaseEmbeddingCalls",models));
        // 记录fixtures，供最终验收证据核对。
        facts.put("fixtures",List.of("same-version target corruption, non-target source retained","request audit trigger rollback and concurrent HTTP",
                // 补充当前合成请求、断言或证据的文本参数。
                "scheduler executor barriers before reservation and before publication permission check","operator role revoke/restore and administrator explicit repair reauthorization",
                // 补充当前合成请求、断言或证据的文本参数。
                "operator maintenance grant removed after older phases; actual legacy namespace/current model fixture"));
        // 仅在前面的业务断言全部通过后，将场景标记为完成。
        completed=true;
    }
    // 启用或禁用数据库中的运营角色，验证当前角色状态立即影响请求。
    // 参数 enabled：是否启用当前数据库角色或操作能力。
    void setOperatorRole(boolean enabled){f.jdbc().update("UPDATE sys_role SET status=? WHERE role_code='PRODUCT_OPERATOR'",enabled?"ACTIVE":"DISABLED");}
    // 统计索引重建任务数量，验证拒绝或幂等请求未多建任务。
    int countTasks(){return f.jdbc().queryForObject("SELECT COUNT(*) FROM ops_product_index_rebuild",Integer.class);}
    // 统计目标业务对应的审计行，检查幂等性与事务原子性。
    // 参数 job：索引任务标识或任务记录；action：需要触发并核对错误的业务调用。
    int audits(String job,String action){return f.jdbc().queryForObject("SELECT COUNT(*) FROM sys_audit_log WHERE target_id=? AND action_code=?",Integer.class,job,action);}
    // 从监视端口调用记录统计实际物理删除次数。
    long removals(){return mockingDetails(f.cleanupRemoval()).getInvocations().stream().filter(i->i.getMethod().getName().equals("remove")).count();}
    // 根据预览构造操作命令，绑定请求标识、代际、契约和显式确认。
    // 参数 preview：含契约、代际或指纹的操作预览。
    Map<String,Object> command(JsonNode preview){return Map.of("requestId",UUID.randomUUID().toString(),"expectedActiveGeneration",preview.path("activeGeneration").asInt(),
            // 设置预期索引契约指纹、商品处理上限、向量调用上限、显式操作确认等结构化参数或证据字段。
            "expectedContractFingerprint",preview.path("contractFingerprint").asText(),"maxProducts",4,"maxEmbeddingCalls",1,"confirmation","REPAIR");}
    // 构造发布请求，绑定任务预览中的代际与契约信息。
    // 参数 ready：本场景传入的 JsonNode 类型参数。
    // 创建保留插入顺序的验收事实映射。
    // 记录当前业务事实。
    // 返回本次实际结果，供调用方继续处理和校验。
    Map<String,Object> publication(JsonNode ready){var result=new LinkedHashMap<>(f.publication(ready));result.put("confirmation","PUBLISH_REPAIR");return result;}
    // 按给定名称、身份和预期状态发送请求，并检查响应，保留可核对的验收结果。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    java.net.http.HttpResponse<String> call(String name,String method,String path,String token,Object body,int status)throws Exception{
        // 场景 scoped-repair-：发送该步骤的真实业务请求并保留响应供后续核对。
        var result=f.call("scoped-repair-"+name,method,path,token,null,body,status);
        // 按 (status<300) 条件决定是否处理当前请求或退出等待。
        if(status<300)assertThat(result.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
        // 检查响应中不泄露合成口令、数据库地址或内部敏感字段。
        // 返回本次实际结果，供调用方继续处理和校验。
        assertThat(result.body()).doesNotContain("leaseOwner","leaseToken","requestHash","namespace","jdbc:");return result;
    }
    // 发送业务请求并解析统一响应中的 JSON 数据。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    JsonNode json(String name,String method,String path,String token,Object body,int status)throws Exception{return f.data(call(name,method,path,token,body,status));}
}
