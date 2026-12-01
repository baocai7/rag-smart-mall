package com.example.smartmall.integration;

// 使用 AssertJ 断言 API，检查返回结果和异常路径。
import static org.assertj.core.api.Assertions.*;
// 引入RAG 与导购的领域或应用类型，供本集成场景使用。
import com.example.smartmall.rag.application.*;
// 引入RAG 与导购的领域或应用类型，供本集成场景使用。
import com.example.smartmall.rag.domain.*;
// 引入共享模型和错误的领域或应用类型，供本集成场景使用。
import com.example.smartmall.shared.error.*;
// 提供合成 JWT 签名与验签密钥，测试不依赖真实认证配置。
import com.example.smartmall.test.JwtTestKeys;
// 引入 *，为本场景提供所需的运行或测试能力。
import com.fasterxml.jackson.databind.*;
// 精确表达金额、预算或数值偏好，避免浮点误差。
import java.math.BigDecimal;
// 使用文件与路径 API 保存夹具和校验报告。
import java.nio.file.*;
// 使用时间类型表达 UTC 时间、超时、TTL 与租约期限。
import java.time.*;
// 使用集合、标识和通用工具组织测试请求与观测数据。
import java.util.*;
// 使用并发工具协调独立请求、同步信号和有界等待。
import java.util.concurrent.*;
// 使用 JUnit 测试与生命周期注解，编排场景和资源释放。
import org.junit.jupiter.api.*;
// 注入应用的真实组件，验证实际业务实现。
import org.springframework.beans.factory.annotation.Autowired;
// 启动 Spring 应用上下文，验证真实组件协作。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 DataAccessException，为本场景提供所需的运行或测试能力。
import org.springframework.dao.DataAccessException;
// 操作真实 Redis，检查缓存、配额、状态及 TTL。
import org.springframework.data.redis.core.StringRedisTemplate;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 在测试类结束后关闭并丢弃上下文，隔离探针与容器配置。
import org.springframework.test.annotation.DirtiesContext;
// 使用 Spring 测试上下文 API 注册动态配置并管理夹具。
import org.springframework.test.context.*;
// 直接控制测试容器暂停和恢复，注入真实依赖故障。
import org.testcontainers.DockerClientFactory;
// 使用测试容器启动真实数据库、Redis、搜索或对象存储依赖。
import org.testcontainers.containers.*;
// 让 Testcontainers 管理标记容器的生命周期。
import org.testcontainers.junit.jupiter.Container;
// 启用 JUnit 与测试容器生命周期的集成。
import org.testcontainers.junit.jupiter.Testcontainers;

/** Internal application boundary with real MySQL/Redis and actual SQL/Lua failures; no chat/provider calls. */
// 由 Testcontainers 管理本类真实依赖容器的启动和停止。
@Testcontainers
// 测试类结束后丢弃上下文，隔离故障探针、配置和容器连接。
@DirtiesContext(classMode=DirtiesContext.ClassMode.AFTER_CLASS)
// 启动测试 Spring 应用，以下属性将外部地址、定时任务和资源规模固定在场景范围。
@SpringBootTest(properties={
        "spring.main.banner-mode=off","logging.level.root=WARN","spring.data.redis.timeout=500ms",
        "smart-mall.rag.recovery.enabled=false","smart-mall.knowledge.index-worker.enabled=false",
        "smart-mall.search.product-worker.enabled=false","smart-mall.trade.order-timeout.enabled=false",
        "smart-mall.admin.audit-export.enabled=false","smart-mall.infrastructure.minio.enabled=false",
        "smart-mall.security.secrets.pii-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "smart-mall.security.secrets.pii-hmac-key=YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODk=",
        "management.health.elasticsearch.enabled=false","spring.data.redis.repositories.enabled=false"})
