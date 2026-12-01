// 文件管理模块：用例编排与事务边界。
package com.example.smartmall.file.application;

// 引入 FailedProductMediaRepository：失败商品媒体的所有权、引用及状态检查端口。
import com.example.smartmall.file.domain.FailedProductMediaRepository;
// 引入 FileObjectIdGenerator：文件元数据唯一标识生成端口。
import com.example.smartmall.file.domain.FileObjectIdGenerator;
// 引入 ObjectStorage：按存储桶和对象路径读写私有文件的端口，读取流由调用者关闭。
import com.example.smartmall.file.domain.ObjectStorage;
// 引入 MinioProperties：绑定对象存储配置，给连接、写入和读取设置有限超时，并在启用时检查必需字段。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 IOException：文件内容流式读写与 IO 异常。
import java.io.IOException;
// 引入 InputStream：文件内容流式读写与 IO 异常。
import java.io.InputStream;
// 引入 OutputStream：文件内容流式读写与 IO 异常。
import java.io.OutputStream;
// 引入 Files：本地临时文件、字符编码及字节处理。
import java.nio.file.Files;
// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;
// 引入 StandardOpenOption：本地临时文件、字符编码及字节处理。
import java.nio.file.StandardOpenOption;
// 引入 MessageDigest：内容 SHA-256 摘要计算。
import java.security.MessageDigest;
// 引入 NoSuchAlgorithmException：内容 SHA-256 摘要计算。
import java.security.NoSuchAlgorithmException;
// 引入 LocalDate：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDate;
// 引入 ZoneOffset：UTC 时间、时长和租约截止时间计算。
import java.time.ZoneOffset;
// 引入 HexFormat：集合、可选值及数据校验。
import java.util.HexFormat;
// 引入 Locale：集合、可选值及数据校验。
import java.util.Locale;
// 引入 Map：集合、可选值及数据校验。
import java.util.Map;
// 引入 UUID：集合、可选值及数据校验。
import java.util.UUID;
// 引入 Logger：业务日志记录。
import org.slf4j.Logger;
// 引入 LoggerFactory：业务日志记录。
import org.slf4j.LoggerFactory;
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
// 引入 MultipartFile：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.multipart.MultipartFile;

// 注册由 Spring 注入的业务服务。
@Service
// 校验文件名、大小、扩展名、MIME 和文件魔数，计算摘要后上传私有对象并维护失败补偿状态。
public class ProductMediaUploadService {

    // 允许上传或读取的最大文件字节数为 10 MiB，实际读流也必须检查该边界。
    public static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;

    // 计算并保存 log（本类日志记录器）：LoggerFactory.getLogger(ProductMediaUploadService.class)。
    private static final Logger log = LoggerFactory.getLogger(ProductMediaUploadService.class);
    // 使用 Map 的 of 处理当前参数，结果用于本段业务约束校验。
    private static final Map<String, String> EXTENSION_CONTENT_TYPES = Map.of(
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            "png", "image/png",
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            "jpg", "image/jpeg",
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            "jpeg", "image/jpeg",
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            "webp", "image/webp",
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            "mp4", "video/mp4",
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            "pdf", "application/pdf");

