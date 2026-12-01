// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.*;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.ErrorCode;
// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入时间类型，统一 UTC 事实时间或计算受限有效期。
import java.time.*;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Locale;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Objects;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import org.springframework.dao.DataAccessException;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.TransactionException;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Isolation;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Propagation;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Transactional;

/** Holds the current session ownership row lock only across a short Redis operation, never a provider call. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 在归属行锁内读取或比较更新 Redis 导购状态，重置与轮次推进均检查版本。
public class GuideStateService {
    // 保存会话归属与行锁仓储。
    private final RagConversationRepository sessions;
    // 保存本服务使用的状态或配额存储。
    private final GuideStateStore store;
    // 保存本服务的受限运行配置。
    private final GuideStateProperties properties;
    // 保存可注入的时钟。
    private final Clock clock;
    // 保存已提交导购意图的投影协调器。
    private final GuideTurnProjectionService projections;
    // 保存当前登录主体提供器。
    private final CurrentPrincipalProvider principals;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideStateService(RagConversationRepository sessions, GuideStateStore store, GuideStateProperties properties,
            Clock clock, GuideTurnProjectionService projections, CurrentPrincipalProvider principals) {
        // 装配会话归属与行锁仓储、本服务使用的状态或配额存储、本服务的受限运行配置、可注入的时钟、已提交导购意图的投影协调器。
        this.sessions=sessions;this.store=store;this.properties=properties;this.clock=clock;this.projections=projections;
        // 装配当前登录主体提供器。
        this.principals=principals;
    }
    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 在当前归属行锁保护下协调投影并读取导购状态。
    public GuideStateSnapshot read(String sessionNo, ConversationOwner owner) {
        // 要求调用方携带可用的会话归属凭据。
        requireOwner(owner);
        // 读取规范化后的会话外部编号，作为本轮后续校验和返回的依据。
        String no = parseSessionNo(sessionNo);
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 读取当前归属的导购状态，后续更新必须匹配其版本。
            return store.read(ownedSession(no, owner).id(), owner);
        }
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
            var found = sessions.findOwnedActiveSessionForUpdate(no, owner, now());
            // 当前归属下未找到有效会话，复核权限后返回不存在错误。
            if (found.isEmpty()) {
                // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                recheck(actor);
                // 当前归属下没有有效会话，不暴露其他归属的数据。
                throw sessionNotFound();
            }
            // 读取已授权且有效的会话；当前分支已确认目标存在。
            var session = found.get();
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 先协调已提交但尚未投影的导购意图，使后续读写基于最新状态。
            projections.reconcile(session, owner);
            // 读取当前归属的导购状态，后续更新必须匹配其版本。
            GuideStateSnapshot snapshot = store.read(session.id(), owner);
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 返回不可变的历史或状态快照。
            return snapshot;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw guideStateUnavailable();
        }
    }
    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 以预期版本原子替换偏好，保持当前导购轮次。
    public GuideStateSnapshot replaceSlots(String sessionNo, ConversationOwner owner, String expectedRevision, GuideSlots slots) {
        // 要求调用方携带可用的会话归属凭据。
        requireOwner(owner);
        // 将当前校验、权限或依赖失败转换为统一接口错误。
        if (slots==null) throw new ApiException(ErrorCode.VALIDATION_FAILED,"guideSlots is required.");
        // 读取规范化后的会话外部编号，作为本轮后续校验和返回的依据。
        String no = parseSessionNo(sessionNo);
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 读取已授权且有效的会话，作为本轮后续校验和返回的依据。
            var session=ownedSession(no,owner);
            // 在更新前核对客户端预期版本，避免旧页面覆盖新偏好。
            var current=current(session,owner,expectedRevision);
            // 以原子比较更新协调版本或一次性标记，避免竞争覆盖。
            return store.compareAndSet(session.id(),owner,expectedRevision,slots,current.guideRound(),ttl(session));
        }
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
            var found = sessions.findOwnedActiveSessionForUpdate(no, owner, now());
            // 当前归属下未找到有效会话，复核权限后返回不存在错误。
            if (found.isEmpty()) {
                // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                recheck(actor);
                // 当前归属下没有有效会话，不暴露其他归属的数据。
                throw sessionNotFound();
            }
            // 读取已授权且有效的会话；当前分支已确认目标存在。
            var session = found.get();
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 先协调已提交但尚未投影的导购意图，使后续读写基于最新状态。
            projections.reconcile(session, owner);
            // 核对当前偏好版本，只有与客户端预期一致才可更新。
            var current = current(session, owner, expectedRevision);
            // 以原子比较更新协调版本或一次性标记，避免竞争覆盖。
            GuideStateSnapshot next = store.compareAndSet(
                    session.id(), owner, expectedRevision, slots, current.guideRound(), ttl(session));
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 返回准备提交的新状态。
            return next;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw guideStateReplaceUnavailable();
        }
    }
    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 以预期版本原子清空全部偏好并将导购轮次归零。
    public GuideStateSnapshot reset(String sessionNo, ConversationOwner owner, String expectedRevision) {
        // 要求调用方携带可用的会话归属凭据。
        requireOwner(owner);
        // 读取规范化后的会话外部编号，作为本轮后续校验和返回的依据。
        String no = parseSessionNo(sessionNo);
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 读取已授权且有效的会话，作为本轮后续校验和返回的依据。
            var session=ownedSession(no,owner);
            // 在更新前核对客户端预期版本，避免旧页面覆盖新偏好。
            current(session,owner,expectedRevision);
            // 以原子比较更新协调版本或一次性标记，避免竞争覆盖。
            return store.compareAndSet(session.id(),owner,expectedRevision,GuideSlots.empty(),0,ttl(session));
        }
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
            var found = sessions.findOwnedActiveSessionForUpdate(no, owner, now());
            // 当前归属下未找到有效会话，复核权限后返回不存在错误。
            if (found.isEmpty()) {
                // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                recheck(actor);
                // 当前归属下没有有效会话，不暴露其他归属的数据。
                throw sessionNotFound();
            }
            // 读取已授权且有效的会话；当前分支已确认目标存在。
            var session = found.get();
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 先协调已提交但尚未投影的导购意图，使后续读写基于最新状态。
            projections.reconcile(session, owner);
            // 核对当前偏好版本，只有与客户端预期一致才可更新。
            current(session, owner, expectedRevision);
            // 以原子比较更新协调版本或一次性标记，避免竞争覆盖。
            GuideStateSnapshot next = store.compareAndSet(
                    session.id(), owner, expectedRevision, GuideSlots.empty(), 0, ttl(session));
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 返回准备提交的新状态。
            return next;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw guideStateResetUnavailable();
        }
    }
    /** Legacy state-only advance. Message admission must use GuideTurnCommitService instead. */
    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 旧版状态推进入口：校验上限后更新偏好并增加轮次，不承担消息准入。
    public GuideStateSnapshot advance(String sessionNo, ConversationOwner owner, String expectedRevision, GuideSlots slots) {
        // 要求调用方携带可用的会话归属凭据。
        requireOwner(owner);
        // 将当前校验、权限或依赖失败转换为统一接口错误。
        if (slots==null) throw new ApiException(ErrorCode.VALIDATION_FAILED,"guideSlots is required.");
        // 读取规范化后的会话外部编号，作为本轮后续校验和返回的依据。
        String no = parseSessionNo(sessionNo);
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 读取已授权且有效的会话，作为本轮后续校验和返回的依据。
            var session=ownedSession(no,owner);
            // 在更新前核对客户端预期版本，避免旧页面覆盖新偏好。
            var current=current(session,owner,expectedRevision);
            // 将当前校验、权限或依赖失败转换为统一接口错误；将当前版本或生成权已变化的情况作为状态冲突处理。
            if (current.guideRound()>=properties.maxRounds()) throw new ApiException(ErrorCode.STATE_CONFLICT,"Guide round limit reached; reset is required.");
            // 以原子比较更新协调版本或一次性标记，避免竞争覆盖。
            return store.compareAndSet(session.id(),owner,expectedRevision,slots,current.guideRound()+1,ttl(session));
        }
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
            var found = sessions.findOwnedActiveSessionForUpdate(no, owner, now());
            // 当前归属下未找到有效会话，复核权限后返回不存在错误。
            if (found.isEmpty()) {
                // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                recheck(actor);
                // 当前归属下没有有效会话，不暴露其他归属的数据。
                throw sessionNotFound();
            }
            // 读取已授权且有效的会话；当前分支已确认目标存在。
            var session = found.get();
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 先协调已提交但尚未投影的导购意图，使后续读写基于最新状态。
            projections.reconcile(session, owner);
            // 核对当前偏好版本，只有与客户端预期一致才可更新。
            var current = current(session, owner, expectedRevision);
            // 将当前校验、权限或依赖失败转换为统一接口错误；将当前版本或生成权已变化的情况作为状态冲突处理。
            if (current.guideRound()>=properties.maxRounds()) throw new ApiException(ErrorCode.STATE_CONFLICT,"Guide round limit reached; reset is required.");
            // 以原子比较更新协调版本或一次性标记，避免竞争覆盖。
            GuideStateSnapshot next = store.compareAndSet(
                    session.id(), owner, expectedRevision, slots, current.guideRound()+1, ttl(session));
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 返回准备提交的新状态。
            return next;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw guideStateAdvanceUnavailable();
        }
    }
    // 核对当前导购状态的版本或提交快照，阻止旧偏好继续参与写入和生成。
    private GuideStateSnapshot current(ChatSession session, ConversationOwner owner, String revision) {
        // 预期版本若提供必须为小写 UUID 格式，随后仍须与存储版本相同。
        if (revision!=null && !revision.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
            // 将当前校验、权限或依赖失败转换为统一接口错误。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid expectedRevision.");
        }
        // 读取当前归属的导购状态，后续更新必须匹配其版本。
        var current=store.read(session.id(),owner);
        // 将当前校验、权限或依赖失败转换为统一接口错误；将当前版本或生成权已变化的情况作为状态冲突处理。
        if (!Objects.equals(current.revision(),revision)) throw new ApiException(ErrorCode.STATE_CONFLICT,"Guide state changed; read the current revision.");
        // 返回当前受版本保护的状态。
        return current;
    }
    // 校验归属并规范化外部会话编号。
    private ChatSession owned(String value, ConversationOwner owner) {
        // 要求调用方携带可用的会话归属凭据。
        requireOwner(owner);
        // 规范化外部编号后按当前归属锁定有效会话。
        return ownedSession(parseSessionNo(value), owner);
    }
    // 按归属获取仍有效的会话并锁定，必要时协调已提交的导购投影。
    private ChatSession ownedSession(String no, ConversationOwner owner) {
        // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
        var session=sessions.findOwnedActiveSessionForUpdate(no,owner,now())
                .orElseThrow(this::sessionNotFound);
        // 先协调已提交但尚未投影的导购意图，使后续读写基于最新状态。
        projections.reconcile(session,owner);
        // 返回已授权且有效的会话。
        return session;
    }
    // 拒绝缺少会话归属凭据的调用。
    private void requireOwner(ConversationOwner owner) {
        // 缺少归属证明时立即拒绝，禁止无身份会话读写。
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
    }
    // 规范化并验证外部会话编号，拒绝不符合 ULID 字符格式的值。
    private String parseSessionNo(String value) {
        // 根据当前是否提供有效值选择规范化后的会话外部编号，保留缺省或降级语义。
        String no=value==null?"":value.strip().toUpperCase(Locale.ROOT);
        // 将当前校验、权限或依赖失败转换为统一接口错误。
        if (!no.matches("[0-9A-HJKMNP-TV-Z]{26}")) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid sessionId.");
        // 返回规范化后的会话外部编号。
        return no;
    }
    // 将可注入时钟转换为数据库使用的 UTC 时间。
    private LocalDateTime now() {
        // 统一以 UTC 时间写入数据库事实，避免服务器时区影响。
        return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC);
    }
    // 读取当前登录主体并查询其现行会话管理权限，依赖失败时拒绝访问。
    private long authorize() {
        // 从当前认证上下文取得登录主体，不接受请求中自报的用户 ID。
        long actor = principals.current().filter(principal -> principal.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            // 查询当前数据库权限，禁止失去助手会话管理权限的用户继续操作。
            if (!sessions.canManageOwnSession(actor)) {
                // 拒绝当前主体无权管理的会话操作。
                throw denied();
            }
            // 返回从当前认证主体读取的用户 ID。
            return actor;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException exception) {
            // 将当前校验、权限或依赖失败转换为统一接口错误；把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Assistant session permission is currently unavailable.");
        }
    }
    // 重新确认当前主体与权限，避免操作期间的权限变化被忽略。
    private void recheck(long actor) {
        // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
        if (authorize() != actor) {
            // 拒绝当前主体无权管理的会话操作。
            throw denied();
        }
    }
    // 创建当前用户缺少助手会话管理权限的拒绝错误。
    private ApiException denied() {
        // 构建权限不足的明确接口错误，不暴露其他会话事实。
        return new ApiException(ErrorCode.ACCESS_DENIED,
                "Current customer assistant session permission is required.");
    }
    // 创建当前归属下会话不存在或已失效的错误。
    private ApiException sessionNotFound() {
        // 构建当前归属下目标不存在或已过期的明确错误。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Conversation session was not found.");
    }
    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException guideStateUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide state is currently unavailable.");
    }
    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException guideStateReplaceUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide state replace is currently unavailable.");
    }
    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException guideStateResetUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide state reset is currently unavailable.");
    }
    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException guideStateAdvanceUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide state advance is currently unavailable.");
    }
    // 将导购有效期限制在配置上限与会话剩余寿命以内，已过期会话直接拒绝。
    private Duration ttl(ChatSession session) {
        // 会话未设置更早到期时使用配置的导购有效期。
        if (session.expiresAt()==null) return properties.stateTtl();
        // 计算有效期剩余时长，不延长原有会话或提交寿命。
        var remaining=Duration.between(clock.instant(),session.expiresAt().toInstant(ZoneOffset.UTC));
        // 将当前校验、权限或依赖失败转换为统一接口错误。
        if (remaining.toMillis()<=0) throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Conversation session was not found.");
        // 采用会话剩余时间和导购有效期上限中较短的一项。
        return remaining.compareTo(properties.stateTtl())<0?remaining:properties.stateTtl();
    }
}
