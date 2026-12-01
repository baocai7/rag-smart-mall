// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 KnowledgeChunkProvenance：知识索引写入、验证和读别名协作端口。
import com.example.smartmall.shared.indexing.KnowledgeChunkProvenance;
// 引入 KnowledgeVersionIndexVerificationPort：知识索引写入、验证和读别名协作端口。
import com.example.smartmall.shared.indexing.KnowledgeVersionIndexVerificationPort;
// 引入 CurrentPrincipal：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 TraceContext：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 TraceIdGenerator：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Clock：UTC 时间、时长和租约截止时间计算。
import java.time.Clock;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 ZoneOffset：UTC 时间、时长和租约截止时间计算。
import java.time.ZoneOffset;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 DataAccessException：DataAccessException 提供的类型或方法支持。
import org.springframework.dao.DataAccessException;
// 引入 TransactionException：Spring 事务边界与隔离控制。
import org.springframework.transaction.TransactionException;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

// 注册由 Spring 注入的业务服务。
@Service
// 核实显式确认、当前发布权限、源版本及 ES 片段快照，再原子发布、回滚或停用知识版本。
public class KnowledgeVersionPublicationService {
    // 声明或接收 repository：知识版本发布权限与生命周期仓储。
    private final KnowledgeVersionLifecycleRepository repository;
    // 声明 verification，承载当前方法或结果结构的对应业务数据。
    private final KnowledgeVersionIndexVerificationPort verification;
    // 声明或接收 clock：可替换的时间来源。
    private final Clock clock;
    // 声明或接收 traceIds：追踪标识生成器。
    private final TraceIdGenerator traceIds;

