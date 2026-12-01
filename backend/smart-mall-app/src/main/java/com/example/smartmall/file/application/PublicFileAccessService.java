// 文件管理模块：用例编排与事务边界。
package com.example.smartmall.file.application;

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
// 引入 URI：URI 提供的类型或方法支持。
import java.net.URI;
// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

// 注册由 Spring 注入的业务服务。
@Service
// 仅为有效且被在售商品引用的媒体文件生成五分钟私有对象下载地址。
public class PublicFileAccessService {

    // 私有下载签名地址只保持五分钟有效。
    private static final Duration URL_VALIDITY = Duration.ofMinutes(5);

    // 声明或接收 repository：商品媒体可见性查询仓储。
    private final FileObjectRepository repository;
    // 声明或接收 urlSigner：临时下载地址签名器。
    private final ObjectUrlSigner urlSigner;

    // 构造PublicFileAccessService，保存依赖或校验数据快照，供后续业务处理使用。
    public PublicFileAccessService(FileObjectRepository repository, ObjectUrlSigner urlSigner) {
        // 保存构造依赖：商品媒体可见性查询仓储。
        this.repository = repository;
        // 保存构造依赖：临时下载地址签名器。
        this.urlSigner = urlSigner;
    }

    // 使用事务读取数据。
    @Transactional(readOnly = true)
    // 只对满足当前访问范围的有效媒体生成五分钟签名下载地址。
    public URI createProductMediaUrl(long fileId) {
        // 计算并保存 file（文件数据）：读取被未删除在售商品引用的有效商品媒体。
        PublicFileObject file = repository.findPublicProductMedia(fileId)
                // 目标或有效身份缺失时立即报告对应错误，禁止继续后续处理。
                .orElseThrow(() -> new ApiException(
                        // 指定本场景预期的稳定错误分类：授权范围内未找到目标。
                        ErrorCode.RESOURCE_NOT_FOUND, "File was not found."));
        // 返回按给定有效期生成私有对象 GET 签名地址。
        return urlSigner.signGet(file.bucket(), file.objectKey(), URL_VALIDITY);
    }
}