    // 声明或接收 idGenerator：文件标识生成器。
    private final FileObjectIdGenerator idGenerator;
    // 声明或接收 lifecycleService：文件状态迁移服务。
    private final FileObjectLifecycleService lifecycleService;
    // 声明或接收 objectStorage：私有对象存储接口。
    private final ObjectStorage objectStorage;
    // 声明或接收 minioProperties：MinIO 存储配置。
    private final MinioProperties minioProperties;
    // 声明或接收 catalogAuthority：失败商品媒体所有权、引用及授权仓储。
    private final FailedProductMediaRepository catalogAuthority;
    // 声明或接收 principals：当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 构造ProductMediaUploadService，保存依赖或校验数据快照，供后续业务处理使用。
    public ProductMediaUploadService(
            // 声明或接收 idGenerator：文件标识生成器。
            FileObjectIdGenerator idGenerator,
            // 声明或接收 lifecycleService：文件状态迁移服务。
            FileObjectLifecycleService lifecycleService,
            // 声明或接收 objectStorage：私有对象存储接口。
            ObjectStorage objectStorage,
            // 声明或接收 minioProperties：MinIO 存储配置。
            MinioProperties minioProperties,
            // 声明或接收 catalogAuthority：失败商品媒体所有权、引用及授权仓储。
            FailedProductMediaRepository catalogAuthority,
            // 声明或接收 principals：当前登录身份提供器。
            CurrentPrincipalProvider principals) {
        // 保存构造依赖：文件标识生成器。
        this.idGenerator = idGenerator;
        // 保存构造依赖：文件状态迁移服务。
        this.lifecycleService = lifecycleService;
        // 保存构造依赖：私有对象存储接口。
        this.objectStorage = objectStorage;
        // 保存构造依赖：MinIO 存储配置。
        this.minioProperties = minioProperties;
        // 保存构造依赖：失败商品媒体所有权、引用及授权仓储。
        this.catalogAuthority = catalogAuthority;
        // 保存构造依赖：当前登录身份提供器。
        this.principals = principals;
    }

    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 校验文件元数据和真实魔数，持久化上传中状态后写对象并激活；失败保留恢复状态。
    public UploadedProductMedia upload(MultipartFile file, long actorUserId) {
        // 计算并保存 originalName（原始文件名）：normalizeOriginalName(file.getOriginalFilename())（文件数据）。
        String originalName = normalizeOriginalName(file.getOriginalFilename());
        // 计算并保存 extension（规范化后的文件扩展名）：extension(originalName)（规范化后的文件扩展名、原始文件名）。
        String extension = extension(originalName);
        // 计算并保存 expectedContentType（扩展名对应的允许 MIME 类型）：打开私有对象输入流，调用者负责关闭。
        String expectedContentType = EXTENSION_CONTENT_TYPES.get(extension);
        // 根据扩展名对应的允许 MIME 类型判断是否进入本分支（expectedContentType == null)）。
        if (expectedContentType == null) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("Only PNG, JPEG, WebP, MP4, and PDF files are allowed.");
        }
        // 计算并保存 declaredContentType（客户端声明的 MIME 类型）：normalizeContentType(file.getContentType())（文件数据）。
        String declaredContentType = normalizeContentType(file.getContentType());
        // 根据扩展名对应的允许 MIME 类型判断是否进入本分支（!expectedContentType.equals(declaredContentType))）。
        if (!expectedContentType.equals(declaredContentType)) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("The filename extension and declared MIME type do not match.");
        }
        // 根据文件数据判断是否进入本分支（file.isEmpty() || file.getSize() <= 0)）。
        if (file.isEmpty() || file.getSize() <= 0) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("The uploaded file must not be empty.");
        }
        // 实际文件大小必须落在允许范围内。
        if (file.getSize() > MAX_SIZE_BYTES) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("The uploaded file must not exceed 10 MiB.");
        }

        // 计算并保存 temporaryFile（上传内容的临时文件）：createTemporaryFile()。
        Path temporaryFile = createTemporaryFile();
        // 计算并保存 fileId（文件标识）：生成新的文件元数据唯一标识。
        long fileId = idGenerator.nextId();
        // 计算并保存 objectKey（桶内对象路径）：objectKey(extension)（桶内对象路径、规范化后的文件扩展名）。
        String objectKey = objectKey(extension);
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 copied（已复制文件的摘要与大小）：copyAndDigest(file, temporaryFile)（文件数据、上传内容的临时文件）。
            CopiedFile copied = copyAndDigest(file, temporaryFile);
            // 核对实际文件头与允许格式，拒绝声明与内容不一致的上传。
            if (!expectedContentType.equals(detectContentType(copied.signature()))) {
                // 输入字段或业务规则校验失败的错误。
                throw invalid("The file content signature does not match its MIME type.");
            }
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try {
                // 计算并保存 actor（当前操作身份）：authorize()。
                long actor = authorize();
                // 根据本次操作用户标识判断是否进入本分支（actor != actorUserId)）。
                if (actor != actorUserId) {
                    // 识别或构造当前授权不满足的业务错误。
                    throw denied();
                }
                // 先保存 UPLOADING 文件元数据，记录对象身份、摘要及操作用户。
                lifecycleService.createUploading(
                        // 传入或输出文件标识。
                        fileId,
                        // 传入MinIO 存储配置的私有对象存储桶，供当前对象映射或边界校验使用。
                        minioProperties.bucket(),
                        // 传入或输出桶内对象路径。
                        objectKey,
                        // 传入或输出原始文件名。
                        originalName,
                        // 传入或输出扩展名对应的允许 MIME 类型。
                        expectedContentType,
                        // 传入已复制文件的摘要与大小的文件字节数，供当前对象映射或边界校验使用。
                        copied.sizeBytes(),
                        // 传入已复制文件的摘要与大小的文件内容 SHA-256 摘要，供当前对象映射或边界校验使用。
                        copied.sha256(),
                        // 传入或输出本次操作用户标识。
                        actorUserId);
                // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
                try {
                    // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                    recheck(actor);
                }
                // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
                catch (ApiException exception) {
                    // 根据稳定业务错误码判断是否进入本分支（exception.errorCode() == ErrorCode.ACCESS_DENIED)）。
                    if (exception.errorCode() == ErrorCode.ACCESS_DENIED) {
                        // 尽力独立保存文件失败状态，避免二次异常覆盖原始上传失败。
                        failQuietly(fileId);
                    }
                    // 向上层传播本次失败，避免报告业务成功。
                    throw exception;
                }
                // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
                try {
                    // 将本地文件上传到指定私有对象位置。
                    objectStorage.put(
                            // 传入MinIO 存储配置的私有对象存储桶，供当前对象映射或边界校验使用。
                            minioProperties.bucket(), objectKey, temporaryFile, expectedContentType);
                }
                // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
                catch (RuntimeException exception) {
                    // 尽力独立保存文件失败状态，避免二次异常覆盖原始上传失败。
                    failQuietly(fileId);
                    // 根据本次捕获的异常判断是否进入本分支（exception instanceof ApiException apiException)）。
                    if (exception instanceof ApiException apiException) {
                        // 向上层传播本次失败，避免报告业务成功。
                        throw apiException;
                    }
                    // 对象存储暂时不可用的固定业务错误。
                    throw storageUnavailable();
                }
                // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
                try {
                    // 核对当前状态后激活目标记录。
                    lifecycleService.activate(fileId);
                }
                // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
                catch (RuntimeException exception) {
                    // 元数据激活失败后尝试删除已经上传的对象，失败记录后续处理线索。
                    compensateObject(fileId, objectKey);
                    // 尽力独立保存文件失败状态，避免二次异常覆盖原始上传失败。
                    failQuietly(fileId);
                    // 向上层传播本次失败，避免报告业务成功。
                    throw exception;
                }
                // 返回UploadedProductMedia 数据。
                return new UploadedProductMedia(
                        // 传入或输出文件标识。
                        fileId,
                        // 传入或输出原始文件名。
                        originalName,
                        // 传入或输出扩展名对应的允许 MIME 类型。
                        expectedContentType,
                        // 传入已复制文件的摘要与大小的文件字节数，供当前对象映射或边界校验使用。
                        copied.sizeBytes(),
                        // 使用 HexFormat 的 of 处理当前参数，结果用于本段校验商品媒体后上传私有对象并返回已激活文件元数据。
                        HexFormat.of().formatHex(copied.sha256()),
                        "ACTIVE");
            }
            // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
            catch (DataAccessException | TransactionException exception) {
                // 尽力独立保存文件失败状态，避免二次异常覆盖原始上传失败。
                failQuietly(fileId);
                // 依赖暂时不可用的稳定错误，避免透传底层异常。
                throw unavailable();
            }
        }
        // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
        finally {
            // 尽力清理本次临时副本，失败只记日志保留原业务结果。
            deleteTemporaryFile(temporaryFile, fileId);
        }
    }

    // 逐段复制商品媒体，累计 SHA-256 并保留用于类型识别的文件头。
    private CopiedFile copyAndDigest(MultipartFile file, Path target) {
        // 计算并保存 digest（SHA-256 摘要累积器）：sha256()（文件内容 SHA-256 摘要）。
        MessageDigest digest = sha256();
        // 计算并保存 total（总量）：0。
        long total = 0;
        // 建立 signature（文件头魔数）：字节缓冲区。
        byte[] signature = new byte[16];
        // 计算并保存 signatureLength（已保存的文件头长度）：0。
        int signatureLength = 0;
        // 建立 buffer（分段读写缓冲区）：字节缓冲区。
        byte[] buffer = new byte[8192];
        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (InputStream input = file.getInputStream();
                // 计算并保存 output（目标输出流）：临时文件输出流。
                OutputStream output = Files.newOutputStream(
                        // 将当前临时文件作为输出目标并截断旧内容，避免残留字节干扰摘要。
                        target, StandardOpenOption.TRUNCATE_EXISTING)) {
            // 声明或接收 read：本次实际读取的字节数。
            int read;
            // 根据分段读写缓冲区判断是否进入本分支（(read = input.read(buffer)) != -1)）。
            while ((read = input.read(buffer)) != -1) {
                // 累计实际读取字节数，后续据此校验真实流大小和上传上限。
                total += read;
                // 实际文件大小必须落在允许范围内。
                if (total > MAX_SIZE_BYTES) {
                    // 输入字段或业务规则校验失败的错误。
                    throw invalid("The uploaded file must not exceed 10 MiB.");
                }
                // 计算并保存 signatureCopy（本次需要保存的文件头字节数）：Math.min(read, signature.length - signatureLength)（本次实际读取的字节数、文件头魔数、已保存的文件头长度）。
                int signatureCopy = Math.min(read, signature.length - signatureLength);
                // 核对实际文件头与允许格式，拒绝声明与内容不一致的上传。
                if (signatureCopy > 0) {
                    // 只复制已读到且属于目标缓冲区范围的文件头字节。
                    System.arraycopy(buffer, 0, signature, signatureLength, signatureCopy);
                    // 推进已保存的文件头长度，用于后续边界、序号或预算判断。
                    signatureLength += signatureCopy;
                }
                // 把本次字节加入 SHA-256 累积摘要。
                digest.update(buffer, 0, read);
                // 传入目标输出流的搜索索引写入与校验结果，供当前对象映射或边界校验使用。
                output.write(buffer, 0, read);
            }
        }
        // 捕获流读取或临时文件 IO 失败，转换业务错误或记录清理日志。
        catch (IOException exception) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("The uploaded file could not be read.");
        }
        // 根据总量判断是否进入本分支（total == 0)）。
        if (total == 0) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("The uploaded file must not be empty.");
        }
        // 建立 actualSignature（实际读到的文件头魔数）：字节缓冲区。
        byte[] actualSignature = new byte[signatureLength];
        // 只复制已读到且属于目标缓冲区范围的文件头字节。
        System.arraycopy(signature, 0, actualSignature, 0, signatureLength);
        // 返回CopiedFile 数据。
        return new CopiedFile(total, digest.digest(), actualSignature);
    }

    // 依据 PNG、JPEG、WebP、PDF 或 MP4 魔数识别实际内容类型。
    private String detectContentType(byte[] signature) {
        // 核对实际文件头与允许格式，拒绝声明与内容不一致的上传。
        if (startsWith(signature, 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)) {
            // 返回"image/png"。
            return "image/png";
        }
        // 核对实际文件头与允许格式，拒绝声明与内容不一致的上传。
        if (startsWith(signature, 0xff, 0xd8, 0xff)) {
            // 返回"image/jpeg"。
            return "image/jpeg";
        }
        // 核对实际文件头与允许格式，拒绝声明与内容不一致的上传。
        if (ascii(signature, 0, "RIFF") && ascii(signature, 8, "WEBP")) {
            // 返回"image/webp"。
            return "image/webp";
        }
        // 核对实际文件头与允许格式，拒绝声明与内容不一致的上传。
        if (ascii(signature, 0, "%PDF-")) {
            // 返回"application/pdf"。
            return "application/pdf";
        }
        // 核对实际文件头与允许格式，拒绝声明与内容不一致的上传。
        if (ascii(signature, 4, "ftyp")) {
            // 返回"video/mp4"。
            return "video/mp4";
        }
        // 返回"application/octet-stream"。
        return "application/octet-stream";
    }

    // 逐字节检查文件头是否与预期魔数一致。
    private boolean startsWith(byte[] bytes, int... prefix) {
        // 根据预期文件头前缀判断是否进入本分支（bytes.length < prefix.length)）。
        if (bytes.length < prefix.length) {
            // 返回未命中或不符合条件，调用方不得把该结果当作已成功处理。
            return false;
        }
        // 按明确的起止边界逐项遍历，检查当前页、字符、片段或向量下标。
        for (int index = 0; index < prefix.length; index++) {
            // 根据预期文件头前缀判断是否进入本分支（Byte.toUnsignedInt(bytes[index]) != prefix[index])）。
            if (Byte.toUnsignedInt(bytes[index]) != prefix[index]) {
                // 返回未命中或不符合条件，调用方不得把该结果当作已成功处理。
                return false;
            }
        }
        // 所有前置检查通过，返回本次条件成立或操作已命中的结果。
        return true;
    }

    // 检查文件头指定偏移处是否匹配格式标志文本。
    private boolean ascii(byte[] bytes, int offset, String expected) {
        // 根据预期校验值判断是否进入本分支（bytes.length < offset + expected.length())）。
        if (bytes.length < offset + expected.length()) {
            // 返回未命中或不符合条件，调用方不得把该结果当作已成功处理。
            return false;
        }
        // 按明确的起止边界逐项遍历，检查当前页、字符、片段或向量下标。
        for (int index = 0; index < expected.length(); index++) {
            // 根据预期校验值判断是否进入本分支（bytes[offset + index] != (byte) expected.charAt(index))）。
            if (bytes[offset + index] != (byte) expected.charAt(index)) {
                // 返回未命中或不符合条件，调用方不得把该结果当作已成功处理。
                return false;
            }
        }
        // 所有前置检查通过，返回本次条件成立或操作已命中的结果。
        return true;
    }

    // 去除文件名首尾空白并拒绝路径分隔符、控制字符和非法长度。
    private String normalizeOriginalName(String value) {
        // 计算并保存 name（待校验名称）：value == null ? "" : value.trim()（待校验值）。
        String name = value == null ? "" : value.trim();
        // 根据待校验名称判断是否进入本分支（name.isEmpty() || name.length() > 255 || name.contains("/") || name.contains("\\"))）。
        if (name.isEmpty() || name.length() > 255 || name.contains("/") || name.contains("\\")) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("The original filename is invalid.");
        }
        // 按明确的起止边界逐项遍历，检查当前页、字符、片段或向量下标。
        for (int index = 0; index < name.length(); index++) {
            // 根据当前数组或字符下标判断是否进入本分支（Character.isISOControl(name.charAt(index)))）。
            if (Character.isISOControl(name.charAt(index))) {
                // 输入字段或业务规则校验失败的错误。
                throw invalid("The original filename is invalid.");
            }
        }
        // 返回待校验名称。
        return name;
    }

    // 从原文件名提取并转小写扩展名。
    private String extension(String name) {
        // 计算并保存 separator（文件扩展名分隔位置）：name.lastIndexOf('.')（待校验名称）。
        int separator = name.lastIndexOf('.');
        // 根据文件扩展名分隔位置判断是否进入本分支（separator <= 0 || separator == name.length() - 1)）。
        if (separator <= 0 || separator == name.length() - 1) {
            // 返回""。
            return "";
        }
        // 返回name.substring(separator + 1).toLowerCase(Locale.ROOT)（待校验名称、文件扩展名分隔位置）。
        return name.substring(separator + 1).toLowerCase(Locale.ROOT);
    }

    // 去除 MIME 参数和空白并使用固定区域规则转小写。
    private String normalizeContentType(String value) {
        // 根据待校验值判断是否进入本分支（value == null)）。
        if (value == null) {
            // 返回""。
            return "";
        }
        // 计算并保存 parameter（MIME 参数分隔位置）：value.indexOf(';')（待校验值）。
        int parameter = value.indexOf(';');
        // 计算并保存 contentType（文件 MIME 类型）：parameter >= 0 ? value.substring(0, parameter) : value（MIME 参数分隔位置、待校验值）。
        String contentType = parameter >= 0 ? value.substring(0, parameter) : value;
        // 返回contentType.trim().toLowerCase(Locale.ROOT)（文件 MIME 类型）。
        return contentType.trim().toLowerCase(Locale.ROOT);
    }

    // 使用 UTC 年月和随机 UUID 生成服务端对象路径。
    private String objectKey(String extension) {
        // 计算并保存 today（UTC 日期）：LocalDate中的当前 UTC 时间。
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        // 返回"product-media/%d/%02d/%s.%s".formatted(。
        return "product-media/%d/%02d/%s.%s".formatted(
                // 读取UTC 日期提供的 getYear 值，供当前校验或结果映射使用。
                today.getYear(), today.getMonthValue(), UUID.randomUUID(), extension);
    }

    // 创建仅供本次文件检查和上传使用的临时副本。
    private Path createTemporaryFile() {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 返回本次操作专用临时文件。
            return Files.createTempFile("smart-mall-product-media-", ".upload");
        }
        // 捕获流读取或临时文件 IO 失败，转换业务错误或记录清理日志。
        catch (IOException exception) {
            // 本地临时资源等内部能力不可用。
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "Temporary upload storage is unavailable.");
        }
    }

    // 创建 SHA-256 摘要计算器，算法缺失时作为运行环境错误处理。
    private MessageDigest sha256() {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 返回SHA-256 摘要算法实例。
            return MessageDigest.getInstance("SHA-256");
        }
        // 运行环境不支持 SHA-256 时显式失败，禁止使用不可信摘要继续。
        catch (NoSuchAlgorithmException exception) {
            // 中止无法保证状态一致的处理。
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    // 元数据激活失败后尝试删除已经上传的对象，失败记录后续处理线索。
    private void compensateObject(long fileId, String objectKey) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 删除精确指定的对象或标记文件元数据已删除。
            objectStorage.delete(minioProperties.bucket(), objectKey);
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch (RuntimeException compensationFailure) {
            // 记录任务或文件标识及安全错误分类，便于排查且不输出私有文件正文。
            log.error("product_media_upload_compensation_failed fileId={}",
                    // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段元数据激活失败后尝试删除已经上传的对象，失败记录后续处理线索。
                    Long.toUnsignedString(fileId));
        }
    }

    // 尽力独立保存文件失败状态，避免二次异常覆盖原始上传失败。
    private void failQuietly(long fileId) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 在当前状态和租约约束下登记处理失败。
            lifecycleService.fail(fileId);
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch (RuntimeException stateFailure) {
            // 记录任务或文件标识及安全错误分类，便于排查且不输出私有文件正文。
            log.error("product_media_upload_fail_state_update_failed fileId={}",
                    // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段尽力独立保存文件失败状态，避免二次异常覆盖原始上传失败。
                    Long.toUnsignedString(fileId));
        }
    }

    // 尽力清理本次临时副本，失败只记日志保留原业务结果。
    private void deleteTemporaryFile(Path temporaryFile, long fileId) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 只清理本次临时副本，文件不存在时不影响结果。
            Files.deleteIfExists(temporaryFile);
        }
        // 捕获流读取或临时文件 IO 失败，转换业务错误或记录清理日志。
        catch (IOException exception) {
            // 记录任务或文件标识及安全错误分类，便于排查且不输出私有文件正文。
            log.warn("product_media_temporary_file_cleanup_failed fileId={}",
                    // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段尽力清理本次临时副本，失败只记日志保留原业务结果。
                    Long.toUnsignedString(fileId));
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

    // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
    private void recheck(long actor) {
        // 重新取得的当前身份必须等于本次原始操作身份。
        if (authorize() != actor) {
            // 识别或构造当前授权不满足的业务错误。
            throw denied();
        }
    }

    // 识别或构造当前授权不满足的业务错误。
    private ApiException denied() {
        // 当前数据库有效权限不足。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    // 构造输入字段或业务规则校验失败的错误。
    private ApiException invalid(String message) {
        // 输入文件或业务条件违反规则。
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }

    // 构造依赖暂时不可用的稳定错误，避免透传底层异常。
    private ApiException unavailable() {
        // 依赖故障，返回固定消息避免暴露内部细节。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Product media administration is currently unavailable.");
    }

    // 构造对象存储暂时不可用的固定业务错误。
    private ApiException storageUnavailable() {
        // 依赖故障，返回固定消息避免暴露内部细节。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "File storage is temporarily unavailable.");
    }

    // 已激活商品媒体的文件标识、大小、摘要和 MIME。
    public record UploadedProductMedia(
            // 声明或接收 fileId：文件标识。
            long fileId,
            // 声明或接收 originalName：原始文件名。
            String originalName,
            // 声明或接收 contentType：文件 MIME 类型。
            String contentType,
            // 声明或接收 sizeBytes：文件字节数。
            long sizeBytes,
            // 声明或接收 sha256：文件内容 SHA-256 摘要。
            String sha256,
            // 声明或接收 status：业务状态。
            String status) {
    }

    // 流式复制所得真实大小、摘要及文件头。
    private record CopiedFile(long sizeBytes, byte[] sha256, byte[] signature) {
    }
}
