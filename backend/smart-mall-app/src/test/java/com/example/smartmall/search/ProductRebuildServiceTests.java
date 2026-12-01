// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入本目录共享的重建任务夹具。
import static com.example.smartmall.search.ProductRebuildFixtures.*;
// 引入流式断言工具，核对结果字段及异常。
import static org.assertj.core.api.Assertions.*;
// 引入Mockito 的参数匹配器，精确控制桩与调用校验。
import static org.mockito.ArgumentMatchers.*;
// 引入Mockito 桩配置、交互次数和顺序验证。
import static org.mockito.Mockito.*;
// 引入当前 MySQL 商品投影和扫描入口。
import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
// 引入模型维度和成本上限契约。
import com.example.smartmall.embedding.application.EmbeddingContractDescriptor;
// 引入检索、索引任务与修复的应用服务。
import com.example.smartmall.search.application.*;
// 引入检索命中、索引契约、任务和持久化端口。
import com.example.smartmall.search.domain.*;
// 引入ES 适配器与后台执行配置。
import com.example.smartmall.search.infrastructure.*;
// 引入统一业务异常与错误码。
import com.example.smartmall.shared.error.*;
// 引入当前身份与授权类型。
import com.example.smartmall.shared.security.*;
// 引入审计或遥测的安全追踪 ID 生成器。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入测试集合、可选值与 UUID 工具。
import java.util.*;
// 引入用于模拟请求中途身份切换的原子用户 ID。
import java.util.concurrent.atomic.AtomicLong;
// 引入跨回调保存观测值、任务或可推进时间的原子容器。
import java.util.concurrent.atomic.AtomicReference;
// 引入JUnit 测试注解与断言。
import org.junit.jupiter.api.*;
// 引入 DataAccessResourceFailureException，模拟或核对失败分支的异常语义。
import org.springframework.dao.DataAccessResourceFailureException;

