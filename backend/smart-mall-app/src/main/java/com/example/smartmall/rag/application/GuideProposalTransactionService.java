// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入商品目录能力，映射用户标签并复核当前商品事实。
import com.example.smartmall.catalog.application.GuideCatalogConfirmationService;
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

/** Short owner-locked confirmation boundary. No model calls and no claim of a MySQL/Redis distributed transaction. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 在短事务和会话行锁内检查、签发或确认偏好提案，并复核目录指纹与当前权限。
public class GuideProposalTransactionService {
    // 保存会话归属与行锁仓储。
    private final RagConversationRepository sessions;
    // 保存短期导购状态存储。
    private final GuideStateStore states;
    // 保存导购提案存储。
    private final GuideProposalStore proposals;
    // 保存当前商品目录映射与复核服务。
    private final GuideCatalogConfirmationService catalog;
    // 保存本服务的受限运行配置。
    private final GuideStateProperties properties;
    // 保存可注入的时钟。
    private final Clock clock;
    // 保存已提交导购意图的投影协调器。
    private final GuideTurnProjectionService projections;
    // 保存当前登录主体提供器。
    private final CurrentPrincipalProvider principals;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public GuideProposalTransactionService(RagConversationRepository sessions, GuideStateStore states,
            GuideProposalStore proposals, GuideCatalogConfirmationService catalog, GuideStateProperties properties,
            Clock clock, GuideTurnProjectionService projections, CurrentPrincipalProvider principals) {
        // 装配会话归属与行锁仓储、短期导购状态存储、导购提案存储、当前商品目录映射与复核服务、本服务的受限运行配置、可注入的时钟。
        this.sessions=sessions;this.states=states;this.proposals=proposals;this.catalog=catalog;this.properties=properties;this.clock=clock;
        // 装配已提交导购意图的投影协调器、当前登录主体提供器。
        this.projections=projections;this.principals=principals;
    }
    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 在短事务内检查当前归属与预期导购版本，不调用模型。
    public void check(String sessionNo,ConversationOwner owner,String revision) {
        // 在不读取模型或搜索依赖的短事务内完成归属与版本检查。
        readAuthorized(sessionNo,owner,revision);
    }
    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 在会话行锁保护下读取已授权且版本一致的导购快照。
    public GuideStateSnapshot snapshot(String sessionNo,ConversationOwner owner,String revision) {
        // 返回在归属锁、权限和版本校验之后读取的状态快照。
        return readAuthorized(sessionNo,owner,revision);
    }
    // 验证登录主体或游客归属，协调待投影记录后检查请求版本。
    private GuideStateSnapshot readAuthorized(String sessionNo,ConversationOwner owner,String revision) {
        // 缺少归属证明时立即拒绝，禁止无身份会话读写。
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        // 读取规范化后的会话外部编号，作为本轮后续校验和返回的依据。
        String no = parseSessionNo(sessionNo);
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 返回与客户端预期版本一致的当前归属状态。
            return current(ownedSession(no,owner),owner,revision);
        }
        try {
            // 读取从当前认证主体读取的用户 ID，作为本轮后续校验和返回的依据。
            long actor = requireActor();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) throw denied();
            // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
            var found = sessions.findOwnedActiveSessionForUpdate(no,owner,now());
            // 当前归属下没有有效会话，不暴露其他归属的数据。
            if (found.isEmpty()) throw sessionNotFound();
            // 读取已授权且有效的会话；当前分支已确认目标存在。
            var session = found.get();
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 先协调已提交但尚未投影的导购意图，使后续读写基于最新状态。
            projections.reconcile(session,owner);
            // 返回与客户端预期版本一致的当前归属状态。
            return current(session,owner,revision);
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw snapshotUnavailable();
        }
    }
    // 获取有效登录主体，缺少认证或主体 ID 非正数时拒绝。
    private long requireActor() {
        // 从当前认证上下文取得登录主体，不接受请求中自报的用户 ID。
        return principals.current().filter(principal -> principal.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
    }
    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 在归属锁内再次复核版本与权限，再签发有有效期的偏好提案。
    public GuideProposalStore.Issued issue(String sessionNo,ConversationOwner owner,String revision,
            GuideSlotMappingService.Result mapped) {
        // 缺少归属证明时立即拒绝，禁止无身份会话读写。
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        // 读取规范化后的会话外部编号，作为本轮后续校验和返回的依据。
        String no = parseSessionNo(sessionNo);
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 游客仍需当前归属和版本一致后才签发提案。
            return issueOwned(ownedSession(no,owner),owner,revision,mapped);
        }
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) throw denied();
            // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
            var found = sessions.findOwnedActiveSessionForUpdate(no,owner,now());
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
            projections.reconcile(session,owner);
            // 读取本轮已确认导购状态，作为本轮后续校验和返回的依据。
            GuideStateSnapshot state = current(session,owner,revision);
            // 读取已签发提案及剩余有效期，作为本轮后续校验和返回的依据。
            GuideProposalStore.Issued issued = writeProposal(session,owner,state,mapped);
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 返回已签发提案及剩余有效期。
            return issued;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw issueUnavailable();
        }
    }
    // 基于当前归属会话和版本签发提案。
    private GuideProposalStore.Issued issueOwned(ChatSession session,ConversationOwner owner,String revision,
            GuideSlotMappingService.Result mapped) {
        // 把已校验当前状态与映射结果交给提案存储。
        return writeProposal(session,owner,current(session,owner,revision),mapped);
    }
    // 只签发需要确认的有效映射结果，并保存当前目录指纹与来源。
    private GuideProposalStore.Issued writeProposal(ChatSession session,ConversationOwner owner,GuideStateSnapshot state,
            GuideSlotMappingService.Result mapped) {
        // 只允许需要确认且具有完整偏好的提案进入签发，其他映射结果直接报告冲突。
        if (!"REVIEW_REQUIRED".equals(mapped.outcome()) || !mapped.requiresConfirmation() || mapped.proposedSlots()==null) throw conflict();
        // 计算或核对当前目录指纹，目录变化时要求重新预览。
        var slots=mapped.proposedSlots();var fingerprint=stamp(slots);
        // 明确编辑提案不附模型版本，使用独立来源签发带有效期令牌。
        if("EXPLICIT_SLOT_EDIT".equals(mapped.proposalSource()))return proposals.issueExplicit(session.id(),owner,state,slots,fingerprint,ttl(session));
        // 把真实模板版本、目录指纹和有效期绑定到模型提取提案。
        return proposals.issue(session.id(),owner,state,slots,fingerprint,mapped.promptVersionId(),mapped.promptVersion(),ttl(session));
    }
    // 开启独立短事务，明确提交边界并隔离外层事务的回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 要求显式确认，检查提案令牌、归属、版本和目录指纹后原子应用偏好。
    public GuideStateSnapshot confirm(String sessionNo,ConversationOwner owner,String token,String revision,Boolean confirmed) {
        // 缺少归属证明时立即拒绝，禁止无身份会话读写。
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        // 必须显式提交确认值 true，预览本身不授予偏好写入权。
        if (!Boolean.TRUE.equals(confirmed)) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Explicit confirmation is required.");
        // 确认令牌与预期版本均须为有效 UUID，防止无效标识进入存储。
        if (!GuideProposal.uuid(token) || !GuideProposal.uuid(revision)) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid proposal token or expectedRevision.");
        // 读取规范化后的会话外部编号，作为本轮后续校验和返回的依据。
        String no = parseSessionNo(sessionNo);
        // 游客使用已有 Cookie 归属路径，登录用户另行复核当前数据库权限。
        if (owner.isGuest()) {
            // 游客确认沿用归属凭据，并校验令牌、版本与目录指纹。
            return confirmOwned(ownedSession(no,owner),owner,token,revision);
        }
        try {
            // 从当前认证主体读取用户 ID 并验证现行会话管理权限。
            long actor = authorize();
            // 认证主体必须与会话归属用户相同，缺失或不一致即拒绝。
            if (owner.userId() == null || actor != owner.userId()) throw denied();
            // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
            var found = sessions.findOwnedActiveSessionForUpdate(no,owner,now());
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
            projections.reconcile(session,owner);
            // 读取当前归属的确认提案，避免跨会话或跨身份使用令牌。
            var proposal=proposals.read(session.id(),owner,token);
            // 请求或提案版本必须与当前待操作状态相同，否则要求重新读取或预览。
            if (!revision.equals(proposal.expectedRevision())) throw conflict();
            // 读取当前归属的短期导购状态，供版本及快照核对。
            var state=states.read(session.id(),owner);
            // 重复确认时检查上次应用结果仍等于当前状态，避免旧提案覆盖新偏好。
            if (proposal.appliedState()!=null) {
                // 已应用提案只有仍等于当前状态时才能幂等返回，不能覆盖后续偏好。
                if (!proposal.appliedState().equals(state)) throw conflict();
                // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
                recheck(actor);
                // 返回本轮已确认导购状态。
                return state;
            }
            // 请求或提案版本必须与当前待操作状态相同，否则要求重新读取或预览。
            if (!revision.equals(state.revision())) throw conflict();
            // 计算或核对当前目录指纹，目录变化时要求重新预览；当前请求版本、幂等输入或目录事实不再匹配，要求重读或重建预览。
            if (!proposal.catalogFingerprint().equals(stamp(proposal.slots()))) throw conflict();
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 检查并原子应用提案，保留重复确认的幂等结果。
            GuideStateSnapshot next = proposals.apply(session.id(),owner,proposal,state,ttl(session));
            // 操作后再次查询主体与权限，发现变化即拒绝本次结果。
            recheck(actor);
            // 返回准备提交的新状态。
            return next;
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        } catch (DataAccessException | TransactionException exception) {
            // 当前数据库或事务操作失败，返回该操作专属的依赖不可用错误。
            throw confirmUnavailable();
        }
    }
    // 处理游客归属下的幂等确认；已应用结果必须仍等于当前状态。
    private GuideStateSnapshot confirmOwned(ChatSession session,ConversationOwner owner,String token,String revision) {
        // 读取当前归属的确认提案，避免跨会话或跨身份使用令牌。
        var proposal=proposals.read(session.id(),owner,token);
        // 请求或提案版本必须与当前待操作状态相同，否则要求重新读取或预览。
        if (!revision.equals(proposal.expectedRevision())) throw conflict();
        // 读取当前归属的短期导购状态，供版本及快照核对。
        var state=states.read(session.id(),owner);
        // 重复确认时检查上次应用结果仍等于当前状态，避免旧提案覆盖新偏好。
        if (proposal.appliedState()!=null) {
            // 已应用提案只有仍等于当前状态时才能幂等返回，不能覆盖后续偏好。
            if (!proposal.appliedState().equals(state)) throw conflict();
            // 返回本轮已确认导购状态。
            return state;
        }
        // 请求或提案版本必须与当前待操作状态相同，否则要求重新读取或预览。
        if (!revision.equals(state.revision())) throw conflict();
        // 计算或核对当前目录指纹，目录变化时要求重新预览；当前请求版本、幂等输入或目录事实不再匹配，要求重读或重建预览。
        if (!proposal.catalogFingerprint().equals(stamp(proposal.slots()))) throw conflict();
        // 检查并原子应用提案，保留重复确认的幂等结果。
        return proposals.apply(session.id(),owner,proposal,state,ttl(session));
    }
    // 获取当前分类、规格和品牌的目录指纹，无法确认时按状态冲突处理。
    private String stamp(GuideSlots slots) {
        // 复核分类、规格和排除品牌在当前目录中仍然有效。
        return catalog.fingerprint(slots.categoryId(),slots.specs(),slots.excludeBrands()).orElseThrow(this::conflict);
    }
    // 核对当前导购状态的版本或提交快照，阻止旧偏好继续参与写入和生成。
    private GuideStateSnapshot current(ChatSession session,ConversationOwner owner,String revision) {
        // 将当前校验、权限或依赖失败转换为统一接口错误。
        if (revision!=null && !GuideProposal.uuid(revision)) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid expectedRevision.");
        // 读取当前归属的短期导购状态，供版本及快照核对。
        var state=states.read(session.id(),owner);
        // 当前请求版本、幂等输入或目录事实不再匹配，要求重读或重建预览。
        if (!Objects.equals(state.revision(),revision)) throw conflict();
        // 返回本轮已确认导购状态。
        return state;
    }
    // 校验归属并规范化外部会话编号。
    private ChatSession owned(String value,ConversationOwner owner) {
        // 缺少归属证明时立即拒绝，禁止无身份会话读写。
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        // 规范化外部编号后按当前归属锁定有效会话。
        return ownedSession(parseSessionNo(value),owner);
    }
    // 按归属获取仍有效的会话并锁定，必要时协调已提交的导购投影。
    private ChatSession ownedSession(String no,ConversationOwner owner) {
        // 按当前归属锁定仍有效会话，串行化消息写入与归属变更。
        var session=sessions.findOwnedActiveSessionForUpdate(no,owner,now())
                .orElseThrow(this::sessionNotFound);
        // 先协调已提交但尚未投影的导购意图，使后续读写基于最新状态。
        projections.reconcile(session,owner);
        // 返回已授权且有效的会话。
        return session;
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
            // 拒绝当前主体无权管理的会话操作。
            if (!sessions.canManageOwnSession(actor)) throw denied();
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
        // 从当前认证主体读取用户 ID 并验证现行会话管理权限；拒绝当前主体无权管理的会话操作。
        if (authorize() != actor) throw denied();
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
    private ApiException confirmUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide proposal confirm is currently unavailable.");
    }
    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException issueUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide proposal issue is currently unavailable.");
    }
    // 把当前操作的数据库或事务故障映射为明确的依赖不可用错误。
    private ApiException snapshotUnavailable() {
        // 把数据库、缓存或模型依赖故障呈现为不可用，而非空成功。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide proposal snapshot is currently unavailable.");
    }
    // 将导购有效期限制在配置上限与会话剩余寿命以内，已过期会话直接拒绝。
    private Duration ttl(ChatSession session) {
        // 会话未设置更早到期时使用配置的导购有效期。
        if (session.expiresAt()==null) return properties.stateTtl();
        // 计算有效期剩余时长，不延长原有会话或提交寿命。
        var remaining=Duration.between(clock.instant(),session.expiresAt().toInstant(ZoneOffset.UTC));
        // 将当前校验、权限或依赖失败转换为统一接口错误。
        if (remaining.toMillis()<1) throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Conversation session was not found.");
        // 采用会话剩余时间和导购有效期上限中较短的一项。
        return remaining.compareTo(properties.stateTtl())<0?remaining:properties.stateTtl();
    }
    // 创建偏好版本、提案或目录状态已变化的冲突错误。
    private ApiException conflict() { return new ApiException(ErrorCode.STATE_CONFLICT,"Guide proposal or catalog changed; create a new preview."); }
}
