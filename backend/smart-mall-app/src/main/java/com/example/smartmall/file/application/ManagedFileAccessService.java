// 文件管理模块：用例编排与事务边界。
package com.example.smartmall.file.application;

// 引入 FailedProductMediaRepository：失败商品媒体的所有权、引用及状态检查端口。
import com.example.smartmall.file.domain.FailedProductMediaRepository;
// 引入 FileObjectRepository：按前后台业务可见性读取商品媒体位置的端口。
import com.example.smartmall.file.domain.FileObjectRepository;
// 引入 ObjectUrlSigner：为私有对象生成限时访问地址的端口。
import com.example.smartmall.file.domain.ObjectUrlSigner;
// 引入 PublicFileObject：符合业务访问条件的文件存储桶与对象路径。
import com.example.smartmall.file.domain.PublicFileObject;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 URI：URI 提供的类型或方法支持。
import java.net.URI;
// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;
// 引入 DataAccessException：DataAccessException 提供的类型或方法支持。
import org.springframework.dao.DataAccessException;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 TransactionException：Spring 事务边界与隔离控制。
import org.springframework.transaction.TransactionException;
// 引入 Isolation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

// 注册由 Spring 注入的业务服务。
@Service
// 查询管理员可访问的商品媒体，并在返回五分钟签名地址前复核数据库商品管理权限。
public class ManagedFileAccessService {

    // 私有下载签名地址只保持五分钟有效。
    private static final Duration URL_VALIDITY = Duration.ofMinutes(5);

    // 声明或接收 repository：商品媒体可见性查询仓储。
    private final FileObjectRepository repository;
    // 声明或接收 urlSigner：临时下载地址签名器。
    private final ObjectUrlSigner urlSigner;
    // 声明或接收 catalogAuthority：失败商品媒体所有权、引用及授权仓储。
    private final FailedProductMediaRepository catalogAuthority;
    // 声明或接收 principals：当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 构造ManagedFileAccessService，保存依赖或校验数据快照，供后续业务处理使用。
    public ManagedFileAccessService(FileObjectRepository repository, ObjectUrlSigner urlSigner,
            // 声明或接收 catalogAuthority：失败商品媒体所有权、引用及授权仓储；principals：当前登录身份提供器。
            FailedProductMediaRepository catalogAuthority, CurrentPrincipalProvider principals) {
        // 保存构造依赖：商品媒体可见性查询仓储。
        this.repository = repository;
        // 保存构造依赖：临时下载地址签名器。
        this.urlSigner = urlSigner;
        // 保存构造依赖：失败商品媒体所有权、引用及授权仓储。
        this.catalogAuthority = catalogAuthority;
        // 保存构造依赖：当前登录身份提供器。
        this.principals = principals;
    }

    // 使用独立短事务读取数据。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            // 更新 isolation（isolation）为Isolation.READ_COMMITTED, timeout = 5)（执行超时约束）。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 只对满足当前访问范围的有效媒体生成五分钟签名下载地址。
    public URI createProductMediaUrl(long fileId) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 actor（当前操作身份）：authorize()。
            long actor = authorize();
            // 计算并保存 file（文件数据）：读取被未删除商品引用且可供后台管理的有效媒体。
            PublicFileObject file = repository.findManagedProductMedia(fileId).orElse(null);
            // 根据文件数据判断是否进入本分支（file == null)）。
            if (file == null) {
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                recheck(actor);
                // 授权范围内未找到目标。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "File was not found.");
            }
            // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
            recheck(actor);
            // 返回按给定有效期生成私有对象 GET 签名地址。
            return urlSigner.signGet(file.bucket(), file.objectKey(), URL_VALIDITY);
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch (DataAccessException | TransactionException exception) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw unavailable();
        }
    }

    // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
    private void recheck(long actor) {
        // 重新取得的当前身份必须等于本次原始操作身份。
        if (authorize() != actor) {
            // 识别或构造当前授权不满足的业务错误。
            throw denied();
        }
    }

    // 检查当前登录身份及数据库实时管理或发布权限。
    private long authorize() {
        // 计算并保存 actor（当前操作身份）：当前登录身份提供器中的本次读取的当前状态。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 目标或有效身份缺失时立即报告对应错误，禁止继续后续处理。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 为当前构造或调用提供用户标识。
                .userId();
        // 数据库中的当前商品管理权限必须仍然有效。
        if (!catalogAuthority.canManageCatalog(actor)) {
            // 识别或构造当前授权不满足的业务错误。
            throw denied();
        }
        // 返回当前操作身份。
        return actor;
    }

    // 识别或构造当前授权不满足的业务错误。
    private ApiException denied() {
        // 当前数据库有效权限不足。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    // 构造依赖暂时不可用的稳定错误，避免透传底层异常。
    private ApiException unavailable() {
        // 依赖故障，返回固定消息避免暴露内部细节。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Product media administration is currently unavailable.");
    }
}