// 校验重建和单商品修复的准入、幂等、预算、发布、历史事务及前后授权复核。
class ProductRebuildServiceTests {
    // 把 repo 设为 Mockito 替身，独立控制重建任务、代际路由、预算与审计持久化端口的返回、故障和调用次数。
    final ProductRebuildRepository repo=mock(ProductRebuildRepository.class);
    // 把 catalog 设为 Mockito 替身，独立控制当前 MySQL 商品投影和扫描入口的返回、故障和调用次数。
    final CatalogProductIndexQueryService catalog=mock(CatalogProductIndexQueryService.class);
    // 把 routes 设为 Mockito 替身，独立控制持久化索引代际路由的返回、故障和调用次数。
    final ProductIndexRoutingService routes=mock(ProductIndexRoutingService.class);
    // 把 indexes 设为 Mockito 替身，独立控制商品物理索引准备和读别名管理的返回、故障和调用次数。
    final ProductSearchIndexProvisioner indexes=mock(ProductSearchIndexProvisioner.class);
    // 把 model 设为 Mockito 替身，独立控制模型维度和成本上限契约的返回、故障和调用次数。
    final EmbeddingContractDescriptor model=mock(EmbeddingContractDescriptor.class);
    // 把 principal 设为 Mockito 替身，独立控制当前登录身份提供器的返回、故障和调用次数。
    final CurrentPrincipalProvider principal=mock(CurrentPrincipalProvider.class);
    // 构造 configured：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
    final ProductSearchIndexContract configured=new ProductSearchIndexContract(NS,1,2);
    // 构造 saved：跨回调保存观测值、任务或可推进时间的原子容器，数据由本用例固定。
    final AtomicReference<ProductRebuildJob> saved=new AtomicReference<>();
    // 声明 service，由用例初始化为全量重建及商品范围修复管理服务。
    ProductRebuildService service;
    // 用传入开关或超时组装被测服务，使每个用例能独立控制执行边界。
    ProductRebuildService service(boolean enabled){
        // 返回构造全量重建及商品范围修复管理服务得到的测试数据或业务结果。
        return new ProductRebuildService(repo,catalog,routes,indexes,new ProductSearchIndexProperties(1,2,"ik_smart"),model,new ProductRebuildProperties(enabled,2,1000,0,1000,Duration.ofSeconds(30)),principal,new TraceIdGenerator(),Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));}
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    @BeforeEach void setup(){
        // 按本用例的启用开关创建独立被测重建服务，其他依赖保持受控。
        service=service(true);
        // 预设读取当前身份或配置快照返回 Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage")))，使本例进入指定业务状态。
        when(principal.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(true);
        // 预设读取部署索引契约返回 configured，使本例进入指定业务状态。
        when(indexes.configuredContract()).thenReturn(configured);
        // 预设读取当前持久化代际路由返回 new ProductIndexRoute(1,2,null,null,0)，使本例进入指定业务状态。
        when(routes.resolve(configured)).thenReturn(new ProductIndexRoute(1,2,null,null,0));
        // 预设读取当前模型维度、指纹及重试成本契约返回 new EmbeddingContractDescriptor.Contract(HASH,2,3,true)，使本例进入指定业务状态。
        when(model.describe("ik_smart")).thenReturn(new EmbeddingContractDescriptor.Contract(HASH,2,3,true));
        // 预设统计目录投影与可搜索商品数量返回 new CatalogProductIndexQueryService.ProjectionCounts(2,1)，使本例进入指定业务状态。
        when(catalog.projectionCounts()).thenReturn(new CatalogProductIndexQueryService.ProjectionCounts(2,1));
        // 预设锁定重建命名空间路由状态返回 new ProductRebuildRepository.State(1,1,2,null)，使本例进入指定业务状态。
        when(repo.lockState(anyString(),anyInt(),anyInt(),any())).thenReturn(new ProductRebuildRepository.State(1,1,2,null));
        // 拦截按发起者与请求 UUID 查重，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.findRequest(anyLong(),any())).thenAnswer(i->Optional.ofNullable(saved.get()));
        // 拦截保存新任务及确认预算，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.insert(anyLong(),anyString(),anyString(),anyLong(),any(),anyString(),anyInt(),anyInt(),anyString(),any())).thenAnswer(i->{
            // 保存 c：调用 (ProductRebuildCommand)i.getArgument(4)。
            var c=(ProductRebuildCommand)i.getArgument(4);
            // 构造 j：重建来源/目标代际、预算、检查点、状态、租约与修复来源，数据由本用例固定。
            var j=new ProductRebuildJob(i.getArgument(0),i.getArgument(1),NS,7,i.getArgument(5),1,i.getArgument(6),2,HASH,c.maxProducts(),c.maxEmbeddingCalls(),0,0,0,"PENDING",null,null,null,null,NOW,null,null);
            // 修改测试状态 saved.set(j);，准备下一条断言所需的投影或观测条件。
            saved.set(j);
            // 返回 j，供调用者核对本例的状态或枚举结果。
            return j;});
    }
    // 运行给定动作并同时核对 ApiException 类型和约定业务错误码。
    void code(Runnable call,ErrorCode code){
        // 断言执行传入的测试动作会抛出异常 ApiException。
        assertThatThrownBy(call::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code));}
    // 预览给出每商品最坏尝试数和总预留上限，不创建任务或调用模型生成向量。
    @Test void previewExplainsWorstCaseReservationWithoutQueueOrModelCalls(){
        // 执行生成不触发执行的确认预览并保存p，后续核对真实返回字段与当前场景预期。
        var p=service.preview();
        // 断言每商品最坏模型尝试数（p.maximumAttemptsPerProduct()）：等于 3。
        assertThat(p.maximumAttemptsPerProduct()).isEqualTo(3);
        // 断言最坏模型调用预留上限（p.maximumCallReservation()）：等于 3。
        assertThat(p.maximumCallReservation()).isEqualTo(3);
        // 断言数据库活跃代际（p.activeGeneration()）：等于 1。
        assertThat(p.activeGeneration()).isEqualTo(1);
        // 确认没有发生保存新任务及确认预算。
        verify(repo,never()).insert(anyLong(),anyString(),anyString(),anyLong(),any(),anyString(),anyInt(),anyInt(),anyString(),any());}
    // 首次请求绑定唯一目标代并写审计；执行开关关闭后相同幂等请求仍可重放。
    @Test void requestBindsOneGenerationAndAuditThenReplaysEvenWhenDisabled(){
        // 执行提交已明确确认的任务并保存first，后续核对真实返回字段与当前场景预期。
        var first=service.request(command());
        // 保存 replay：用传入开关或超时组装被测服务，使每个用例能独立控制执行边界。
        var replay=service(false).request(command());
        // 断言replay：等于 first。
        assertThat(replay).isEqualTo(first);
        // 确认发生绑定新任务与构建代际，调用次数为 1。
        verify(repo,times(1)).bind(NS,Long.parseLong(first.id()),2,NOW);
        // 确认发生写入任务审计，调用次数为 1。
        verify(repo,times(1)).audit(eq(7L),anyString(),eq(Long.parseLong(first.id())),eq("PRODUCT_REBUILD_REQUESTED"),anyString());
        // 确认发生读取当前模型维度、指纹及重试成本契约，调用次数为 1。
        verify(model,times(1)).describe("ik_smart");}
    // 同一请求 UUID 不能改变已经确认的商品或模型预算。
    @Test void sameRequestKeyCannotChangeItsConfirmedLimits(){
        // 触发提交已明确确认的任务，随后用真实返回值或依赖交互核对本用例规则。
        service.request(command());
        // 保存 c：生成带精确确认文案的合法命令，绑定请求 UUID、代际及预算或清理 UUID。
        var c=command();
        // 执行提交已明确确认的任务并核对状态冲突（ErrorCode.STATE_CONFLICT）。
        code(()->service.request(new ProductRebuildCommand(c.requestId(),1,HASH,9,12,"REBUILD")),ErrorCode.STATE_CONFLICT);
        // 确认发生绑定新任务与构建代际，调用次数为 1。
        verify(repo,times(1)).bind(anyString(),anyLong(),anyInt(),any());}
    // 令牌中的管理员角色不能替代数据库当前授权。
    @Test void signedRoleClaimsDoNotReplaceCurrentDatabasePermission(){
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 执行提交已明确确认的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.request(command()),ErrorCode.ACCESS_DENIED);
        // 确认没有发生锁定重建命名空间路由状态。
        verify(repo,never()).lockState(anyString(),anyInt(),anyInt(),any());}
    // 未登录或授权依赖不可用时在创建重建任务前拒绝。
    @Test void unauthenticatedAndUnavailableAuthorizationFailBeforeAdmission(){
        // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
        when(principal.current()).thenReturn(Optional.empty());
        // 执行生成不触发执行的确认预览并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.preview(),ErrorCode.UNAUTHORIZED);
        // 预设读取当前身份或配置快照返回 Optional.of(new CurrentPrincipal(7,Set.of(),Set.of()))，使本例进入指定业务状态。
        when(principal.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of(),Set.of())));
        // 预设查询数据库当前维护/管理权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(repo.mayManage(7)).thenThrow(new DataAccessResourceFailureException("synthetic"));
        // 执行提交已明确确认的任务并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.request(command()),ErrorCode.DEPENDENCY_UNAVAILABLE);}
    // 旧代际确认或已有活动任务时不再分配新的重建代。
    @Test void staleGenerationAndConcurrentActiveJobDoNotAllocate(){
        // 预设锁定重建命名空间路由状态返回 new ProductRebuildRepository.State(2,2,2,null)，使本例进入指定业务状态。
        when(repo.lockState(anyString(),anyInt(),anyInt(),any())).thenReturn(new ProductRebuildRepository.State(2,2,2,null));
        // 执行提交已明确确认的任务并核对状态冲突（ErrorCode.STATE_CONFLICT）。
        code(()->service.request(command()),ErrorCode.STATE_CONFLICT);
        // 预设锁定重建命名空间路由状态返回 new ProductRebuildRepository.State(1,2,2,99L)，使本例进入指定业务状态。
        when(repo.lockState(anyString(),anyInt(),anyInt(),any())).thenReturn(new ProductRebuildRepository.State(1,2,2,99L));
        // 执行提交已明确确认的任务并核对状态冲突（ErrorCode.STATE_CONFLICT）。
        code(()->service.request(command()),ErrorCode.STATE_CONFLICT);
        // 断言saved.get()：为空。
        assertThat(saved.get()).isNull();}
    // 按最坏重试数计算的上限必须同时符合用户确认的模型和商品预算。
    @Test void conservativeUpperBoundMustFitExplicitCallAndProductCaps(){
        // 保存 c：生成带精确确认文案的合法命令，绑定请求 UUID、代际及预算或清理 UUID。
        var c=command();
        // 执行提交已明确确认的任务并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.request(new ProductRebuildCommand(c.requestId(),1,HASH,10,2,"REBUILD")),ErrorCode.VALIDATION_FAILED);
        // 预设统计目录投影与可搜索商品数量返回 new CatalogProductIndexQueryService.ProjectionCounts(11,1)，使本例进入指定业务状态。
        when(catalog.projectionCounts()).thenReturn(new CatalogProductIndexQueryService.ProjectionCounts(11,1));
        // 执行提交已明确确认的任务并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.request(command()),ErrorCode.VALIDATION_FAILED);
        // 断言saved.get()：为空。
        assertThat(saved.get()).isNull();}
    // 部署模型契约变化后旧预览确认失效，不静默创建任务。
    @Test void deploymentContractChangeDoesNotSilentlyAdmitOldPreview(){
        // 预设读取当前模型维度、指纹及重试成本契约返回 new EmbeddingContractDescriptor.Contract("c".repeat(64),2,3,true)，使本例进入指定业务状态。
        when(model.describe("ik_smart")).thenReturn(new EmbeddingContractDescriptor.Contract("c".repeat(64),2,3,true));
        // 执行提交已明确确认的任务并核对状态冲突（ErrorCode.STATE_CONFLICT）。
        code(()->service.request(command()),ErrorCode.STATE_CONFLICT);
        // 断言saved.get()：为空。
        assertThat(saved.get()).isNull();}
    // 取消操作天然幂等且审计只写一次，已进入发布阶段不能取消。
    @Test void cancellationIsNaturalIdempotentAndCannotCancelPublishing(){
        // 保存 initial：按处理数量、预算和游标生成 BUILDING 重建任务，便于构造边界状态。
        var initial=job(0,3,0,10,12);
        // 预设读取当前命名空间内的任务返回 Optional.of(initial)，使本例进入指定业务状态。
        when(repo.find(10,NS)).thenReturn(Optional.of(initial));
        // 拦截原子终止任务并释放构建绑定，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.terminate(eq(NS),eq(10L),eq(ProductRebuildFailure.CANCELLED_BY_ADMIN),eq("CANCELLED"),any())).thenAnswer(i->{
            // 预设读取当前命名空间内的任务返回 Optional.of(status(initial,"CANCELLED","CANCELLED_BY_ADMIN"))，使本例进入指定业务状态。
            when(repo.find(10,NS)).thenReturn(Optional.of(status(initial,"CANCELLED","CANCELLED_BY_ADMIN")));
            // 返回 true，作为当前模拟操作是否成功的结果。
            return true;});
        // 断言任务或商品状态（service.cancel(10).status()）：等于 "CANCELLED"。
        assertThat(service.cancel(10).status()).isEqualTo("CANCELLED");
        // 断言任务或商品状态（service.cancel(10).status()）：等于 "CANCELLED"。
        assertThat(service.cancel(10).status()).isEqualTo("CANCELLED");
        // 确认发生写入任务审计，调用次数为 1。
        verify(repo,times(1)).audit(eq(7L),anyString(),eq(10L),eq("PRODUCT_REBUILD_CANCELLED"),anyString());
        // 预设读取当前命名空间内的任务返回 Optional.of(new ProductRebuildJob(11,"PR-11",NS,7,"b".repeat(64),1,2,2,HASH,10,12,0,0,0,"PUBLISHING",null,null,null,null,NOW,NOW,null))，使本例进入指定业务状态。
        when(repo.find(11,NS)).thenReturn(Optional.of(new ProductRebuildJob(11,"PR-11",NS,7,"b".repeat(64),1,2,2,HASH,10,12,0,0,0,"PUBLISHING",null,null,null,null,NOW,NOW,null)));
        // 执行取消尚未不可逆执行的任务并核对状态冲突（ErrorCode.STATE_CONFLICT）。
        code(()->service.cancel(11),ErrorCode.STATE_CONFLICT);}
    // 外部重建视图只暴露固定安全错误码，不包含租约、请求哈希、命名空间或上游错误。
    @Test void viewNeverExposesLeaseRequestHashOrRawError()throws Exception{
        // 保存 value：读取任务或商品状态。
        var value=ProductRebuildService.view(status(job(0,3,0,10,12),"FAILED","UPSTREAM_PRIVATE_DETAIL"));
        // 断言业务错误码（value.errorCode()）：等于 "REBUILD_FAILED"。
        assertThat(value.errorCode()).isEqualTo("REBUILD_FAILED");
        // 构造 json：测试 JSON 编解码器，数据由本用例固定。
        var json=new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules().writeValueAsString(value);
        // 断言json：不包含 "leaseOwner", "leaseToken", "requestHash", "UPSTREAM_PRIVATE_DETAIL", "namespace"。
        assertThat(json).doesNotContain("leaseOwner","leaseToken","requestHash","UPSTREAM_PRIVATE_DETAIL","namespace");}
    // 重建命令要求精确大写确认和正数有界预算。
    @Test void commandRequiresExactConfirmationAndFinitePositiveCaps(){
        // 保存 c：生成带精确确认文案的合法命令，绑定请求 UUID、代际及预算或清理 UUID。
        var c=command();
        // 断言构造绑定幂等 UUID、预期代际、契约指纹与预算的 REBUILD 确认会抛出异常 IllegalArgumentException。
        assertThatThrownBy(()->new ProductRebuildCommand(c.requestId(),1,HASH,0,12,"REBUILD")).isInstanceOf(IllegalArgumentException.class);
        // 断言构造绑定幂等 UUID、预期代际、契约指纹与预算的 REBUILD 确认会抛出异常 IllegalArgumentException。
        assertThatThrownBy(()->new ProductRebuildCommand(c.requestId(),1,HASH,10,12,"rebuild")).isInstanceOf(IllegalArgumentException.class);}
    // 准备给定发布状态、完整条目数及绑定路由，供发布准入或恢复用例复用。
    void publicationFixture(String state){
        // 保存 j：复制任务的身份、预算和修复来源，仅替换指定状态与错误。
        var j=status(job(2,3,2,10,12),state,null);
        // 预设读取当前命名空间内的任务返回 Optional.of(j)，使本例进入指定业务状态。
        when(repo.find(10,NS)).thenReturn(Optional.of(j));
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->repo.find(10,NS)).when(repo).lockJob(10,NS);
        // 预设锁定重建命名空间路由状态返回 new ProductRebuildRepository.State(1,2,2,10L)，使本例进入指定业务状态。
        when(repo.lockState(anyString(),anyInt(),anyInt(),any())).thenReturn(new ProductRebuildRepository.State(1,2,2,10L));
        // 预设统计构建核验清单条目数返回 2L，使本例进入指定业务状态。
        when(repo.itemCount(10)).thenReturn(2L);}
    // 生成源代到目标代的精确 PUBLISH 确认，不与重建确认混用。
    ProductRebuildPublishCommand publication(){
        // 返回构造源/目标代际与契约指纹的 PUBLISH 确认得到的测试数据或业务结果。
        return new ProductRebuildPublishCommand(1,2,HASH,"PUBLISH");}
    // READY 发布申请持久化为 PUBLISHING，重复申请不重复授权和写审计。
    @Test void readyPublicationIsDurableAndNaturallyIdempotent(){
        // 复用测试准备步骤：准备给定发布状态、完整条目数及绑定路由，供发布准入或恢复用例复用。
        publicationFixture("READY");
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取当前命名空间内的任务返回 Optional.of(status(job(2,3,2,10,12),"PUBLISHING",null))，使本例进入指定业务状态。
            when(repo.find(10,NS)).thenReturn(Optional.of(status(job(2,3,2,10,12),"PUBLISHING",null)));
            // 预设读取已保存发布授权者返回 7L，使本例进入指定业务状态。
            when(repo.publisher(10)).thenReturn(7L);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).beginPublication(10,7,NOW);
        // 断言任务或商品状态（service.requestPublication(10,publication()).status()）：等于 "PUBLISHING"。
        assertThat(service.requestPublication(10,publication()).status()).isEqualTo("PUBLISHING");
        // 断言任务或商品状态（service.requestPublication(10,publication()).status()）：等于 "PUBLISHING"。
        assertThat(service.requestPublication(10,publication()).status()).isEqualTo("PUBLISHING");
        // 确认发生持久化发布授权并进入 PUBLISHING，调用次数为 1。
        verify(repo,times(1)).beginPublication(10,7,NOW);
        // 确认发生写入任务审计，调用次数为 1。
        verify(repo,times(1)).audit(eq(7L),anyString(),eq(10L),eq("PRODUCT_REBUILD_PUBLISH_REQUESTED"),anyString());}
    // 确认代际变化或清单不完整时不能开始发布。
    @Test void changedPublicationConfirmationAndIncompleteManifestCannotBegin(){
        // 复用测试准备步骤：准备给定发布状态、完整条目数及绑定路由，供发布准入或恢复用例复用。
        publicationFixture("READY");
        // 执行申请独立确认的全量发布并核对状态冲突（ErrorCode.STATE_CONFLICT）。
        code(()->service.requestPublication(10,new ProductRebuildPublishCommand(1,3,HASH,"PUBLISH")),ErrorCode.STATE_CONFLICT);
        // 预设统计构建核验清单条目数返回 1L，使本例进入指定业务状态。
        when(repo.itemCount(10)).thenReturn(1L);
        // 执行申请独立确认的全量发布并核对状态冲突（ErrorCode.STATE_CONFLICT）。
        code(()->service.requestPublication(10,publication()),ErrorCode.STATE_CONFLICT);
        // 确认没有发生持久化发布授权并进入 PUBLISHING。
        verify(repo,never()).beginPublication(anyLong(),anyLong(),any());}
    // 已发布请求重放仍要求当前权限，但不依赖当前模型提供方可用。
    @Test void publishedReplayRequiresCurrentPermissionButNoCurrentProvider(){
        // 复用测试准备步骤：准备给定发布状态、完整条目数及绑定路由，供发布准入或恢复用例复用。
        publicationFixture("PUBLISHED");
        // 预设读取当前模型维度、指纹及重试成本契约抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(model.describe(anyString())).thenThrow(new IllegalStateException("Synthetic unavailable"));
        // 断言任务或商品状态（service(false).requestPublication(10,publication()).status()）：等于 "PUBLISHED"。
        assertThat(service(false).requestPublication(10,publication()).status()).isEqualTo("PUBLISHED");
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 执行申请独立确认的全量发布并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestPublication(10,publication()),ErrorCode.ACCESS_DENIED);}
    // 原发布者撤权后当前管理员可以显式重新授权，并记录独立审计。
    @Test void currentAdminCanExplicitlyReauthorizeRevokedPublisher(){
        // 复用测试准备步骤：准备给定发布状态、完整条目数及绑定路由，供发布准入或恢复用例复用。
        publicationFixture("PUBLISHING");
        // 预设读取已保存发布授权者返回 8L，使本例进入指定业务状态。
        when(repo.publisher(10)).thenReturn(8L);
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(8)).thenReturn(false);
        // 触发申请独立确认的全量发布，随后用真实返回值或依赖交互核对本用例规则。
        service.requestPublication(10,publication());
        // 确认发生由当前操作者显式重授发布权限。
        verify(repo).reauthorizePublication(10,7,NOW);
        // 确认发生写入任务审计。
        verify(repo).audit(eq(7L),anyString(),eq(10L),eq("PRODUCT_REBUILD_PUBLICATION_REAUTHORIZED"),anyString());}
    // 发布错误码采用安全白名单，确认文本必须精确匹配。
    @Test void publicationErrorsAreSafeAndConfirmationIsExact(){
        // 断言任务或商品状态的业务错误码（ProductRebuildService.view(status(job(2,3,2,10,12),"PUBLISHING","PUBLISH_ALIAS_CONFLICT")).err…）：等于 "PUBLISH_ALIAS_CONFLICT"。
        assertThat(ProductRebuildService.view(status(job(2,3,2,10,12),"PUBLISHING","PUBLISH_ALIAS_CONFLICT")).errorCode()).isEqualTo("PUBLISH_ALIAS_CONFLICT");
        // 断言构造源/目标代际与契约指纹的 PUBLISH 确认会抛出异常 IllegalArgumentException。
        assertThatThrownBy(()->new ProductRebuildPublishCommand(1,2,HASH,"publish")).isInstanceOf(IllegalArgumentException.class);}

    // 历史限定部署命名空间，多取一条检测是否还有下一页并生成游标。
    @Test void historyIsNamespaceBoundAndReturnsCursorOnlyWhenAnotherRowExists(){
        // 保存 row：按处理数量、预算和游标生成 BUILDING 重建任务，便于构造边界状态。
        var row=job(2,3,2,10,12);
        // 预设读取有界历史分页返回 List.of(row,row)，使本例进入指定业务状态。
        when(repo.list(NS,null,2)).thenReturn(List.of(row,row));
        // 执行读取有界历史分页并保存page，后续核对真实返回字段与当前场景预期。
        var page=service.list(null,1);
        // 断言结果条目（page.items()）：数量为 1。
        assertThat(page.items()).hasSize(1);
        // 断言下一页游标（page.nextCursor()）：等于 "10"。
        assertThat(page.nextCursor()).isEqualTo("10");
        // 确认发生读取有界历史分页。
        verify(repo).list(NS,null,2);
        // 预设读取有界历史分页返回 List.of(row)，使本例进入指定业务状态。
        when(repo.list(NS,10L,2)).thenReturn(List.of(row));
        // 断言下一页游标（service.list(10L,1).nextCursor()）：为空。
        assertThat(service.list(10L,1).nextCursor()).isNull();}
    // 历史参数有界且读取前后复核权限；仓储依赖失败按不可用处理。
    @Test void historyRechecksPermissionAndFailsClosedForInvalidBoundsOrDependency(){
        // 执行读取有界历史分页并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.list(null,51),ErrorCode.VALIDATION_FAILED);
        // 执行读取有界历史分页并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.list(0L,20),ErrorCode.VALIDATION_FAILED);
        // 预设读取有界历史分页抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(repo.list(NS,null,21)).thenThrow(new DataAccessResourceFailureException("Synthetic unavailable"));
        // 执行读取有界历史分页并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.list(null,20),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.list(null,20),ErrorCode.ACCESS_DENIED);}

    // 构造已发布且具有完整处理证明的来源任务，供单商品修复复用。
    ProductRebuildJob publishedSource(){
        // 返回构造重建来源/目标代际、预算、检查点、状态、租约与修复来源得到的测试数据或业务结果。
        return new ProductRebuildJob(5,"PR-5",NS,7,"b".repeat(64),1,1,2,HASH,10,12,2,3,200,"PUBLISHED",null,null,null,null,NOW,NOW,NOW);}
    // 构造单商品修复命令，或给任务绑定目标商品和已发布来源，限定后续权限与成本。
    ProductRepairCommand repair(){
        // 返回构造绑定目标商品、幂等 UUID、代际和有界模型预算的 REPAIR 确认得到的测试数据或业务结果。
        return new ProductRepairCommand(command().requestId(),100,1,HASH,10,3,"REPAIR");}
    // 修复要求已证明的发布来源，数据库即时撤权必须阻断修复预览。
    @Test void repairRejectsUnprovenSourceAndFreshDatabaseRevocation(){
        // 执行提交管理员确认的单商品修复并核对状态冲突（ErrorCode.STATE_CONFLICT）。
        code(()->service.requestRepair(repair()),ErrorCode.STATE_CONFLICT);
        // 断言saved.get()：为空。
        assertThat(saved.get()).isNull();
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 执行生成管理员修复预算预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.previewRepair(100),ErrorCode.ACCESS_DENIED);}
    // 即使全目录都在售，修复只为目标商品计模型预算，下架目标成本为零。
    @Test void repairPreviewBudgetsOnlyTargetEvenWhenWholeCatalogIsSearchable(){
        // 预设读取该代际已发布任务证明返回 Optional.of(publishedSource())，使本例进入指定业务状态。
        when(repo.publishedGeneration(NS,1)).thenReturn(Optional.of(publishedSource()));
        // 预设统计目录投影与可搜索商品数量返回 new CatalogProductIndexQueryService.ProjectionCounts(10,10)，使本例进入指定业务状态。
        when(catalog.projectionCounts()).thenReturn(new CatalogProductIndexQueryService.ProjectionCounts(10,10));
        // 把 product 设为 Mockito 替身，独立控制当前 SQL 商品公开字段、SKU 与属性投影的返回、故障和调用次数。
        var product=mock(com.example.smartmall.catalog.application.CatalogProductIndexView.class);
        // 预设读取对外标识返回 100L，使本例进入指定业务状态。
        when(product.id()).thenReturn(100L);
        // 预设读取业务版本返回 4L，使本例进入指定业务状态。
        when(product.version()).thenReturn(4L);
        // 构造 snapshot：SQL 投影版本及可选公开商品视图，数据由本用例固定。
        var snapshot=new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.of(product));
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(snapshot)，使本例进入指定业务状态。
        when(catalog.snapshot(100)).thenReturn(Optional.of(snapshot));
        // 断言最坏模型调用预留上限（service.previewRepair(100).maximumCallReservation()）：等于 3。
        assertThat(service.previewRepair(100).maximumCallReservation()).isEqualTo(3);
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty()))，使本例进入指定业务状态。
        when(catalog.snapshot(100)).thenReturn(Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty())));
        // 断言最坏模型调用预留上限（service.previewRepair(100).maximumCallReservation()）：为零。
        assertThat(service.previewRepair(100).maximumCallReservation()).isZero();}
    // 同一请求 UUID 不得从全量重建改成单商品修复。
    @Test void sameUuidCannotChangeFromFullToRepairScope(){
        // 触发提交已明确确认的任务，随后用真实返回值或依赖交互核对本用例规则。
        service.request(command());
        // 执行提交管理员确认的单商品修复并核对状态冲突（ErrorCode.STATE_CONFLICT）。
        code(()->service.requestRepair(repair()),ErrorCode.STATE_CONFLICT);
        // 确认没有发生持久绑定修复目标与发布来源。
        verify(repo,never()).configureRepair(anyLong(),anyLong(),anyLong(),any());}

    // 移除全量维护权限，只授予运营商品修复权限，检验范围隔离。
    void operator(){
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);}
    // 准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
    void scopedJob(String state){
        // 复用测试准备步骤：准备给定发布状态、完整条目数及绑定路由，供发布准入或恢复用例复用。
        publicationFixture(state);
        // 预设读取当前命名空间内的任务返回 Optional.of(ProductRebuildFixtures.repair(status(job(2,3,2,10,3),state,null),100))，使本例进入指定业务状态。
        when(repo.find(10,NS)).thenReturn(Optional.of(ProductRebuildFixtures.repair(status(job(2,3,2,10,3),state,null),100)));}
    // 运营修复权限不能访问全量重建或旧管理员入口。
    @Test void operatorAuthorityNeverAdmitsFullRebuildOrLegacyAdministratorActions(){
        // 复用测试准备步骤：移除全量维护权限，只授予运营商品修复权限，检验范围隔离。
        operator();
        // 执行提交已明确确认的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.request(command()),ErrorCode.ACCESS_DENIED);
        // 执行生成不触发执行的确认预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.preview(),ErrorCode.ACCESS_DENIED);
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.list(null,10),ErrorCode.ACCESS_DENIED);
        // 执行调用 service.detail(10),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.detail(10),ErrorCode.ACCESS_DENIED);
        // 执行取消尚未不可逆执行的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.cancel(10),ErrorCode.ACCESS_DENIED);
        // 执行申请独立确认的全量发布并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestPublication(10,publication()),ErrorCode.ACCESS_DENIED);
        // 执行生成管理员修复预算预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.previewRepair(100),ErrorCode.ACCESS_DENIED);
        // 执行提交管理员确认的单商品修复并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestRepair(repair()),ErrorCode.ACCESS_DENIED);
        // 确认没有发生锁定重建命名空间路由状态。
        verify(repo,never()).lockState(anyString(),anyInt(),anyInt(),any());
    }
    // 商品范围预览只计目标预算，并实时检查运营修复权限。
    @Test void scopedPreviewUsesTargetBudgetAndFreshOperatorPermission(){
        // 复用测试准备步骤：移除全量维护权限，只授予运营商品修复权限，检验范围隔离。
        operator();
        // 预设读取该代际已发布任务证明返回 Optional.of(publishedSource())，使本例进入指定业务状态。
        when(repo.publishedGeneration(NS,1)).thenReturn(Optional.of(publishedSource()));
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty()))，使本例进入指定业务状态。
        when(catalog.snapshot(100)).thenReturn(Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty())));
        // 断言最坏模型调用预留上限（service.previewScopedRepair(100).maximumCallReservation()）：为零。
        assertThat(service.previewScopedRepair(100).maximumCallReservation()).isZero();
        // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(false);
        // 执行生成运营商品范围修复预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.previewScopedRepair(100),ErrorCode.ACCESS_DENIED);
    }
    // 商品范围修复保留目标及来源证明，幂等重放不得改变目标或预算。
    @Test void scopedAdmissionKeepsRepairProvenanceAndIdempotentBudget(){
        // 复用测试准备步骤：移除全量维护权限，只授予运营商品修复权限，检验范围隔离。
        operator();
        // 预设读取该代际已发布任务证明返回 Optional.of(publishedSource())，使本例进入指定业务状态。
        when(repo.publishedGeneration(NS,1)).thenReturn(Optional.of(publishedSource()));
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty()))，使本例进入指定业务状态。
        when(catalog.snapshot(100)).thenReturn(Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty())));
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 修改测试状态 saved.set(ProductRebuildFixtures.repair(saved.get(),100));，准备下一条断言所需的投影或观测条件。
            saved.set(ProductRebuildFixtures.repair(saved.get(),100));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).configureRepair(anyLong(),eq(100L),eq(5L),any());
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(anyLong(),eq(NS))).thenAnswer(i->Optional.ofNullable(saved.get()));
        // 执行提交运营者商品范围修复并保存first，后续核对真实返回字段与当前场景预期。
        var first=service.requestScopedRepair(repair());
        // 断言重建或单商品修复类型（first.operation()）：等于 "PRODUCT_REPAIR"。
        assertThat(first.operation()).isEqualTo("PRODUCT_REPAIR");
        // 断言修复目标商品（first.repairProductId()）：等于 "100"。
        assertThat(first.repairProductId()).isEqualTo("100");
        // 断言service(false).requestScopedRepair(repair())：等于 first。
        assertThat(service(false).requestScopedRepair(repair())).isEqualTo(first);
        // 保存 c：构造单商品修复命令，或给任务绑定目标商品和已发布来源，限定后续权限与成本。
        var c=repair();
        // 执行提交运营者商品范围修复并核对状态冲突（ErrorCode.STATE_CONFLICT）。
        code(()->service.requestScopedRepair(new ProductRepairCommand(c.requestId(),101,1,HASH,10,3,"REPAIR")),ErrorCode.STATE_CONFLICT);
        // 确认发生绑定新任务与构建代际，调用次数为 1。
        verify(repo,times(1)).bind(anyString(),anyLong(),anyInt(),any());
    }
    // 商品范围接口把全量任务或其他商品任务视为不存在，不触发任何修改。
    @Test void productScopeHidesFullAndOtherProductJobsBeforeMutation(){
        // 复用测试准备步骤：移除全量维护权限，只授予运营商品修复权限，检验范围隔离。
        operator();
        // 预设读取当前命名空间内的任务返回 Optional.of(job(2,3,2,10,12))，使本例进入指定业务状态。
        when(repo.find(10,NS)).thenReturn(Optional.of(job(2,3,2,10,12)));
        // 执行读取当前商品的修复任务详情并核对资源不存在（ErrorCode.RESOURCE_NOT_FOUND）。
        code(()->service.detailRepair(100,10),ErrorCode.RESOURCE_NOT_FOUND);
        // 执行只取消当前商品的修复任务并核对资源不存在（ErrorCode.RESOURCE_NOT_FOUND）。
        code(()->service.cancelRepair(100,10),ErrorCode.RESOURCE_NOT_FOUND);
        // 执行申请独立确认的当前商品修复发布并核对资源不存在（ErrorCode.RESOURCE_NOT_FOUND）。
        code(()->service.requestRepairPublication(100,10,publication()),ErrorCode.RESOURCE_NOT_FOUND);
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("READY");
        // 执行读取当前商品的修复任务详情并核对资源不存在（ErrorCode.RESOURCE_NOT_FOUND）。
        code(()->service.detailRepair(101,10),ErrorCode.RESOURCE_NOT_FOUND);
        // 执行只取消当前商品的修复任务并核对资源不存在（ErrorCode.RESOURCE_NOT_FOUND）。
        code(()->service.cancelRepair(101,10),ErrorCode.RESOURCE_NOT_FOUND);
        // 执行申请独立确认的当前商品修复发布并核对资源不存在（ErrorCode.RESOURCE_NOT_FOUND）。
        code(()->service.requestRepairPublication(101,10,publication()),ErrorCode.RESOURCE_NOT_FOUND);
        // 确认没有发生原子终止任务并释放构建绑定。
        verify(repo,never()).terminate(anyString(),anyLong(),any(),anyString(),any());
        // 确认没有发生持久化发布授权并进入 PUBLISHING。
        verify(repo,never()).beginPublication(anyLong(),anyLong(),any());
    }
    // 运营者只能发布精确匹配的 READY 修复；有效未决授权可幂等重放。
    @Test void operatorCanPublishOnlyTheExactReadyRepairAndReplaysPendingAuthorization(){
        // 复用测试准备步骤：移除全量维护权限，只授予运营商品修复权限，检验范围隔离。
        operator();
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("READY");
        // 触发申请独立确认的当前商品修复发布，随后用真实返回值或依赖交互核对本用例规则。
        service.requestRepairPublication(100,10,publication());
        // 确认发生持久化发布授权并进入 PUBLISHING。
        verify(repo).beginPublication(10,7,NOW);
        // 确认发生写入任务审计。
        verify(repo).audit(eq(7L),anyString(),eq(10L),eq("PRODUCT_REPAIR_PUBLISH_REQUESTED"),anyString());
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("PUBLISHING");
        // 预设读取已保存发布授权者返回 8L，使本例进入指定业务状态。
        when(repo.publisher(10)).thenReturn(8L);
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(8)).thenReturn(true);
        // 断言任务或商品状态（service(false).requestRepairPublication(100,10,publication()).status()）：等于 "PUBLISHING"。
        assertThat(service(false).requestRepairPublication(100,10,publication()).status()).isEqualTo("PUBLISHING");
        // 确认没有发生由当前操作者显式重授发布权限。
        verify(repo,never()).reauthorizePublication(anyLong(),anyLong(),any());
    }
    // 原修复发布者撤权后另一当前运营者可显式重新授权并写审计。
    @Test void anotherCurrentOperatorCanExplicitlyReauthorizeRevokedRepairPublisher(){
        // 复用测试准备步骤：移除全量维护权限，只授予运营商品修复权限，检验范围隔离。
        operator();
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("PUBLISHING");
        // 预设读取已保存发布授权者返回 8L，使本例进入指定业务状态。
        when(repo.publisher(10)).thenReturn(8L);
        // 触发申请独立确认的当前商品修复发布，随后用真实返回值或依赖交互核对本用例规则。
        service.requestRepairPublication(100,10,publication());
        // 确认发生由当前操作者显式重授发布权限。
        verify(repo).reauthorizePublication(10,7,NOW);
        // 确认发生写入任务审计。
        verify(repo).audit(eq(7L),anyString(),eq(10L),eq("PRODUCT_REPAIR_PUBLICATION_REAUTHORIZED"),anyString());
    }
    // 商品范围已发布重放仍需实时权限，但无需调用当前模型契约提供方。
    @Test void scopedPublishedReplayStillRequiresFreshAuthorityButNoProvider(){
        // 复用测试准备步骤：移除全量维护权限，只授予运营商品修复权限，检验范围隔离。
        operator();
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("PUBLISHED");
        // 预设读取当前模型维度、指纹及重试成本契约抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(model.describe(anyString())).thenThrow(new IllegalStateException("unavailable"));
        // 断言任务或商品状态（service(false).requestRepairPublication(100,10,publication()).status()）：等于 "PUBLISHED"。
        assertThat(service(false).requestRepairPublication(100,10,publication()).status()).isEqualTo("PUBLISHED");
        // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(false);
        // 执行申请独立确认的当前商品修复发布并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestRepairPublication(100,10,publication()),ErrorCode.ACCESS_DENIED);
    }
    // 运营取消仅作用于当前商品的修复任务，重复取消只写一次审计。
    @Test void operatorCancellationIsScopedAndNaturallyIdempotent(){
        // 复用测试准备步骤：移除全量维护权限，只授予运营商品修复权限，检验范围隔离。
        operator();
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("READY");
        // 执行读取当前命名空间内的任务并保存initial，后续核对真实返回字段与当前场景预期。
        var initial=repo.find(10,NS).orElseThrow();
        // 拦截原子终止任务并释放构建绑定，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.terminate(NS,10,ProductRebuildFailure.CANCELLED_BY_OPERATOR,"CANCELLED",NOW)).thenAnswer(i->{
            // 预设读取当前命名空间内的任务返回 Optional.of(status(initial,"CANCELLED","CANCELLED_BY_OPERATOR"))，使本例进入指定业务状态。
            when(repo.find(10,NS)).thenReturn(Optional.of(status(initial,"CANCELLED","CANCELLED_BY_OPERATOR")));
            // 返回 true，作为当前模拟操作是否成功的结果。
            return true;});
        // 断言任务或商品状态（service.cancelRepair(100,10).status()）：等于 "CANCELLED"。
        assertThat(service.cancelRepair(100,10).status()).isEqualTo("CANCELLED");
        // 断言任务或商品状态（service.cancelRepair(100,10).status()）：等于 "CANCELLED"。
        assertThat(service.cancelRepair(100,10).status()).isEqualTo("CANCELLED");
        // 确认发生写入任务审计，调用次数为 1。
        verify(repo,times(1)).audit(eq(7L),anyString(),eq(10L),eq("PRODUCT_REPAIR_CANCELLED"),anyString());
    }
    // 商品修复历史同时绑定商品、游标上限和每次读取时的当前权限。
    @Test void scopedHistoryUsesProductBoundKeysetAndPermissionForEveryRead(){
        // 复用测试准备步骤：移除全量维护权限，只授予运营商品修复权限，检验范围隔离。
        operator();
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("READY");
        // 执行读取当前命名空间内的任务并保存row，后续核对真实返回字段与当前场景预期。
        var row=repo.find(10,NS).orElseThrow();
        // 预设仅读取指定商品的修复历史返回 List.of(row,row)，使本例进入指定业务状态。
        when(repo.listRepairs(NS,100,null,2)).thenReturn(List.of(row,row));
        // 执行仅读取指定商品的修复历史并保存page，后续核对真实返回字段与当前场景预期。
        var page=service.listRepairs(100,null,1);
        // 断言下一页游标（page.nextCursor()）：等于 "10"。
        assertThat(page.nextCursor()).isEqualTo("10");
        // 执行仅读取指定商品的修复历史并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.listRepairs(100,null,21),ErrorCode.VALIDATION_FAILED);
        // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(false);
        // 执行仅读取指定商品的修复历史并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.listRepairs(100,null,1),ErrorCode.ACCESS_DENIED);
    }
    // 当前数据库授权已撤销时，在返回或读取业务数据前拒绝请求；令牌中的角色声明不能替代实时权限。
    @Test void currentDatabaseRevocationStopsPreviewBeforeReturn(){
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 执行生成不触发执行的确认预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.preview(),ErrorCode.ACCESS_DENIED);
        // 确认没有发生统计目录投影与可搜索商品数量。
        verify(catalog,never()).projectionCounts();
    }
    // 在重建预览过程中撤销数据库当前权限，返回前复核必须扣留预览，不能使用读取前的旧授权。
    @Test void previewThenCurrentGrantRevocationWithholdsPreview(){
        // 拦截统计目录投影与可搜索商品数量，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(catalog.projectionCounts()).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 返回构造ProjectionCounts得到的测试数据或业务结果。
            return new CatalogProductIndexQueryService.ProjectionCounts(2,1);});
        // 执行生成不触发执行的确认预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.preview(),ErrorCode.ACCESS_DENIED);
        // 确认发生统计目录投影与可搜索商品数量。
        verify(catalog).projectionCounts();
        // 确认发生查询数据库当前维护/管理权限，调用次数为 2。
        verify(repo,times(2)).mayManage(7);
    }
    // 在重建预览期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回预览。
    @Test void previewThenIdentityChangeWithholdsPreview(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repo.mayManage(anyLong())).thenReturn(true);
        // 拦截统计目录投影与可搜索商品数量，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(catalog.projectionCounts()).thenAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 返回构造ProjectionCounts得到的测试数据或业务结果。
            return new CatalogProductIndexQueryService.ProjectionCounts(2,1);});
        // 执行生成不触发执行的确认预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.preview(),ErrorCode.ACCESS_DENIED);
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的预览。
    @Test void currentAuthorizationDependencyFailureIsUnavailableOnPreview(){
        // 预设查询数据库当前维护/管理权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(repo.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
        // 执行生成不触发执行的确认预览并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.preview(),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认没有发生统计目录投影与可搜索商品数量。
        verify(catalog,never()).projectionCounts();
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    @Test void previewThenAuthorizationDependencyFailureIsUnavailable(){
        // 拦截统计目录投影与可搜索商品数量，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(catalog.projectionCounts()).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repo.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 返回构造ProjectionCounts得到的测试数据或业务结果。
            return new CatalogProductIndexQueryService.ProjectionCounts(2,1);});
        // 执行生成不触发执行的确认预览并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.preview(),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 在重建预览后的权限复核中移除身份，必须报未认证并扣留预览。
    @Test void absentAuthenticationDuringPreviewRecheckStopsPreview(){
        // 拦截统计目录投影与可搜索商品数量，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(catalog.projectionCounts()).thenAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.empty());
            // 返回构造ProjectionCounts得到的测试数据或业务结果。
            return new CatalogProductIndexQueryService.ProjectionCounts(2,1);});
        // 执行生成不触发执行的确认预览并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.preview(),ErrorCode.UNAUTHORIZED);
    }
    // 在重建预览期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回预览。
    @Test void actorIdentityMismatchDuringPreviewStopsReturn(){
        // 拦截统计目录投影与可搜索商品数量，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(catalog.projectionCounts()).thenAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.of(new CurrentPrincipal(8,Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage")))，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.of(new CurrentPrincipal(8,Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));
            // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
            when(repo.mayManage(8)).thenReturn(true);
            // 返回构造ProjectionCounts得到的测试数据或业务结果。
            return new CatalogProductIndexQueryService.ProjectionCounts(2,1);
        });
        // 执行生成不触发执行的确认预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.preview(),ErrorCode.ACCESS_DENIED);
    }
    // 非法历史游标与页数边界先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidHistoryBoundsAreRejectedBeforeAuthorization(){
        // 执行读取有界历史分页并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.list(null,51),ErrorCode.VALIDATION_FAILED);
        // 执行读取有界历史分页并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.list(0L,20),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生查询数据库当前维护/管理权限。
        verify(repo,never()).mayManage(anyLong());
        // 确认没有发生读取有界历史分页。
        verify(repo,never()).list(anyString(),nullable(Long.class),anyInt());
    }
    // 当前数据库授权已撤销时，在返回或读取业务数据前拒绝请求；令牌中的角色声明不能替代实时权限。
    @Test void currentDatabaseRevocationStopsHistoryBeforeReturn(){
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.list(null,20),ErrorCode.ACCESS_DENIED);
        // 确认没有发生读取有界历史分页。
        verify(repo,never()).list(anyString(),nullable(Long.class),anyInt());
    }
    // 在任务历史分页过程中撤销数据库当前权限，返回前复核必须扣留分页结果，不能使用读取前的旧授权。
    @Test void historyThenCurrentGrantRevocationWithholdsPage(){
        // 拦截读取有界历史分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.list(null,20),ErrorCode.ACCESS_DENIED);
        // 确认发生读取有界历史分页。
        verify(repo).list(NS,null,21);
        // 确认发生查询数据库当前维护/管理权限，调用次数为 2。
        verify(repo,times(2)).mayManage(7);
    }
    // 在任务历史分页期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回分页结果。
    @Test void historyThenIdentityChangeWithholdsPage(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repo.mayManage(anyLong())).thenReturn(true);
        // 拦截读取有界历史分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.list(null,20),ErrorCode.ACCESS_DENIED);
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    @Test void historyThenAuthorizationDependencyFailureIsUnavailable(){
        // 拦截读取有界历史分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repo.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行读取有界历史分页并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.list(null,20),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 在任务历史分页后的权限复核中移除身份，必须报未认证并扣留分页结果。
    @Test void absentAuthenticationDuringHistoryRecheckStopsPage(){
        // 拦截读取有界历史分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.empty());
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行读取有界历史分页并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.list(null,20),ErrorCode.UNAUTHORIZED);
    }
    // 在任务历史分页期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回业务结果。
    @Test void actorIdentityMismatchDuringHistoryStopsReturn(){
        // 拦截读取有界历史分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.list(anyString(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.of(new CurrentPrincipal(8,Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage")))，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.of(new CurrentPrincipal(8,Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));
            // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
            when(repo.mayManage(8)).thenReturn(true);
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();
        });
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.list(null,20),ErrorCode.ACCESS_DENIED);
    }
    // 非法详情标识先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidDetailIdIsRejectedBeforeAuthorization(){
        // 执行调用 service.detail(0),ErrorCode.VALIDATION_FAILED);并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.detail(0),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生查询数据库当前维护/管理权限。
        verify(repo,never()).mayManage(anyLong());
        // 确认没有发生读取当前命名空间内的任务。
        verify(repo,never()).find(anyLong(),anyString());
    }
    // 当前数据库授权已撤销时，在返回或读取业务数据前拒绝请求；令牌中的角色声明不能替代实时权限。
    @Test void currentDatabaseRevocationStopsDetailBeforeReturn(){
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 执行调用 service.detail(10),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.detail(10),ErrorCode.ACCESS_DENIED);
        // 确认没有发生读取当前命名空间内的任务。
        verify(repo,never()).find(anyLong(),anyString());
    }
    // 在任务详情过程中撤销数据库当前权限，返回前复核必须扣留任务视图，不能使用读取前的旧授权。
    @Test void detailThenCurrentGrantRevocationWithholdsJob(){
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(10,NS)).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 返回调用 Optional.of(job(2,3,2,10,12))得到的测试数据或业务结果。
            return Optional.of(job(2,3,2,10,12));});
        // 执行调用 service.detail(10),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.detail(10),ErrorCode.ACCESS_DENIED);
        // 确认发生读取当前命名空间内的任务。
        verify(repo).find(10,NS);
        // 确认发生查询数据库当前维护/管理权限，调用次数为 2。
        verify(repo,times(2)).mayManage(7);
    }
    // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
    @Test void missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(10,NS)).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行调用 service.detail(10),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.detail(10),ErrorCode.ACCESS_DENIED);
    }
    // 在任务详情期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回任务视图。
    @Test void detailThenIdentityChangeWithholdsJob(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repo.mayManage(anyLong())).thenReturn(true);
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(10,NS)).thenAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 返回调用 Optional.of(job(2,3,2,10,12))得到的测试数据或业务结果。
            return Optional.of(job(2,3,2,10,12));});
        // 执行调用 service.detail(10),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.detail(10),ErrorCode.ACCESS_DENIED);
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    @Test void detailThenAuthorizationDependencyFailureIsUnavailable(){
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(10,NS)).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repo.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 返回调用 Optional.of(job(2,3,2,10,12))得到的测试数据或业务结果。
            return Optional.of(job(2,3,2,10,12));});
        // 执行调用 service.detail(10),ErrorCode.DEPENDENCY_UNAVAILABLE);并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.detail(10),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 在任务详情后的权限复核中移除身份，必须报未认证并扣留任务视图。
    @Test void absentAuthenticationDuringDetailRecheckStopsJob(){
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(10,NS)).thenAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.empty());
            // 返回调用 Optional.of(job(2,3,2,10,12))得到的测试数据或业务结果。
            return Optional.of(job(2,3,2,10,12));});
        // 执行调用 service.detail(10),ErrorCode.UNAUTHORIZED);并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.detail(10),ErrorCode.UNAUTHORIZED);
    }
    // 非法重建提交先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidRequestIsRejectedBeforeAuthorization(){
        // 执行提交已明确确认的任务并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.request(null),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生查询数据库当前维护/管理权限。
        verify(repo,never()).mayManage(anyLong());
        // 确认没有发生保存新任务及确认预算。
        verify(repo,never()).insert(anyLong(),anyString(),anyString(),anyLong(),any(),anyString(),anyInt(),anyInt(),anyString(),any());
    }
    // 当前数据库授权已撤销时，在任何状态写入前拒绝请求；令牌中的角色声明不能替代实时权限。
    @Test void currentDatabaseRevocationStopsRequestBeforeWrite(){
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 执行提交已明确确认的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.request(command()),ErrorCode.ACCESS_DENIED);
        // 确认没有发生保存新任务及确认预算。
        verify(repo,never()).insert(anyLong(),anyString(),anyString(),anyLong(),any(),anyString(),anyInt(),anyInt(),anyString(),any());
    }
    // 在重建提交过程中撤销数据库当前权限，返回前复核必须扣留任务视图，不能使用读取前的旧授权。
    @Test void requestThenCurrentGrantRevocationWithholdsJob(){
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行提交已明确确认的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.request(command()),ErrorCode.ACCESS_DENIED);
        // 确认发生保存新任务及确认预算。
        verify(repo).insert(anyLong(),anyString(),anyString(),anyLong(),any(),anyString(),anyInt(),anyInt(),anyString(),any());
        // 确认发生绑定新任务与构建代际。
        verify(repo).bind(eq(NS),anyLong(),eq(2),any());
        // 确认发生查询数据库当前维护/管理权限，调用次数为 2。
        verify(repo,times(2)).mayManage(7);
    }
    // 在重建提交过程中撤销数据库当前权限，返回前复核必须扣留任务视图，不能使用读取前的旧授权。
    @Test void requestReplayThenCurrentGrantRevocationWithholdsJob(){
        // 断言任务或商品状态（service.request(command()).status()）：等于 "PENDING"。
        assertThat(service.request(command()).status()).isEqualTo("PENDING");
        // 拦截按发起者与请求 UUID 查重，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.findRequest(anyLong(),any())).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 返回读取响应或构造实时 ES GET 请求得到的测试数据或业务结果。
            return Optional.ofNullable(saved.get());});
        // 执行提交已明确确认的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.request(command()),ErrorCode.ACCESS_DENIED);
        // 确认发生保存新任务及确认预算，调用次数为 1。
        verify(repo,times(1)).insert(anyLong(),anyString(),anyString(),anyLong(),any(),anyString(),anyInt(),anyInt(),anyString(),any());
    }
    // 在重建提交期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回任务视图。
    @Test void requestThenIdentityChangeWithholdsJob(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repo.mayManage(anyLong())).thenReturn(true);
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行提交已明确确认的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.request(command()),ErrorCode.ACCESS_DENIED);
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    @Test void requestThenAuthorizationDependencyFailureIsUnavailable(){
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设查询数据库当前维护/管理权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repo.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行提交已明确确认的任务并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.request(command()),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 在重建提交后的权限复核中移除身份，必须报未认证并扣留任务视图。
    @Test void absentAuthenticationDuringRequestRecheckStopsJob(){
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.empty());
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行提交已明确确认的任务并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.request(command()),ErrorCode.UNAUTHORIZED);
    }
    // 非法取消标识先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidCancelIdIsRejectedBeforeAuthorization(){
        // 执行取消尚未不可逆执行的任务并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.cancel(0),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生查询数据库当前维护/管理权限。
        verify(repo,never()).mayManage(anyLong());
        // 确认没有发生原子终止任务并释放构建绑定。
        verify(repo,never()).terminate(anyString(),anyLong(),any(),anyString(),any());
    }
    // 当前数据库授权已撤销时，在任何状态写入前拒绝请求；令牌中的角色声明不能替代实时权限。
    @Test void currentDatabaseRevocationStopsCancelBeforeWrite(){
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 执行取消尚未不可逆执行的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.cancel(10),ErrorCode.ACCESS_DENIED);
        // 确认没有发生读取当前命名空间内的任务。
        verify(repo,never()).find(anyLong(),anyString());
        // 确认没有发生原子终止任务并释放构建绑定。
        verify(repo,never()).terminate(anyString(),anyLong(),any(),anyString(),any());
    }
    // 在重建取消过程中撤销数据库当前权限，返回前复核必须扣留任务视图，不能使用读取前的旧授权。
    @Test void cancelThenCurrentGrantRevocationWithholdsJob(){
        // 保存 initial：按处理数量、预算和游标生成 BUILDING 重建任务，便于构造边界状态。
        var initial=job(0,3,0,10,12);
        // 预设读取当前命名空间内的任务返回 Optional.of(initial)，使本例进入指定业务状态。
        when(repo.find(10,NS)).thenReturn(Optional.of(initial));
        // 预设原子终止任务并释放构建绑定返回 true，使本例进入指定业务状态。
        when(repo.terminate(eq(NS),eq(10L),eq(ProductRebuildFailure.CANCELLED_BY_ADMIN),eq("CANCELLED"),any())).thenReturn(true);
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行取消尚未不可逆执行的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.cancel(10),ErrorCode.ACCESS_DENIED);
        // 确认发生原子终止任务并释放构建绑定。
        verify(repo).terminate(eq(NS),eq(10L),eq(ProductRebuildFailure.CANCELLED_BY_ADMIN),eq("CANCELLED"),any());
        // 确认发生查询数据库当前维护/管理权限，调用次数为 2。
        verify(repo,times(2)).mayManage(7);
    }
    // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
    @Test void missingCancelThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(10,NS)).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行取消尚未不可逆执行的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.cancel(10),ErrorCode.ACCESS_DENIED);
        // 确认没有发生原子终止任务并释放构建绑定。
        verify(repo,never()).terminate(anyString(),anyLong(),any(),anyString(),any());
    }
    // 在重建取消期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回任务视图。
    @Test void cancelThenIdentityChangeWithholdsJob(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repo.mayManage(anyLong())).thenReturn(true);
        // 预设读取当前命名空间内的任务返回 Optional.of(job(0,3,0,10,12))，使本例进入指定业务状态。
        when(repo.find(10,NS)).thenReturn(Optional.of(job(0,3,0,10,12)));
        // 预设原子终止任务并释放构建绑定返回 true，使本例进入指定业务状态。
        when(repo.terminate(eq(NS),eq(10L),eq(ProductRebuildFailure.CANCELLED_BY_ADMIN),eq("CANCELLED"),any())).thenReturn(true);
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行取消尚未不可逆执行的任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.cancel(10),ErrorCode.ACCESS_DENIED);
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    @Test void cancelThenAuthorizationDependencyFailureIsUnavailable(){
        // 预设读取当前命名空间内的任务返回 Optional.of(job(0,3,0,10,12))，使本例进入指定业务状态。
        when(repo.find(10,NS)).thenReturn(Optional.of(job(0,3,0,10,12)));
        // 预设原子终止任务并释放构建绑定返回 true，使本例进入指定业务状态。
        when(repo.terminate(eq(NS),eq(10L),eq(ProductRebuildFailure.CANCELLED_BY_ADMIN),eq("CANCELLED"),any())).thenReturn(true);
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设查询数据库当前维护/管理权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repo.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行取消尚未不可逆执行的任务并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.cancel(10),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 在重建取消后的权限复核中移除身份，必须报未认证并扣留任务视图。
    @Test void absentAuthenticationDuringCancelRecheckStopsJob(){
        // 预设读取当前命名空间内的任务返回 Optional.of(job(0,3,0,10,12))，使本例进入指定业务状态。
        when(repo.find(10,NS)).thenReturn(Optional.of(job(0,3,0,10,12)));
        // 预设原子终止任务并释放构建绑定返回 true，使本例进入指定业务状态。
        when(repo.terminate(eq(NS),eq(10L),eq(ProductRebuildFailure.CANCELLED_BY_ADMIN),eq("CANCELLED"),any())).thenReturn(true);
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.empty());
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行取消尚未不可逆执行的任务并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.cancel(10),ErrorCode.UNAUTHORIZED);
    }
    // 非法重建发布申请先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidPublicationIsRejectedBeforeAuthorization(){
        // 执行申请独立确认的全量发布并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.requestPublication(0,publication()),ErrorCode.VALIDATION_FAILED);
        // 执行申请独立确认的全量发布并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.requestPublication(10,null),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生查询数据库当前维护/管理权限。
        verify(repo,never()).mayManage(anyLong());
        // 确认没有发生持久化发布授权并进入 PUBLISHING。
        verify(repo,never()).beginPublication(anyLong(),anyLong(),any());
    }
    // 当前数据库授权已撤销时，在任何状态写入前拒绝请求；令牌中的角色声明不能替代实时权限。
    @Test void currentDatabaseRevocationStopsPublicationBeforeWrite(){
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repo.mayManage(7)).thenReturn(false);
        // 执行申请独立确认的全量发布并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestPublication(10,publication()),ErrorCode.ACCESS_DENIED);
        // 确认没有发生读取当前命名空间内的任务。
        verify(repo,never()).find(anyLong(),anyString());
        // 确认没有发生持久化发布授权并进入 PUBLISHING。
        verify(repo,never()).beginPublication(anyLong(),anyLong(),any());
    }
    // 在重建发布申请过程中撤销数据库当前权限，返回前复核必须扣留任务视图，不能使用读取前的旧授权。
    @Test void publicationThenCurrentGrantRevocationWithholdsJob(){
        // 复用测试准备步骤：准备给定发布状态、完整条目数及绑定路由，供发布准入或恢复用例复用。
        publicationFixture("READY");
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行申请独立确认的全量发布并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestPublication(10,publication()),ErrorCode.ACCESS_DENIED);
        // 确认发生持久化发布授权并进入 PUBLISHING。
        verify(repo).beginPublication(10,7,NOW);
        // 确认发生查询数据库当前维护/管理权限，调用次数为 2。
        verify(repo,times(2)).mayManage(7);
    }
    // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
    @Test void missingPublicationThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(10,NS)).thenAnswer(i->{
            // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
            when(repo.mayManage(7)).thenReturn(false);
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行申请独立确认的全量发布并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestPublication(10,publication()),ErrorCode.ACCESS_DENIED);
        // 确认没有发生持久化发布授权并进入 PUBLISHING。
        verify(repo,never()).beginPublication(anyLong(),anyLong(),any());
    }
    // 在重建发布申请期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回任务视图。
    @Test void publicationThenIdentityChangeWithholdsJob(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PLATFORM_ADMIN"),Set.of("maintenance:manage"))));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repo.mayManage(anyLong())).thenReturn(true);
        // 复用测试准备步骤：准备给定发布状态、完整条目数及绑定路由，供发布准入或恢复用例复用。
        publicationFixture("READY");
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行申请独立确认的全量发布并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestPublication(10,publication()),ErrorCode.ACCESS_DENIED);
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    @Test void publicationThenAuthorizationDependencyFailureIsUnavailable(){
        // 复用测试准备步骤：准备给定发布状态、完整条目数及绑定路由，供发布准入或恢复用例复用。
        publicationFixture("READY");
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设查询数据库当前维护/管理权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repo.mayManage(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行申请独立确认的全量发布并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.requestPublication(10,publication()),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 在重建发布申请后的权限复核中移除身份，必须报未认证并扣留任务视图。
    @Test void absentAuthenticationDuringPublicationRecheckStopsJob(){
        // 复用测试准备步骤：准备给定发布状态、完整条目数及绑定路由，供发布准入或恢复用例复用。
        publicationFixture("READY");
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.empty());
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行申请独立确认的全量发布并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.requestPublication(10,publication()),ErrorCode.UNAUTHORIZED);
    }
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 只读事务及 5 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void listUsesShortReadCommittedReadTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductRebuildService.class.getMethod("list", Long.class, int.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 断言transaction：不为空。
        assertThat(transaction).isNotNull();
        // 断言只读事务标记（transaction.readOnly()）：为真。
        assertThat(transaction.readOnly()).isTrue();
        // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 断言事务超时秒数（transaction.timeout()）：等于 5。
        assertThat(transaction.timeout()).isEqualTo(5);
    }
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 只读事务及 5 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void listRepairsUsesShortReadCommittedReadTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductRebuildService.class.getMethod("listRepairs", long.class, Long.class, int.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 断言transaction：不为空。
        assertThat(transaction).isNotNull();
        // 断言只读事务标记（transaction.readOnly()）：为真。
        assertThat(transaction.readOnly()).isTrue();
        // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 断言事务超时秒数（transaction.timeout()）：等于 5。
        assertThat(transaction.timeout()).isEqualTo(5);
    }
    // 非法修复历史分页边界先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidRepairHistoryBoundsAreRejectedBeforeAuthorization(){
        // 执行仅读取指定商品的修复历史并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.listRepairs(0,null,10),ErrorCode.VALIDATION_FAILED);
        // 执行仅读取指定商品的修复历史并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.listRepairs(100,0L,10),ErrorCode.VALIDATION_FAILED);
        // 执行仅读取指定商品的修复历史并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.listRepairs(100,null,21),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生查询数据库当前商品修复权限。
        verify(repo,never()).mayRepair(anyLong());
        // 确认没有发生仅读取指定商品的修复历史。
        verify(repo,never()).listRepairs(anyString(),anyLong(),nullable(Long.class),anyInt());
    }
    // 当前数据库授权已撤销时，在返回或读取业务数据前拒绝请求；令牌中的角色声明不能替代实时权限。
    @Test void currentDatabaseRevocationStopsRepairHistoryBeforeReturn(){
        // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(false);
        // 执行仅读取指定商品的修复历史并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.listRepairs(100,null,10),ErrorCode.ACCESS_DENIED);
        // 确认没有发生仅读取指定商品的修复历史。
        verify(repo,never()).listRepairs(anyString(),anyLong(),nullable(Long.class),anyInt());
    }
    // 在商品修复历史分页过程中撤销数据库当前权限，返回前复核必须扣留分页结果，不能使用读取前的旧授权。
    @Test void repairHistoryThenCurrentGrantRevocationWithholdsPage(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 拦截仅读取指定商品的修复历史，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.listRepairs(anyString(),anyLong(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
            when(repo.mayRepair(7)).thenReturn(false);
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行仅读取指定商品的修复历史并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.listRepairs(100,null,10),ErrorCode.ACCESS_DENIED);
        // 确认发生仅读取指定商品的修复历史。
        verify(repo).listRepairs(NS,100,null,11);
        // 确认发生查询数据库当前商品修复权限，调用次数为 2。
        verify(repo,times(2)).mayRepair(7);
    }
    // 在商品修复历史分页期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回分页结果。
    @Test void repairHistoryThenIdentityChangeWithholdsPage(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage","index-job:manage"))));
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(anyLong())).thenReturn(true);
        // 拦截仅读取指定商品的修复历史，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.listRepairs(anyString(),anyLong(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行仅读取指定商品的修复历史并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.listRepairs(100,null,10),ErrorCode.ACCESS_DENIED);
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    @Test void repairHistoryThenAuthorizationDependencyFailureIsUnavailable(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 拦截仅读取指定商品的修复历史，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.listRepairs(anyString(),anyLong(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 预设查询数据库当前商品修复权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repo.mayRepair(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行仅读取指定商品的修复历史并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.listRepairs(100,null,10),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 在商品修复历史分页后的权限复核中移除身份，必须报未认证并扣留分页结果。
    @Test void absentAuthenticationDuringRepairHistoryRecheckStopsPage(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 拦截仅读取指定商品的修复历史，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.listRepairs(anyString(),anyLong(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.empty());
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();});
        // 执行仅读取指定商品的修复历史并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.listRepairs(100,null,10),ErrorCode.UNAUTHORIZED);
    }
    // 在商品修复历史分页期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回业务结果。
    @Test void actorIdentityMismatchDuringRepairHistoryStopsReturn(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(8)).thenReturn(true);
        // 拦截仅读取指定商品的修复历史，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.listRepairs(anyString(),anyLong(),nullable(Long.class),anyInt())).thenAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.of(new CurrentPrincipal(8,Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage","index-job:manage")))，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.of(new CurrentPrincipal(8,Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage","index-job:manage"))));
            // 返回调用 List.of()得到的测试数据或业务结果。
            return List.of();
        });
        // 执行仅读取指定商品的修复历史并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.listRepairs(100,null,10),ErrorCode.ACCESS_DENIED);
    }
    // 构造当前商品范围内的失败修复任务，供详情与取消边界用例读取。
    ProductRebuildJob scopedFailed(){
        // 返回构造单商品修复命令，或给任务绑定目标商品和已发布来源，限定后续权限与成本得到的测试数据或业务结果。
        return ProductRebuildFixtures.repair(status(job(2,3,2,10,3),"FAILED",null),100);}
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 只读事务及 5 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void detailUsesShortReadCommittedReadTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductRebuildService.class.getMethod("detail", long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 断言transaction：不为空。
        assertThat(transaction).isNotNull();
        // 断言只读事务标记（transaction.readOnly()）：为真。
        assertThat(transaction.readOnly()).isTrue();
        // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 断言事务超时秒数（transaction.timeout()）：等于 5。
        assertThat(transaction.timeout()).isEqualTo(5);
    }
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 只读事务及 5 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void detailRepairUsesShortReadCommittedReadTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductRebuildService.class.getMethod("detailRepair", long.class, long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 断言transaction：不为空。
        assertThat(transaction).isNotNull();
        // 断言只读事务标记（transaction.readOnly()）：为真。
        assertThat(transaction.readOnly()).isTrue();
        // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 断言事务超时秒数（transaction.timeout()）：等于 5。
        assertThat(transaction.timeout()).isEqualTo(5);
    }
    // 非法商品与任务标识先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidRepairDetailIdsAreRejectedBeforeAuthorization(){
        // 执行读取当前商品的修复任务详情并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.detailRepair(0,10),ErrorCode.VALIDATION_FAILED);
        // 执行读取当前商品的修复任务详情并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.detailRepair(100,0),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生查询数据库当前商品修复权限。
        verify(repo,never()).mayRepair(anyLong());
        // 确认没有发生读取当前命名空间内的任务。
        verify(repo,never()).find(anyLong(),anyString());
    }
    // 当前数据库授权已撤销时，在返回或读取业务数据前拒绝请求；令牌中的角色声明不能替代实时权限。
    @Test void currentDatabaseRevocationStopsRepairDetailBeforeReturn(){
        // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(false);
        // 执行读取当前商品的修复任务详情并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.detailRepair(100,10),ErrorCode.ACCESS_DENIED);
        // 确认没有发生读取当前命名空间内的任务。
        verify(repo,never()).find(anyLong(),anyString());
    }
    // 在商品修复详情过程中撤销数据库当前权限，返回前复核必须扣留任务视图，不能使用读取前的旧授权。
    @Test void repairDetailThenCurrentGrantRevocationWithholdsJob(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(10,NS)).thenAnswer(i->{
            // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
            when(repo.mayRepair(7)).thenReturn(false);
            // 返回调用 Optional.of(scopedFailed())得到的测试数据或业务结果。
            return Optional.of(scopedFailed());});
        // 执行读取当前商品的修复任务详情并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.detailRepair(100,10),ErrorCode.ACCESS_DENIED);
        // 确认发生读取当前命名空间内的任务。
        verify(repo).find(10,NS);
        // 确认发生查询数据库当前商品修复权限，调用次数为 2。
        verify(repo,times(2)).mayRepair(7);
    }
    // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
    @Test void missingRepairDetailThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(10,NS)).thenAnswer(i->{
            // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
            when(repo.mayRepair(7)).thenReturn(false);
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行读取当前商品的修复任务详情并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.detailRepair(100,10),ErrorCode.ACCESS_DENIED);
    }
    // 在商品修复详情期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回任务视图。
    @Test void repairDetailThenIdentityChangeWithholdsJob(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage","index-job:manage"))));
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(anyLong())).thenReturn(true);
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(10,NS)).thenAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 返回调用 Optional.of(scopedFailed())得到的测试数据或业务结果。
            return Optional.of(scopedFailed());});
        // 执行读取当前商品的修复任务详情并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.detailRepair(100,10),ErrorCode.ACCESS_DENIED);
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    @Test void repairDetailThenAuthorizationDependencyFailureIsUnavailable(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(10,NS)).thenAnswer(i->{
            // 预设查询数据库当前商品修复权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repo.mayRepair(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 返回调用 Optional.of(scopedFailed())得到的测试数据或业务结果。
            return Optional.of(scopedFailed());});
        // 执行读取当前商品的修复任务详情并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.detailRepair(100,10),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 在商品修复详情后的权限复核中移除身份，必须报未认证并扣留任务视图。
    @Test void absentAuthenticationDuringRepairDetailRecheckStopsJob(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(10,NS)).thenAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.empty());
            // 返回调用 Optional.of(scopedFailed())得到的测试数据或业务结果。
            return Optional.of(scopedFailed());});
        // 执行读取当前商品的修复任务详情并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.detailRepair(100,10),ErrorCode.UNAUTHORIZED);
    }
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 写事务及 10 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void cancelUsesShortReadCommittedWriteTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductRebuildService.class.getMethod("cancel", long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 断言transaction：不为空。
        assertThat(transaction).isNotNull();
        // 断言只读事务标记（transaction.readOnly()）：为假。
        assertThat(transaction.readOnly()).isFalse();
        // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 断言事务超时秒数（transaction.timeout()）：等于 10。
        assertThat(transaction.timeout()).isEqualTo(10);
    }
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 写事务及 10 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void cancelRepairUsesShortReadCommittedWriteTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductRebuildService.class.getMethod("cancelRepair", long.class, long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 断言transaction：不为空。
        assertThat(transaction).isNotNull();
        // 断言只读事务标记（transaction.readOnly()）：为假。
        assertThat(transaction.readOnly()).isFalse();
        // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 断言事务超时秒数（transaction.timeout()）：等于 10。
        assertThat(transaction.timeout()).isEqualTo(10);
    }
    // 非法取消的商品与任务标识先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidRepairCancelIdsAreRejectedBeforeAuthorization(){
        // 执行只取消当前商品的修复任务并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.cancelRepair(0,10),ErrorCode.VALIDATION_FAILED);
        // 执行只取消当前商品的修复任务并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.cancelRepair(100,0),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生查询数据库当前商品修复权限。
        verify(repo,never()).mayRepair(anyLong());
        // 确认没有发生读取当前命名空间内的任务。
        verify(repo,never()).find(anyLong(),anyString());
        // 确认没有发生原子终止任务并释放构建绑定。
        verify(repo,never()).terminate(anyString(),anyLong(),any(),anyString(),any());
    }
    // 当前数据库授权已撤销时，在任何状态写入前拒绝请求；令牌中的角色声明不能替代实时权限。
    @Test void currentDatabaseRevocationStopsRepairCancelBeforeWrite(){
        // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(false);
        // 执行只取消当前商品的修复任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.cancelRepair(100,10),ErrorCode.ACCESS_DENIED);
        // 确认没有发生读取当前命名空间内的任务。
        verify(repo,never()).find(anyLong(),anyString());
        // 确认没有发生原子终止任务并释放构建绑定。
        verify(repo,never()).terminate(anyString(),anyLong(),any(),anyString(),any());
    }
    // 在商品修复取消过程中撤销数据库当前权限，返回前复核必须扣留任务视图，不能使用读取前的旧授权。
    @Test void repairCancelThenCurrentGrantRevocationWithholdsJob(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("READY");
        // 预设原子终止任务并释放构建绑定返回 true，使本例进入指定业务状态。
        when(repo.terminate(eq(NS),eq(10L),eq(ProductRebuildFailure.CANCELLED_BY_OPERATOR),eq("CANCELLED"),any())).thenReturn(true);
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
            when(repo.mayRepair(7)).thenReturn(false);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行只取消当前商品的修复任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.cancelRepair(100,10),ErrorCode.ACCESS_DENIED);
        // 确认发生原子终止任务并释放构建绑定。
        verify(repo).terminate(eq(NS),eq(10L),eq(ProductRebuildFailure.CANCELLED_BY_OPERATOR),eq("CANCELLED"),any());
        // 确认发生查询数据库当前商品修复权限，调用次数为 2。
        verify(repo,times(2)).mayRepair(7);
    }
    // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
    @Test void missingRepairCancelThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(10,NS)).thenAnswer(i->{
            // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
            when(repo.mayRepair(7)).thenReturn(false);
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行只取消当前商品的修复任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.cancelRepair(100,10),ErrorCode.ACCESS_DENIED);
        // 确认没有发生原子终止任务并释放构建绑定。
        verify(repo,never()).terminate(anyString(),anyLong(),any(),anyString(),any());
    }
    // 在商品修复取消期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回任务视图。
    @Test void repairCancelThenIdentityChangeWithholdsJob(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage","index-job:manage"))));
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(anyLong())).thenReturn(true);
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("READY");
        // 预设原子终止任务并释放构建绑定返回 true，使本例进入指定业务状态。
        when(repo.terminate(eq(NS),eq(10L),eq(ProductRebuildFailure.CANCELLED_BY_OPERATOR),eq("CANCELLED"),any())).thenReturn(true);
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行只取消当前商品的修复任务并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.cancelRepair(100,10),ErrorCode.ACCESS_DENIED);
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    @Test void repairCancelThenAuthorizationDependencyFailureIsUnavailable(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("READY");
        // 预设原子终止任务并释放构建绑定返回 true，使本例进入指定业务状态。
        when(repo.terminate(eq(NS),eq(10L),eq(ProductRebuildFailure.CANCELLED_BY_OPERATOR),eq("CANCELLED"),any())).thenReturn(true);
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设查询数据库当前商品修复权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repo.mayRepair(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行只取消当前商品的修复任务并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.cancelRepair(100,10),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 在商品修复取消后的权限复核中移除身份，必须报未认证并扣留任务视图。
    @Test void absentAuthenticationDuringRepairCancelRecheckStopsJob(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("READY");
        // 预设原子终止任务并释放构建绑定返回 true，使本例进入指定业务状态。
        when(repo.terminate(eq(NS),eq(10L),eq(ProductRebuildFailure.CANCELLED_BY_OPERATOR),eq("CANCELLED"),any())).thenReturn(true);
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.empty());
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行只取消当前商品的修复任务并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.cancelRepair(100,10),ErrorCode.UNAUTHORIZED);
    }
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 写事务及 10 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void requestPublicationUsesShortReadCommittedWriteTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductRebuildService.class.getMethod("requestPublication", long.class, ProductRebuildPublishCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 断言transaction：不为空。
        assertThat(transaction).isNotNull();
        // 断言只读事务标记（transaction.readOnly()）：为假。
        assertThat(transaction.readOnly()).isFalse();
        // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 断言事务超时秒数（transaction.timeout()）：等于 10。
        assertThat(transaction.timeout()).isEqualTo(10);
    }
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 写事务及 10 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void requestRepairPublicationUsesShortReadCommittedWriteTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductRebuildService.class.getMethod("requestRepairPublication", long.class, long.class, ProductRebuildPublishCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 断言transaction：不为空。
        assertThat(transaction).isNotNull();
        // 断言只读事务标记（transaction.readOnly()）：为假。
        assertThat(transaction.readOnly()).isFalse();
        // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 断言事务超时秒数（transaction.timeout()）：等于 10。
        assertThat(transaction.timeout()).isEqualTo(10);
    }
    // 非法商品修复发布申请先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidRepairPublicationIsRejectedBeforeAuthorization(){
        // 执行申请独立确认的当前商品修复发布并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.requestRepairPublication(0,10,publication()),ErrorCode.VALIDATION_FAILED);
        // 执行申请独立确认的当前商品修复发布并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.requestRepairPublication(100,0,publication()),ErrorCode.VALIDATION_FAILED);
        // 执行申请独立确认的当前商品修复发布并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.requestRepairPublication(100,10,null),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生查询数据库当前商品修复权限。
        verify(repo,never()).mayRepair(anyLong());
        // 确认没有发生持久化发布授权并进入 PUBLISHING。
        verify(repo,never()).beginPublication(anyLong(),anyLong(),any());
    }
    // 当前数据库授权已撤销时，在任何状态写入前拒绝请求；令牌中的角色声明不能替代实时权限。
    @Test void currentDatabaseRevocationStopsRepairPublicationBeforeWrite(){
        // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(false);
        // 执行申请独立确认的当前商品修复发布并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestRepairPublication(100,10,publication()),ErrorCode.ACCESS_DENIED);
        // 确认没有发生读取当前命名空间内的任务。
        verify(repo,never()).find(anyLong(),anyString());
        // 确认没有发生持久化发布授权并进入 PUBLISHING。
        verify(repo,never()).beginPublication(anyLong(),anyLong(),any());
    }
    // 在商品修复发布申请过程中撤销数据库当前权限，返回前复核必须扣留任务视图，不能使用读取前的旧授权。
    @Test void repairPublicationThenCurrentGrantRevocationWithholdsJob(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("READY");
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
            when(repo.mayRepair(7)).thenReturn(false);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行申请独立确认的当前商品修复发布并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestRepairPublication(100,10,publication()),ErrorCode.ACCESS_DENIED);
        // 确认发生持久化发布授权并进入 PUBLISHING。
        verify(repo).beginPublication(10,7,NOW);
        // 确认发生查询数据库当前商品修复权限，调用次数为 2。
        verify(repo,times(2)).mayRepair(7);
    }
    // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
    @Test void missingRepairPublicationThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(10,NS)).thenAnswer(i->{
            // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
            when(repo.mayRepair(7)).thenReturn(false);
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行申请独立确认的当前商品修复发布并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestRepairPublication(100,10,publication()),ErrorCode.ACCESS_DENIED);
        // 确认没有发生持久化发布授权并进入 PUBLISHING。
        verify(repo,never()).beginPublication(anyLong(),anyLong(),any());
    }
    // 在商品修复发布申请期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回任务视图。
    @Test void repairPublicationThenIdentityChangeWithholdsJob(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage","index-job:manage"))));
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(anyLong())).thenReturn(true);
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("READY");
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行申请独立确认的当前商品修复发布并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestRepairPublication(100,10,publication()),ErrorCode.ACCESS_DENIED);
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    @Test void repairPublicationThenAuthorizationDependencyFailureIsUnavailable(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("READY");
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设查询数据库当前商品修复权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repo.mayRepair(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行申请独立确认的当前商品修复发布并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.requestRepairPublication(100,10,publication()),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 在商品修复发布申请后的权限复核中移除身份，必须报未认证并扣留任务视图。
    @Test void absentAuthenticationDuringRepairPublicationRecheckStopsJob(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 复用测试准备步骤：准备已绑定目标商品的修复任务，避免运营入口误接全量任务。
        scopedJob("READY");
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.empty());
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行申请独立确认的当前商品修复发布并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.requestRepairPublication(100,10,publication()),ErrorCode.UNAUTHORIZED);
    }
    // 准备可证明的修复来源与目标商品快照，供预览权限复核使用。
    void repairPreviewSource(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 预设读取该代际已发布任务证明返回 Optional.of(publishedSource())，使本例进入指定业务状态。
        when(repo.publishedGeneration(NS,1)).thenReturn(Optional.of(publishedSource()));
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty()))，使本例进入指定业务状态。
        when(catalog.snapshot(100)).thenReturn(Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty())));
    }
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 只读事务及 5 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void previewUsesShortReadCommittedReadTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductRebuildService.class.getMethod("preview")
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 断言transaction：不为空。
        assertThat(transaction).isNotNull();
        // 断言只读事务标记（transaction.readOnly()）：为真。
        assertThat(transaction.readOnly()).isTrue();
        // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 断言事务超时秒数（transaction.timeout()）：等于 5。
        assertThat(transaction.timeout()).isEqualTo(5);
    }
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 只读事务及 5 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void previewScopedRepairUsesShortReadCommittedReadTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductRebuildService.class.getMethod("previewScopedRepair", long.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 断言transaction：不为空。
        assertThat(transaction).isNotNull();
        // 断言只读事务标记（transaction.readOnly()）：为真。
        assertThat(transaction.readOnly()).isTrue();
        // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 断言事务超时秒数（transaction.timeout()）：等于 5。
        assertThat(transaction.timeout()).isEqualTo(5);
    }
    // 非法预览商品标识先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidRepairPreviewIdIsRejectedBeforeAuthorization(){
        // 执行生成运营商品范围修复预览并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.previewScopedRepair(0),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生查询数据库当前商品修复权限。
        verify(repo,never()).mayRepair(anyLong());
        // 确认没有发生读取该代际已发布任务证明。
        verify(repo,never()).publishedGeneration(anyString(),anyInt());
        // 确认没有发生读取当前 SQL 商品投影及业务版本。
        verify(catalog,never()).snapshot(anyLong());
    }
    // 当前数据库授权已撤销时，在返回或读取业务数据前拒绝请求；令牌中的角色声明不能替代实时权限。
    @Test void currentDatabaseRevocationStopsRepairPreviewBeforeReturn(){
        // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(false);
        // 执行生成运营商品范围修复预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.previewScopedRepair(100),ErrorCode.ACCESS_DENIED);
        // 确认没有发生读取该代际已发布任务证明。
        verify(repo,never()).publishedGeneration(anyString(),anyInt());
        // 确认没有发生读取当前 SQL 商品投影及业务版本。
        verify(catalog,never()).snapshot(anyLong());
    }
    // 在商品修复预览过程中撤销数据库当前权限，返回前复核必须扣留快照，不能使用读取前的旧授权。
    @Test void repairPreviewThenCurrentGrantRevocationWithholdsSnapshot(){
        // 复用测试准备步骤：准备可证明的修复来源与目标商品快照，供预览权限复核使用。
        repairPreviewSource();
        // 拦截统计目录投影与可搜索商品数量，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(catalog.projectionCounts()).thenAnswer(i->{
            // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
            when(repo.mayRepair(7)).thenReturn(false);
            // 返回构造ProjectionCounts得到的测试数据或业务结果。
            return new CatalogProductIndexQueryService.ProjectionCounts(2,1);});
        // 执行生成运营商品范围修复预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.previewScopedRepair(100),ErrorCode.ACCESS_DENIED);
        // 确认发生读取当前 SQL 商品投影及业务版本。
        verify(catalog).snapshot(100);
        // 确认发生查询数据库当前商品修复权限，调用次数为 2。
        verify(repo,times(2)).mayRepair(7);
    }
    // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
    @Test void missingRepairPreviewThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 预设读取该代际已发布任务证明返回 Optional.of(publishedSource())，使本例进入指定业务状态。
        when(repo.publishedGeneration(NS,1)).thenReturn(Optional.of(publishedSource()));
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.empty()，使本例进入指定业务状态。
        when(catalog.snapshot(100)).thenReturn(Optional.empty());
        // 拦截统计目录投影与可搜索商品数量，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(catalog.projectionCounts()).thenAnswer(i->{
            // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
            when(repo.mayRepair(7)).thenReturn(false);
            // 返回构造ProjectionCounts得到的测试数据或业务结果。
            return new CatalogProductIndexQueryService.ProjectionCounts(2,1);});
        // 执行生成运营商品范围修复预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.previewScopedRepair(100),ErrorCode.ACCESS_DENIED);
    }
    // 在商品修复预览期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回快照。
    @Test void repairPreviewThenIdentityChangeWithholdsSnapshot(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage","index-job:manage"))));
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(anyLong())).thenReturn(true);
        // 预设读取该代际已发布任务证明返回 Optional.of(publishedSource())，使本例进入指定业务状态。
        when(repo.publishedGeneration(NS,1)).thenReturn(Optional.of(publishedSource()));
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty()))，使本例进入指定业务状态。
        when(catalog.snapshot(100)).thenReturn(Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty())));
        // 拦截统计目录投影与可搜索商品数量，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(catalog.projectionCounts()).thenAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 返回构造ProjectionCounts得到的测试数据或业务结果。
            return new CatalogProductIndexQueryService.ProjectionCounts(2,1);});
        // 执行生成运营商品范围修复预览并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.previewScopedRepair(100),ErrorCode.ACCESS_DENIED);
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的预览。
    @Test void repairPreviewThenAuthorizationDependencyFailureIsUnavailable(){
        // 复用测试准备步骤：准备可证明的修复来源与目标商品快照，供预览权限复核使用。
        repairPreviewSource();
        // 拦截统计目录投影与可搜索商品数量，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(catalog.projectionCounts()).thenAnswer(i->{
            // 预设查询数据库当前商品修复权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repo.mayRepair(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 返回构造ProjectionCounts得到的测试数据或业务结果。
            return new CatalogProductIndexQueryService.ProjectionCounts(2,1);});
        // 执行生成运营商品范围修复预览并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.previewScopedRepair(100),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 在商品修复预览后的权限复核中移除身份，必须报未认证并扣留快照。
    @Test void absentAuthenticationDuringRepairPreviewRecheckStopsSnapshot(){
        // 复用测试准备步骤：准备可证明的修复来源与目标商品快照，供预览权限复核使用。
        repairPreviewSource();
        // 拦截统计目录投影与可搜索商品数量，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(catalog.projectionCounts()).thenAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.empty());
            // 返回构造ProjectionCounts得到的测试数据或业务结果。
            return new CatalogProductIndexQueryService.ProjectionCounts(2,1);});
        // 执行生成运营商品范围修复预览并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.previewScopedRepair(100),ErrorCode.UNAUTHORIZED);
    }
    // 准备已发布来源、目标快照和修复落库回读，使测试到达提交后的权限复核点。
    void repairAdmissionSource(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 预设读取该代际已发布任务证明返回 Optional.of(publishedSource())，使本例进入指定业务状态。
        when(repo.publishedGeneration(NS,1)).thenReturn(Optional.of(publishedSource()));
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty()))，使本例进入指定业务状态。
        when(catalog.snapshot(100)).thenReturn(Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty())));
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 修改测试状态 saved.set(ProductRebuildFixtures.repair(saved.get(),100));，准备下一条断言所需的投影或观测条件。
            saved.set(ProductRebuildFixtures.repair(saved.get(),100));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).configureRepair(anyLong(),eq(100L),eq(5L),any());
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(anyLong(),eq(NS))).thenAnswer(i->Optional.ofNullable(saved.get()));
    }
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 写事务及 10 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void requestUsesShortReadCommittedWriteTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductRebuildService.class.getMethod("request", ProductRebuildCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 断言transaction：不为空。
        assertThat(transaction).isNotNull();
        // 断言只读事务标记（transaction.readOnly()）：为假。
        assertThat(transaction.readOnly()).isFalse();
        // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 断言事务超时秒数（transaction.timeout()）：等于 10。
        assertThat(transaction.timeout()).isEqualTo(10);
    }
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 写事务及 10 秒超时，避免把远程调用或长等待包在数据库事务内。
    @Test void requestScopedRepairUsesShortReadCommittedWriteTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductRebuildService.class.getMethod("requestScopedRepair", ProductRepairCommand.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 断言transaction：不为空。
        assertThat(transaction).isNotNull();
        // 断言只读事务标记（transaction.readOnly()）：为假。
        assertThat(transaction.readOnly()).isFalse();
        // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 断言事务超时秒数（transaction.timeout()）：等于 10。
        assertThat(transaction.timeout()).isEqualTo(10);
    }
    // 非法商品修复提交先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidRepairRequestIsRejectedBeforeAuthorization(){
        // 执行提交运营者商品范围修复并核对输入校验失败（ErrorCode.VALIDATION_FAILED）。
        code(()->service.requestScopedRepair(null),ErrorCode.VALIDATION_FAILED);
        // 确认没有发生查询数据库当前商品修复权限。
        verify(repo,never()).mayRepair(anyLong());
        // 确认没有发生保存新任务及确认预算。
        verify(repo,never()).insert(anyLong(),anyString(),anyString(),anyLong(),any(),anyString(),anyInt(),anyInt(),anyString(),any());
    }
    // 当前数据库授权已撤销时，在任何状态写入前拒绝请求；令牌中的角色声明不能替代实时权限。
    @Test void currentDatabaseRevocationStopsRepairRequestBeforeWrite(){
        // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(false);
        // 执行提交运营者商品范围修复并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestScopedRepair(repair()),ErrorCode.ACCESS_DENIED);
        // 确认没有发生锁定重建命名空间路由状态。
        verify(repo,never()).lockState(anyString(),anyInt(),anyInt(),any());
        // 确认没有发生保存新任务及确认预算。
        verify(repo,never()).insert(anyLong(),anyString(),anyString(),anyLong(),any(),anyString(),anyInt(),anyInt(),anyString(),any());
    }
    // 在商品修复提交过程中撤销数据库当前权限，返回前复核必须扣留任务视图，不能使用读取前的旧授权。
    @Test void repairRequestThenCurrentGrantRevocationWithholdsJob(){
        // 复用测试准备步骤：准备已发布来源、目标快照和修复落库回读，使测试到达提交后的权限复核点。
        repairAdmissionSource();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
            when(repo.mayRepair(7)).thenReturn(false);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行提交运营者商品范围修复并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestScopedRepair(repair()),ErrorCode.ACCESS_DENIED);
        // 确认发生绑定新任务与构建代际。
        verify(repo).bind(anyString(),anyLong(),anyInt(),any());
        // 确认发生查询数据库当前商品修复权限，调用次数为 2。
        verify(repo,times(2)).mayRepair(7);
    }
    // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
    @Test void missingRepairRequestThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(7)).thenReturn(true);
        // 预设读取该代际已发布任务证明返回 Optional.of(publishedSource())，使本例进入指定业务状态。
        when(repo.publishedGeneration(NS,1)).thenReturn(Optional.of(publishedSource()));
        // 拦截读取当前 SQL 商品投影及业务版本，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(catalog.snapshot(100)).thenAnswer(i->{
            // 预设查询数据库当前商品修复权限返回 false，使本例进入指定业务状态。
            when(repo.mayRepair(7)).thenReturn(false);
            // 返回返回空查询参数集合，表示客户端没有覆盖任何任务范围得到的测试数据或业务结果。
            return Optional.empty();});
        // 执行提交运营者商品范围修复并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestScopedRepair(repair()),ErrorCode.ACCESS_DENIED);
        // 确认没有发生保存新任务及确认预算。
        verify(repo,never()).insert(anyLong(),anyString(),anyString(),anyLong(),any(),anyString(),anyInt(),anyInt(),anyString(),any());
    }
    // 在商品修复提交期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回任务视图。
    @Test void repairRequestThenIdentityChangeWithholdsJob(){
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PRODUCT_OPERATOR"),Set.of("catalog:manage","index-job:manage"))));
        // 预设查询数据库当前商品修复权限返回 true，使本例进入指定业务状态。
        when(repo.mayRepair(anyLong())).thenReturn(true);
        // 预设读取该代际已发布任务证明返回 Optional.of(publishedSource())，使本例进入指定业务状态。
        when(repo.publishedGeneration(NS,1)).thenReturn(Optional.of(publishedSource()));
        // 预设读取当前 SQL 商品投影及业务版本返回 Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty()))，使本例进入指定业务状态。
        when(catalog.snapshot(100)).thenReturn(Optional.of(new com.example.smartmall.catalog.application.CatalogProductProjectionSnapshot(100,4,Optional.empty())));
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 修改测试状态 saved.set(ProductRebuildFixtures.repair(saved.get(),100));，准备下一条断言所需的投影或观测条件。
            saved.set(ProductRebuildFixtures.repair(saved.get(),100));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).configureRepair(anyLong(),eq(100L),eq(5L),any());
        // 拦截读取当前命名空间内的任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repo.find(anyLong(),eq(NS))).thenAnswer(i->Optional.ofNullable(saved.get()));
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行提交运营者商品范围修复并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        code(()->service.requestScopedRepair(repair()),ErrorCode.ACCESS_DENIED);
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    @Test void repairRequestThenAuthorizationDependencyFailureIsUnavailable(){
        // 复用测试准备步骤：准备已发布来源、目标快照和修复落库回读，使测试到达提交后的权限复核点。
        repairAdmissionSource();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设查询数据库当前商品修复权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
            when(repo.mayRepair(7)).thenThrow(new DataAccessResourceFailureException("private pool details"));
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行提交运营者商品范围修复并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        code(()->service.requestScopedRepair(repair()),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 在商品修复提交后的权限复核中移除身份，必须报未认证并扣留任务视图。
    @Test void absentAuthenticationDuringRepairRequestRecheckStopsJob(){
        // 复用测试准备步骤：准备已发布来源、目标快照和修复落库回读，使测试到达提交后的权限复核点。
        repairAdmissionSource();
        // 通过 Mockito 回调在依赖执行时保存参数或切换身份/授权，复现业务边界上的竞态。
        doAnswer(i->{
            // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
            when(principal.current()).thenReturn(Optional.empty());
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;}).when(repo).audit(anyLong(),anyString(),anyLong(),anyString(),anyString());
        // 执行提交运营者商品范围修复并核对未认证（ErrorCode.UNAUTHORIZED）。
        code(()->service.requestScopedRepair(repair()),ErrorCode.UNAUTHORIZED);
    }
}
