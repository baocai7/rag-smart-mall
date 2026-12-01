// 文件管理模块：用例编排与事务边界。
package com.example.smartmall.file.application;

// 引入 FailedProductMediaRepository：失败商品媒体的所有权、引用及状态检查端口。
import com.example.smartmall.file.domain.FailedProductMediaRepository;
// 引入 ObjectStorage：按存储桶和对象路径读写私有文件的端口，读取流由调用者关闭。
import com.example.smartmall.file.domain.ObjectStorage;
// 引入 MinioProperties：绑定对象存储配置，给连接、写入和读取设置有限超时，并在启用时检查必需字段。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Clock：UTC 时间、时长和租约截止时间计算。
import java.time.Clock;
// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;
// 引入 Objects：集合、可选值及数据校验。
import java.util.Objects;
// 引入 Pattern：集合、可选值及数据校验。
import java.util.regex.Pattern;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

/** Explicit one-file internal recovery; invocation requires an independently authorized caller. */
// 注册由 Spring 注入的业务服务。
@Service
// 在锁定的失败商品媒体记录上核对所有者、对象路径、静默期和引用，删除对象后标记元数据已删除。
public class FailedProductMediaRecoveryService {
    // 失败商品媒体创建五分钟后才允许恢复清理，避免干扰仍在完成的上传。
    private static final Duration QUIET_PERIOD=Duration.ofMinutes(5);
    // 服务端生成对象路径的严格格式白名单，拒绝删除任意客户端路径。
    private static final Pattern KEY=Pattern.compile("product-media/[0-9]{4}/(?:0[1-9]|1[0-2])/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(?:png|jpg|jpeg|webp|pdf|mp4)");
    // 声明或接收 repository：失败商品媒体所有权、引用及授权仓储。
    private final FailedProductMediaRepository repository;
    // 声明或接收 storage：私有对象存储接口。
    private final ObjectStorage storage;
    // 声明或接收 properties：模块运行配置。
    private final MinioProperties properties;
    // 声明或接收 clock：可替换的时间来源。
    private final Clock clock;

    // 构造FailedProductMediaRecoveryService，保存依赖或校验数据快照，供后续业务处理使用。
    public FailedProductMediaRecoveryService(FailedProductMediaRepository repository,ObjectStorage storage,
            // 声明或接收 properties：模块运行配置；clock：可替换的时间来源。
            MinioProperties properties,Clock clock) {
        // 保存构造依赖：失败商品媒体所有权、引用及授权仓储。
        this.repository=repository;
        // 保存构造依赖：私有对象存储接口。
        this.storage=storage;
        // 保存构造依赖：模块运行配置。
        this.properties=properties;
        // 保存构造依赖：可替换的时间来源。
        this.clock=clock;
    }

    // 使用事务，并限制数据库操作时长。
    @Transactional(timeout=10)
    // 核对当前所有者、显式确认及失败文件状态后恢复清理。
    public Result recover(long fileId,long expectedCreatorId,String expectedObjectKey) {
        // 根据预期文件创建者标识判断是否进入本分支（fileId<=0||expectedCreatorId<=0||expectedObjectKey==null||!KEY.matcher(expectedObjectKey).matches()）；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(fileId<=0||expectedCreatorId<=0||expectedObjectKey==null||!KEY.matcher(expectedObjectKey).matches())throw conflict();
        // 对象存储未启用时必须拒绝产生存储副作用；条件触发则依赖故障，返回固定消息避免暴露内部细节。
        if(!properties.enabled())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"File storage is temporarily unavailable.");
        // 计算并保存 file（文件数据）：按文件身份限定并加行锁读取待恢复媒体。
        var file=repository.lock(fileId,expectedCreatorId,properties.bucket())
                // 目标或有效身份缺失时立即报告对应错误，禁止继续后续处理。
                .orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"File was not found."));
        // 根据预期文件创建者标识判断是否进入本分支（file.id()!=fileId||file.creatorId()!=expectedCreatorId||!Objects.equals(file.bucket(),properties.bucket())）。
        if(file.id()!=fileId||file.creatorId()!=expectedCreatorId||!Objects.equals(file.bucket(),properties.bucket())
                // 根据预期桶内对象路径判断是否进入本分支（!Objects.equals(file.objectKey(),expectedObjectKey)）；此项与上方条件共同决定是否允许继续。
                ||!Objects.equals(file.objectKey(),expectedObjectKey))throw conflict();
        // 根据是否已逻辑删除判断是否进入本分支（"DELETED".equals(file.status())&&file.deleted())return Result.ALREADY_MARKED_DELETED;）；满足时返回Result.ALREADY_MARKED_DELETED。
        if("DELETED".equals(file.status())&&file.deleted())return Result.ALREADY_MARKED_DELETED;
        // 根据创建时间判断是否进入本分支（!"FAILED".equals(file.status())||file.deleted()||file.createdAt()==null）。
        if(!"FAILED".equals(file.status())||file.deleted()||file.createdAt()==null
                // 根据创建时间判断是否进入本分支（file.createdAt().isAfter(clock.instant().minus(QUIET_PERIOD))）；此项与上方条件共同决定是否允许继续。
                ||file.createdAt().isAfter(clock.instant().minus(QUIET_PERIOD)))throw conflict();
        // 已有业务引用时必须保护文件，禁止清理；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(repository.hasReferences(fileId,expectedObjectKey))throw conflict();
        // Keep the row lock across the bounded storage call; FAILED stays retryable on either failure.
        // 删除精确指定的对象或标记文件元数据已删除。
        storage.delete(file.bucket(),file.objectKey());
        // 根据失败商品媒体所有权、引用及授权仓储判断是否进入本分支（!repository.markDeleted(file)）；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(!repository.markDeleted(file))throw conflict();
        // 返回Result.DELETED。
        return Result.DELETED;
    }
    // 构造当前状态、身份快照或并发版本不符合预期的冲突错误。
    private ApiException conflict(){
        // 当前状态或并发版本与预期不符。
        return new ApiException(ErrorCode.STATE_CONFLICT,"File is not eligible for failed media recovery.");
    }
    // 恢复结果：本次删除成功或此前已经逻辑删除。
    public enum Result {
        // 区分本次删除成功与此前已完成删除的幂等结果。
        DELETED,ALREADY_MARKED_DELETED}
}