// 本集成测试验证同一导购请求并发重放只提交一次，且消息状态变化保留不可变轮次快照。
class GuideTurnCommitIT {
    // 共享 JSON 编解码器，用于请求、响应、SSE 数据和校验报告。
    static final ObjectMapper JSON=new ObjectMapper();
    // 定义本场景会话所有者，以用户 ID 或访客身份约束会话读写。
    static final ConversationOwner OWNER=new ConversationOwner(931001L,null);
    // 启动隔离的MySQL 数据库容器，使用真实依赖验证业务。
    @Container static final MySQLContainer<?> MYSQL=new MySQLContainer<>("mysql:8.0.36")
            .withDatabaseName("smart_mall_guide_turn_it").withUsername("test").withPassword("synthetic-test")
            .withCommand("--log-bin-trust-function-creators=1");
    // 启动隔离的Redis 缓存容器，使用真实依赖验证业务。
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withExposedPorts(6379);
    // 注册本测试启动所需的动态属性，让应用连接当前容器或本地模拟服务。
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
        // 将数据源指向当前 MySQL 容器；绑定合成容器数据库账号。
        r.add("spring.datasource.url",MYSQL::getJdbcUrl);r.add("spring.datasource.username",MYSQL::getUsername);r.add("spring.datasource.password",MYSQL::getPassword);
        // 绑定 Redis 的实际主机与映射端口；使用测试 Redis 的认证配置。
        r.add("spring.data.redis.host",REDIS::getHost);r.add("spring.data.redis.port",()->REDIS.getMappedPort(6379));r.add("spring.data.redis.password",()->"");
        // 使用合成 JWT 签名或验签密钥。
        r.add("smart-mall.security.secrets.jwt-private-key",JwtTestKeys::privateKey);r.add("smart-mall.security.secrets.jwt-public-key",JwtTestKeys::publicKey);
    }
    // 注入 jdbc 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired JdbcTemplate jdbc;
    // 注入 redis 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired StringRedisTemplate redis;
    // 注入 turns 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired GuideTurnCommitService turns;
    // 注入 transactions 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired GuideTurnTransactionService transactions;
    // 注入 states 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired GuideStateService states;
    // 注入 conversations 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired RagConversationService conversations;
    // 注入 messages 应用组件，供本场景直接调用真实服务或查询持久化状态。
    @Autowired RagConversationRepository messages;
    // 创建测试数据或观测集合，保存后续请求、业务事实或并发执行结果。
    static final List<Map<String,Object>> observations=new ArrayList<>();
    // 保存夹具初始化标志，供后续步骤读取、传递或核对本次业务结果。
    static boolean initialized;

    // 建立测试夹具及故障注入条件，让业务流程在可控数据上执行。
    @BeforeEach void fixtures(){
        // 已有夹具时直接跳过重复初始化，避免主键冲突和重复故障设施。
        if (initialized) return;
        // 插入合成测试账号及密码摘要，为真实认证请求准备用户。
        jdbc.update("INSERT INTO sys_user(id,username,password_hash,nickname,status) VALUES (931001,'guide_turn_owner','unused','Synthetic owner','ACTIVE'),(931002,'guide_turn_other','unused','Synthetic other','ACTIVE')");
        // 为合成用户关联数据库角色，让真实登录后的权限查询具有指定身份。
        jdbc.update("INSERT INTO sys_user_role(user_id,role_id) SELECT 931001,id FROM sys_role WHERE role_code='CUSTOMER'");
        // 建立测试故障控制表，通过开关控制后续 SQL 失败时机。
        jdbc.execute("CREATE TABLE guide_turn_fault (id INT PRIMARY KEY,block_insert BOOLEAN NOT NULL,block_update BOOLEAN NOT NULL)");
        // 插入导购提交故障开关表夹具，建立本场景需要的关联关系和初始状态。
        jdbc.update("INSERT INTO guide_turn_fault VALUES (1,0,0)");
        // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
        jdbc.execute("""
                CREATE TRIGGER guide_turn_insert_fault BEFORE INSERT ON ai_guide_turn_commit FOR EACH ROW
                BEGIN IF (SELECT block_insert FROM guide_turn_fault WHERE id=1)=1 THEN
                  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic admission failure'; END IF; END
                """);
        // 创建仅用于测试的 SQL 触发器，在指定数据库操作处抛错或注入状态变化，验证事务回滚。
        jdbc.execute("""
                CREATE TRIGGER guide_turn_update_fault BEFORE UPDATE ON ai_guide_turn_commit FOR EACH ROW
                BEGIN IF (SELECT block_update FROM guide_turn_fault WHERE id=1)=1 THEN
                  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='synthetic projection acknowledgement failure'; END IF; END
                """);
        // 标记共享夹具已建立，后续测试不重复创建固定主键和故障触发器。
        initialized=true;
    }
    // 复位故障开关和同步信号，清除线程身份，避免影响下一测试。
    @AfterEach void resetFaults(){
        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE guide_turn_fault SET block_insert=0,block_update=0 WHERE id=1");
        // 清除当前线程认证信息，防止此用户身份泄漏到后续测试步骤。
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }
    // 安装合成用户的线程认证上下文，供内部应用边界执行当前权限检查。
    @BeforeEach void actor(){
        // 设置认证上下文的线程传播策略，让并发内部服务调用得到预期身份。
        org.springframework.security.core.context.SecurityContextHolder.setStrategyName(
                // 指定认证上下文的线程继承策略，保证并发服务层测试使用同一参与者。
                org.springframework.security.core.context.SecurityContextHolder.MODE_INHERITABLETHREADLOCAL);
        // 保存jwt，供后续步骤读取、传递或核对本次业务结果。
        var jwt=org.springframework.security.oauth2.jwt.Jwt.withTokenValue("synthetic-guide-turn")
                .header("alg","none").subject("931001")
                .issuedAt(java.time.Instant.parse("2026-11-02T00:00:00Z"))
                .expiresAt(java.time.Instant.parse("2026-11-03T00:00:00Z")).build();
        // 取得当前线程安全上下文，供内部服务调用使用测试用户身份。
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                // 构造场景需要的领域输入或客户端依赖，保留真实服务所需的字段和约束。
                new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(jwt,List.of()));
    }

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(60)
    // 验证同一导购请求并发重放只提交一次，且消息状态变化保留不可变轮次快照。
    void sameRequestIsIdempotentAndSnapshotsSurviveAllAssistantTransitions()throws Exception{
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        var fixture=session(OWNER);String id=UUID.randomUUID().toString();
        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        var executor=Executors.newFixedThreadPool(2);
        // 保存轮次提交记录，供后续步骤读取、传递或核对本次业务结果。
        GuideTurnCommit commit;
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 调用真实应用服务取得首个并发结果，后续检查状态推进、归属与幂等结果。
            var a=executor.submit(()->turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic first turn"));
            // 调用真实应用服务取得请求构造器，后续检查状态推进、归属与幂等结果。
            var b=executor.submit(()->turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic first turn"));
            // 核对请求构造器与预期一致，检查业务状态或持久化结果是否按约定变化。
            commit=a.get();assertThat(b.get()).isEqualTo(commit);
        // 无论场景是否成功都关闭执行器，释放测试线程。
        }finally{executor.shutdownNow();}
        // 断言导购提交的投影状态符合预期，区分待对账、已应用和已替代结果。
        assertThat(commit.projectionStatus()).isEqualTo(GuideTurnCommit.ProjectionStatus.APPLIED);
        // 核对会话持久化消息数量，确认幂等重放或失败拒绝未重复写入消息。
        assertThat(count(fixture.no())).isEqualTo(2);
        // 核对导购状态服务与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(states.read(fixture.no(),OWNER).guideRound()).isEqualTo(1);
        // 调用服务并核对指定业务错误码，验证冲突、撤权或依赖故障按契约拒绝。
        code(()->turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Different input"),ErrorCode.STATE_CONFLICT);
        // 推进助手消息的持久化状态，验证完成、失败或取消时仍保留不可变轮次快照。
        conversations.transitionAssistantMessage(commit.assistantMessageNo(),ChatMessageStatus.PENDING,ChatMessageStatus.STREAMING,"",0,null);
        // 推进助手消息的持久化状态，验证完成、失败或取消时仍保留不可变轮次快照。
        conversations.transitionAssistantMessage(commit.assistantMessageNo(),ChatMessageStatus.STREAMING,ChatMessageStatus.COMPLETED,"Synthetic answer",1,"{\"worker\":\"complete\",\"guideRound\":999}");
        // 核对消息保存的请求标识、轮次或历史证据，确认后续状态转换不改写快照。
        snapshot(commit.userMessageNo(),1,id);snapshot(commit.assistantMessageNo(),1,id);
        // 调用真实应用服务取得导购修订号，后续检查状态推进、归属与幂等结果。
        String revision=states.read(fixture.no(),OWNER).revision();
        // 逐轮提交导购请求，验证轮次递增、快照稳定及上限约束。
        for(int round=2;round<=5;round++){
            // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
            var next=turns.commit(fixture.no(),OWNER,UUID.randomUUID().toString(),revision,"Synthetic bounded turn "+round);
            // 核对消息保存的请求标识、轮次或历史证据，确认后续状态转换不改写快照。
            snapshot(next.assistantMessageNo(),round,next.requestId());revision=next.snapshot().revision();
            // 按导购轮次选择当前分支，验证轮次上限或不同消息状态。
            if(round==2) conversations.transitionAssistantMessage(next.assistantMessageNo(),ChatMessageStatus.PENDING,ChatMessageStatus.FAILED,"Synthetic failure",0,"{\"code\":\"SYNTHETIC\"}");
        }
        // 保存当前配额或轮次上限，供后续步骤读取、传递或核对本次业务结果。
        String limit=revision;
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        code(()->turns.commit(fixture.no(),OWNER,UUID.randomUUID().toString(),limit,"Sixth turn"),ErrorCode.STATE_CONFLICT);
        // 核对会话持久化消息数量，确认幂等重放或失败拒绝未重复写入消息。
        assertThat(count(fixture.no())).isEqualTo(10);
        // The existing stale-message recovery path must preserve the same immutable fields too.
        // 查询导购轮次提交记录的实际数据，供接口结果或业务状态断言使用。
        var stale=jdbc.queryForObject("SELECT assistant_message_no FROM ai_guide_turn_commit WHERE session_id=? AND JSON_EXTRACT(snapshot_json,'$.guideRound')=3",String.class,fixture.id());
        // 直接改变聊天消息的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_chat_message SET created_at=UTC_TIMESTAMP(3)-INTERVAL 1 HOUR WHERE message_no=?",stale);
        // 核对消息历史与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(messages.failStaleAssistantMessages(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(30),50,"Recovered",new byte[32],"{\"code\":\"RECOVERED\"}")).isEqualTo(1);
        // 查询导购轮次提交记录的实际数据，供接口结果或业务状态断言使用。
        snapshot(stale,3,jdbc.queryForObject("SELECT request_id FROM ai_guide_turn_commit WHERE assistant_message_no=?",String.class,stale));
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case","same request concurrent replay, immutable snapshots and five-round cap","messages",10,"round",5));
    }

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(60)
    // 在导购预提交 SQL 处注入故障，验证两条消息回滚且 Redis 轮次没有推进。
    void sqlAdmissionFailureRollsBackBothMessagesBeforeAnyRedisAdvance(){
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        var fixture=session(OWNER);String id=UUID.randomUUID().toString();
        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE guide_turn_fault SET block_insert=1 WHERE id=1");
        // 断言该操作被拒绝或失败并抛出 DataAccessException，验证异常路径不会按成功处理。
        assertThatThrownBy(()->turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic rollback")).isInstanceOf(DataAccessException.class);
        // 核对会话持久化消息数量，确认幂等重放或失败拒绝未重复写入消息。
        assertThat(count(fixture.no())).isZero();assertThat(states.read(fixture.no(),OWNER)).isEqualTo(fixture.state());
        // 断言数据库事实：统计导购轮次提交记录的匹配记录数，用持久化事实检查成功、回滚或重复写入。
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ai_guide_turn_commit WHERE session_id=?",Integer.class,fixture.id())).isZero();
        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE guide_turn_fault SET block_insert=0 WHERE id=1");
        // 调用真实应用服务取得重试后的提交结果，后续检查状态推进、归属与幂等结果。
        var retried=turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic rollback");
        // 核对会话持久化消息数量，确认幂等重放或失败拒绝未重复写入消息。
        assertThat(retried.snapshot().guideRound()).isEqualTo(1);assertThat(count(fixture.no())).isEqualTo(2);
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case","SQL trigger fault after two inserts rolls back SQL and leaves Redis unchanged; exact retry succeeds","retryMessages",2));
    }

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(60)
    // 验证 Redis 已写入而 SQL 确认失败后，可对账恢复且不重复推进轮次或续期。
    void lostSqlAcknowledgementAfterRedisWriteReconcilesWithoutIncrementOrTtlRenewal(){
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        var fixture=session(OWNER);String id=UUID.randomUUID().toString();
        // 调用真实应用服务取得待投影轮次提交，后续检查状态推进、归属与幂等结果。
        var prepared=transactions.prepare(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic acknowledgement");
        // 断言导购提交的投影状态符合预期，区分待对账、已应用和已替代结果。
        assertThat(prepared.projectionStatus()).isEqualTo(GuideTurnCommit.ProjectionStatus.PENDING);
        // 核对会话持久化消息数量，确认幂等重放或失败拒绝未重复写入消息。
        assertThat(statesRaw(fixture.id()).guideRound()).isZero();assertThat(count(fixture.no())).isEqualTo(2);
        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE guide_turn_fault SET block_update=1 WHERE id=1");
        // 断言该操作被拒绝或失败并抛出 DataAccessException，验证异常路径不会按成功处理。
        assertThatThrownBy(()->transactions.project(fixture.no(),OWNER,id)).isInstanceOf(DataAccessException.class);
        // 核对导购状态服务Raw与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(statesRaw(fixture.id()).guideRound()).isEqualTo(1);assertThat(status(prepared.id())).isEqualTo("PENDING");
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        long ttl=redis.getExpire(key(fixture.id()),TimeUnit.MILLISECONDS);
        // Reordering JSON fields and decimal representation simulates another process/serializer; do not compare raw bytes.
        // 读取或操作当前场景的 Redis 状态，核对缓存、限流或导购投影结果。
        String raw=redis.opsForValue().get(key(fixture.id()));
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 解析 JSON 并保存解析后的 JSON 节点，供后续读取业务字段或构造断言。
            var node=JSON.readTree(raw);var reordered=JSON.createObjectNode();
            // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
            reordered.set("initialized",node.path("initialized"));reordered.set("guideSlots",node.path("guideSlots"));
            // 更新测试状态或配置字段，构造下一业务步骤的输入与故障条件。
            reordered.set("guideRound",node.path("guideRound"));reordered.set("revision",node.path("revision"));
            // 直接设置 Redis 测试值，构造计数、状态损坏或过期等可控输入。
            redis.opsForValue().set(key(fixture.id()),JSON.writeValueAsString(reordered),Duration.ofMillis(ttl));
        // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
        }catch(Exception ex){throw new AssertionError(ex);}
        // 切换数据库故障开关，在指定写入或审计边界触发可控失败。
        jdbc.update("UPDATE guide_turn_fault SET block_update=0 WHERE id=1");
        // 调用真实应用服务取得故障恢复后的结果，后续检查状态推进、归属与幂等结果。
        var recovered=turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic acknowledgement");
        // 断言导购提交的投影状态符合预期，区分待对账、已应用和已替代结果。
        assertThat(recovered.id()).isEqualTo(prepared.id());assertThat(recovered.projectionStatus()).isEqualTo(GuideTurnCommit.ProjectionStatus.APPLIED);
        // 核对会话持久化消息数量，确认幂等重放或失败拒绝未重复写入消息。
        assertThat(states.read(fixture.no(),OWNER).guideRound()).isEqualTo(1);assertThat(count(fixture.no())).isEqualTo(2);
        // 断言 Redis 剩余 TTL 在允许范围内，检查状态或预算未被无限续期。
        assertThat(redis.getExpire(key(fixture.id()),TimeUnit.MILLISECONDS)).isLessThanOrEqualTo(ttl);
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case","Redis written before SQL acknowledgement fault; durable replay applies once without TTL renewal","messages",2,"round",1));
    }

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(60)
    // 验证 Redis 故障留下的持久化待投影提交在后续状态操作前被恢复。
    void durablePendingAdmissionRecoversAfterRedisOutageBeforeAnyStateEdit(){
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        var fixture=session(OWNER);String id=UUID.randomUUID().toString();
        // 调用真实应用服务取得待投影轮次提交，后续检查状态推进、归属与幂等结果。
        var prepared=transactions.prepare(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic Redis outage");
        // 暂停真实依赖容器，制造连接仍存在但请求无法完成的服务故障。
        var docker=DockerClientFactory.instance().client();docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        // 调用服务并核对指定业务错误码，验证冲突、撤权或依赖故障按契约拒绝。
        try {code(()->transactions.project(fixture.no(),OWNER,id),ErrorCode.DEPENDENCY_UNAVAILABLE);}
        // 始终恢复被暂停的依赖容器，让后续步骤检查恢复能力。
        finally{docker.unpauseContainerCmd(REDIS.getContainerId()).exec();}
        // 核对会话持久化消息数量，确认幂等重放或失败拒绝未重复写入消息。
        assertThat(status(prepared.id())).isEqualTo("PENDING");assertThat(count(fixture.no())).isEqualTo(2);
        // Reset must reconcile first; the old revision cannot silently erase a committed admission.
        // 清除本场景安装的 Mockito 探针，恢复真实 Bean 的正常调用行为。
        code(()->states.reset(fixture.no(),OWNER,fixture.state().revision()),ErrorCode.STATE_CONFLICT);
        // 核对当前业务状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        var current=states.read(fixture.no(),OWNER);assertThat(current.guideRound()).isEqualTo(1);
        // 清除本场景安装的 Mockito 探针，恢复真实 Bean 的正常调用行为。
        var reset=states.reset(fixture.no(),OWNER,current.revision());assertThat(reset.guideRound()).isZero();
        // 调用真实应用服务取得重放，后续检查状态推进、归属与幂等结果。
        var replay=turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic Redis outage");
        // 核对重放与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(replay.id()).isEqualTo(prepared.id());assertThat(states.read(fixture.no(),OWNER)).isEqualTo(reset);
        // 核对会话持久化消息数量，确认幂等重放或失败拒绝未重复写入消息。
        assertThat(count(fixture.no())).isEqualTo(2);
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case","paused Redis fails closed; state read/reset reconcile; historical retry cannot restore state after reset","messages",2));
    }

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(60)
    // 验证过期导购状态或意图被替代后，旧提交不会使其复活。
    void expiredStateOrIntentIsSupersededWithoutResurrection()throws Exception{
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        var fixture=session(OWNER);String id=UUID.randomUUID().toString();
        // 调用真实应用服务取得待投影轮次提交，后续检查状态推进、归属与幂等结果。
        var prepared=transactions.prepare(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic expiry");
        // 在有界轮询或时间边界场景中短暂等待，给真实依赖或服务端窗口留出变化时间。
        redis.expire(key(fixture.id()),Duration.ofMillis(100));Thread.sleep(200);
        // 核对导购状态服务与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(states.read(fixture.no(),OWNER)).isEqualTo(GuideStateSnapshot.missing());
        // 核对状态与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(status(prepared.id())).isEqualTo("SUPERSEDED");
        // 调用真实应用服务取得重放，后续检查状态推进、归属与幂等结果。
        var replay=turns.commit(fixture.no(),OWNER,id,fixture.state().revision(),"Synthetic expiry");
        // 断言导购提交的投影状态符合预期，区分待对账、已应用和已替代结果。
        assertThat(replay.projectionStatus()).isEqualTo(GuideTurnCommit.ProjectionStatus.SUPERSEDED);
        // 核对导购状态服务与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(states.read(fixture.no(),OWNER)).isEqualTo(GuideStateSnapshot.missing());
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        var other=session(OWNER);String otherId=UUID.randomUUID().toString();
        // 调用真实应用服务取得expired，后续检查状态推进、归属与幂等结果。
        var expired=transactions.prepare(other.no(),OWNER,otherId,other.state().revision(),"Synthetic intent deadline");
        // 直接改变导购轮次提交记录的测试状态，构造并发修改、过期或业务前提变化。
        jdbc.update("UPDATE ai_guide_turn_commit SET expires_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE id=?",expired.id());
        // 核对导购状态服务与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(states.read(other.no(),OWNER)).isEqualTo(other.state());assertThat(status(expired.id())).isEqualTo("SUPERSEDED");
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case","expired Redis state and expired intent both superseded without rewriting cache","resurrected",false));
    }

    // 为场景设置运行时限，防止故障或并发等待无限阻塞。
    @Test @Timeout(60)
    // 验证当前会话归属与并发修订号共同约束导购轮次准入。
    void currentOwnershipAndConcurrentRevisionFenceAdmission()throws Exception{
        // 定义本场景会话所有者，以用户 ID 或访客身份约束会话读写。
        var fixture=session(OWNER);var other=new ConversationOwner(931002L,null);
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        code(()->turns.commit(fixture.no(),other,UUID.randomUUID().toString(),fixture.state().revision(),"Other owner"),ErrorCode.ACCESS_DENIED);
        // 创建测试专用执行器，运行并发请求、独立撤权或合成服务商任务。
        var executor=Executors.newFixedThreadPool(2);
        // 进入可能触发拒绝或依赖故障的操作区间，后续负责验证异常并恢复夹具。
        try {
            // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
            Callable<Boolean> attempt=()->{try {turns.commit(fixture.no(),OWNER,UUID.randomUUID().toString(),fixture.state().revision(),"Synthetic race");return true;}
                // 捕获调用异常并转换为状态断言、测试失败或恢复检查的诊断依据。
                catch(ApiException ex){assertThat(ex.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT);return false;}};
            // 保存one，供后续步骤读取、传递或核对本次业务结果。
            var one=executor.submit(attempt);var two=executor.submit(attempt);
            // 核对列表的完整内容及顺序，避免重复、遗漏或跨范围数据混入。
            assertThat(List.of(one.get(),two.get())).containsExactlyInAnyOrder(true,false);
        // 无论场景是否成功都关闭执行器，释放测试线程。
        }finally{executor.shutdownNow();}
        // 核对会话持久化消息数量，确认幂等重放或失败拒绝未重复写入消息。
        assertThat(count(fixture.no())).isEqualTo(2);
        // 生成新的请求或幂等标识，隔离本轮操作并与重复请求对照。
        var guest=new ConversationOwner(null,new byte[32]);var owned=session(guest);String id=UUID.randomUUID().toString();
        // 调用真实应用服务取得待投影的提交，后续检查状态推进、归属与幂等结果。
        var pending=transactions.prepare(owned.no(),guest,id,owned.state().revision(),"Synthetic guest before claim");
        // 把访客会话认领给当前用户，使旧访客身份及正在生成的旧工作失效。
        conversations.claimSession(owned.no(),guest,OWNER);
        // 调用服务并核对指定业务错误码，验证冲突、撤权或依赖故障按契约拒绝。
        code(()->transactions.project(owned.no(),guest,id),ErrorCode.RESOURCE_NOT_FOUND);
        // 调用服务并核对指定业务错误码，验证冲突、撤权或依赖故障按契约拒绝。
        code(()->transactions.project(owned.no(),OWNER,id),ErrorCode.RESOURCE_NOT_FOUND);
        // 核对导购状态服务与预期一致，检查业务状态或持久化结果是否按约定变化。
        assertThat(states.read(owned.no(),OWNER)).isEqualTo(GuideStateSnapshot.missing());assertThat(status(pending.id())).isEqualTo("PENDING");
        // 记录本次场景名称、HTTP 状态或观测事实，便于最终报告追溯。
        observations.add(Map.of("case","concurrent different requests admit one; guest claim does not transfer pending intent or state","raceMessages",2));
    }

    // 封装会话夹具的业务调用与数据读取，供场景组合真实接口并检查响应。
    private Fixture session(ConversationOwner owner){
        // 调用真实应用服务取得会话夹具，后续检查状态推进、归属与幂等结果。
        var session=conversations.createSession(owner,null,"Synthetic guide turn");
        // 调用真实应用服务取得业务状态快照，后续检查状态推进、归属与幂等结果。
        var state=states.replaceSlots(session.sessionNo(),owner,null,new GuideSlots("7",new BigDecimal("50.00"),new BigDecimal("120.00"),"commute",Map.of("color","black","size","small"),List.of("Excluded"),true));
        // 返回本场景构造的不可变输入或夹具，绑定当前用户、状态与依赖。
        return new Fixture(session.id(),session.sessionNo(),state);
    }
    // 查询记录数量的当前事实，验证拒绝、回滚或幂等处理没有产生额外副作用。
    private int count(String sessionNo){return jdbc.queryForObject("SELECT COUNT(*) FROM ai_chat_message m JOIN ai_chat_session s ON s.id=m.session_id WHERE s.session_no=?",Integer.class,sessionNo);}
    // 读取或变更目标业务状态，核对授权、期望版本与持久化结果。
    private String status(long id){return jdbc.queryForObject("SELECT projection_status FROM ai_guide_turn_commit WHERE id=?",String.class,id);}
    // 构造幂等或缓存键，让本场景请求或 Redis 检查绑定到指定业务对象。
    private String key(long sessionId){return "smart-mall:rag:guide:v1:"+sessionId+":"+HexFormat.of().formatHex(GuideTurnCommit.ownerHash(OWNER));}
    // 直接读取原始导购状态，避免服务层对账掩盖故障边界的实际 Redis 值。
    private GuideStateSnapshot statesRaw(long sessionId){try{return JSON.readValue(redis.opsForValue().get(key(sessionId)),GuideStateSnapshot.class);}catch(Exception ex){throw new AssertionError(ex);}}
    // 核对消息保存的请求标识、轮次或历史证据，确认后续状态转换不改写快照。
    private void snapshot(String messageNo,int round,String requestId)throws Exception{
        // 查询聊天消息的实际数据，供接口结果或业务状态断言使用。
        var metadata=JSON.readTree(jdbc.queryForObject("SELECT metadata_json FROM ai_chat_message WHERE message_no=?",String.class,messageNo));
        // 核对 JSON 中的导购轮次 / 导购轮次标识，确认实际业务数据符合本场景的期望值。
        assertThat(metadata.path("guideRound").asInt()).isEqualTo(round);assertThat(metadata.path("guideTurnId").asText()).isEqualTo(requestId);
        // 核对 JSON 中的导购修订号，确认实际业务数据符合本场景的期望值。
        assertThat(metadata.path("guideRevision").asText()).matches("[0-9a-f-]{36}");
        // 核对 JSON 中的导购Slots / specs / color，确认实际业务数据符合本场景的期望值。
        assertThat(metadata.path("guideSlots").path("specs").path("color").asText()).isEqualTo("black");
    }
    // 运行给定操作并断言业务错误码，验证服务层拒绝而非通用异常。
    private void code(Runnable action,ErrorCode code){assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,ex->assertThat(ex.errorCode()).isEqualTo(code));}
    // 收集消息与提交快照的数据库证据，供统一验收核对事务和幂等结果。
    @AfterAll static void evidence()throws Exception{
        // 创建校验报告的父目录，使后续 JSON 证据可以落盘。
        Path output=Path.of("target/gates/guide-turn-commit.json");Files.createDirectories(output.toAbsolutePath().getParent());
        // 将时间、请求轨迹、业务事实和场景限制写成可读 JSON 校验报告。
        JSON.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("scope","Internal SQL message admission, immutable guide snapshot and post-commit Redis projection; synthetic MySQL/Redis only",
                "limitations","No public guide chat admission, generation, answer completion, candidate search, HTTP idempotency or background projection scheduler; rounds count admitted user turns including failed/cancelled work",
                "observations",observations));
    }
    // 把本场景相关标识与状态封装为不可变夹具，便于并发步骤共享。
    record Fixture(long id,String no,GuideStateSnapshot state){}
}