    // 构造KnowledgeVersionPublicationService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeVersionPublicationService(KnowledgeVersionLifecycleRepository repository,
            // 声明 verification，承载当前方法或结果结构的对应业务数据。
            KnowledgeVersionIndexVerificationPort verification, Clock clock, TraceIdGenerator traceIds) {
        // 保存构造依赖：知识版本发布权限与生命周期仓储。
        this.repository = repository;
        // 保存构造依赖：verification。
        this.verification = verification;
        // 保存构造依赖：可替换的时间来源。
        this.clock = clock;
        // 保存构造依赖：追踪标识生成器。
        this.traceIds = traceIds;
    }

    // 要求当前不在事务中，避免对象存储、向量或索引调用占用数据库长事务。
    @Transactional(propagation = Propagation.NEVER)
    // 验证当前发布授权、精确用户确认及 ES 全量片段后，委托短事务原子发布或回滚。
    public KnowledgeVersionActionResult publish(long versionId, int expectedSourceVersion,
            // 声明或接收 actor：当前操作身份；rollback：是否执行回滚发布；consent：用户对目标、操作及源版本的明确确认。
            CurrentPrincipal actor, boolean rollback, KnowledgeVersionActionConsent consent) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 检查操作身份、目标或持久租约是否满足当前动作要求。
            validate(versionId, expectedSourceVersion, actor);
            // 要求用户确认与本次目标版本、源版本和操作完全一致。
            requireConsent(consent,versionId,expectedSourceVersion,rollback?KnowledgeVersionActionConsent.Operation.ROLLBACK:KnowledgeVersionActionConsent.Operation.PUBLISH);
            // 检查当前登录身份及数据库实时管理或发布权限。
            authorize(actor);
            // 计算并保存 found（目标查询结果）：读取发布所需的版本、知识源乐观锁及已登记片段快照。
            var found = repository.findPublication(versionId);
            // 根据目标查询结果判断是否进入本分支（found.isEmpty())）。
            if (found.isEmpty()) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                recheck(actor);
                // 当前授权范围中未找到目标的业务错误。
                throw notFound();
            }
            // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
            recheck(actor);
            // 计算并保存 candidate（待处理候选快照）：打开私有对象输入流，调用者负责关闭。
            var candidate = found.get();
            // 知识源乐观锁版本必须与请求快照一致。
            if (candidate.sourceVersion() != expectedSourceVersion || !"ENABLED".equals(candidate.sourceStatus())
                    // 根据待处理候选快照判断是否进入本分支（!(rollback ? "DISABLED" : "INDEXING").equals(candidate.status())）；此项与上方条件共同决定是否允许继续。
                    || !(rollback ? "DISABLED" : "INDEXING").equals(candidate.status())
                    // 根据可读索引版本判断是否进入本分支（candidate.indexVersion() < 1 || candidate.chunkCount() < 1）；此项与上方条件共同决定是否允许继续。
                    || candidate.indexVersion() < 1 || candidate.chunkCount() < 1
                    // 根据知识片段数量判断是否进入本分支（candidate.chunkCount() > 10_000 || candidate.chunks().size() != candidate.chunkCount())）；此项与上方条件共同决定是否允许继续。
                    || candidate.chunkCount() > 10_000 || candidate.chunks().size() != candidate.chunkCount()) {
                // 当前状态、身份快照或并发版本不符合预期的冲突错误。
                throw conflict();
            }
            // 按明确的起止边界逐项遍历，检查当前页、字符、片段或向量下标。
            for (int i = 0; i < candidate.chunks().size(); i++) {
                // 片段序号必须连续且和全量向量结果匹配；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
                if (candidate.chunks().get(i).chunkNo() != i + 1) throw conflict();
            }
            // 声明 verified，承载当前方法或结果结构的对应业务数据。
            boolean verified;
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try {
                // 确认发生预期调用，确保本场景只发生预期副作用。
                verified = verification.verify(Long.toUnsignedString(candidate.sourceId()), Long.toUnsignedString(versionId),
                        // 传入待处理候选快照的可读索引版本，供当前对象映射或边界校验使用。
                        candidate.indexVersion(), candidate.chunks().stream().map(chunk -> new KnowledgeChunkProvenance(
                                // 传入当前知识片段的从 1 起的片段序号，供当前对象映射或边界校验使用。
                                chunk.chunkNo(), chunk.esDocumentId(), chunk.contentHash(), chunk.pageFrom(), chunk.pageTo())).toList());
            }
            // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
            catch (RuntimeException exception) {
                // 依赖故障，返回固定消息避免暴露内部细节。
                throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Knowledge index verification is temporarily unavailable.");
            }
            // 条件 !verified 决定当前分支；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
            if (!verified) throw conflict();
            // 返回核对当前状态后激活目标记录。
            return repository.activate(candidate, expectedSourceVersion, actor.userId(),
                    // 优先复用当前请求追踪标识，缺失时生成新标识用于审计关联。
                    traceId(), rollback, now(), consent);
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch (DataAccessException | TransactionException exception) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw unavailable();
        }
    }

    // 要求当前不在事务中，避免对象存储、向量或索引调用占用数据库长事务。
    @Transactional(propagation = Propagation.NEVER)
    // 核实显式确认、当前权限及乐观锁后停用生效版本。
    public KnowledgeVersionActionResult disable(long versionId, int expectedSourceVersion, CurrentPrincipal actor, KnowledgeVersionActionConsent consent) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 检查操作身份、目标或持久租约是否满足当前动作要求。
            validate(versionId, expectedSourceVersion, actor);
            // 要求用户确认与本次目标版本、源版本和操作完全一致。
            requireConsent(consent,versionId,expectedSourceVersion,KnowledgeVersionActionConsent.Operation.DISABLE);
            // 检查当前登录身份及数据库实时管理或发布权限。
            authorize(actor);
            // 计算并保存 found（目标查询结果）：读取发布所需的版本、知识源乐观锁及已登记片段快照。
            var found = repository.findPublication(versionId);
            // 根据目标查询结果判断是否进入本分支（found.isEmpty())）。
            if (found.isEmpty()) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                recheck(actor);
                // 当前授权范围中未找到目标的业务错误。
                throw notFound();
            }
            // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
            recheck(actor);
            // 返回核实显式确认、当前权限及乐观锁后停用生效版本。
            return repository.disable(versionId, expectedSourceVersion, actor.userId(), traceId(), now(), consent);
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch (DataAccessException | TransactionException exception) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw unavailable();
        }
    }

    // 要求用户确认与本次目标版本、源版本和操作完全一致。
    private void requireConsent(KnowledgeVersionActionConsent consent,long versionId,int expectedSourceVersion,KnowledgeVersionActionConsent.Operation operation){
        // 根据用户对目标、操作及源版本的明确确认判断是否进入本分支（consent==null）；条件触发则参数格式或边界不符合接口约定。
        if(consent==null)throw new ApiException(ErrorCode.VALIDATION_FAILED,"Explicit knowledge action confirmation is required.");
        // 要求明确确认中的目标、源版本和动作与本次请求完全一致。
        consent.requireMatches(versionId,expectedSourceVersion,operation);
    }
    // 检查操作身份、目标或持久租约是否满足当前动作要求。
    private void validate(long versionId, int expectedSourceVersion, CurrentPrincipal actor) {
        // 根据用户标识判断是否进入本分支（actor == null || actor.userId() <= 0)）。
        if (actor == null || actor.userId() <= 0) {
            // 缺少有效登录身份。
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.");
        }
        // 知识源乐观锁版本必须与请求快照一致。
        if (versionId <= 0 || expectedSourceVersion < 0 || expectedSourceVersion == Integer.MAX_VALUE) {
            // 参数格式或边界不符合接口约定。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Version, source version and actor must be valid.");
        }
    }

    // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
    private void recheck(CurrentPrincipal actor) {
        // 检查当前登录身份及数据库实时管理或发布权限。
        authorize(actor);
    }

    // 检查当前登录身份及数据库实时管理或发布权限。
    private void authorize(CurrentPrincipal actor) {
        // 当前用户必须仍具有数据库发布授权。
        if (repository.currentPublisherRole(actor.userId()) == null) {
            // 当前数据库有效权限不足。
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Current knowledge publication permission is required.");
        }
    }

    // 构造当前授权范围中未找到目标的业务错误。
    private ApiException notFound() {
        // 授权范围内未找到目标。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Knowledge version was not found.");
    }
    // 构造依赖暂时不可用的稳定错误，避免透传底层异常。
    private ApiException unavailable() {
        // 依赖故障，返回固定消息避免暴露内部细节。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Knowledge publication is currently unavailable.");
    }
    // 优先复用当前请求追踪标识，缺失时生成新标识用于审计关联。
    private String traceId() {
        // 返回TraceContext.currentTraceId().orElseGet(traceIds::next)（追踪标识生成器）。
        return TraceContext.currentTraceId().orElseGet(traceIds::next);
    }
    // 读取 UTC 时间用于数据库状态或租约比较。
    private LocalDateTime now() {
        // 返回LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC)（可替换的时间来源）。
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }
    // 构造当前状态、身份快照或并发版本不符合预期的冲突错误。
    private ApiException conflict() {
        // 当前状态或并发版本与预期不符。
        return new ApiException(ErrorCode.STATE_CONFLICT, "Knowledge version is not verified or its source changed.");
    }
}
