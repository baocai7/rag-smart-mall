// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 FileObjectStorageService：统一使用配置桶调用对象存储，并把文件元数据状态委托给生命周期服务。
import com.example.smartmall.file.application.FileObjectStorageService;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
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
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;
// 引入 FileRef：FileRef 提供的类型或方法支持。
import com.example.smartmall.file.application.KnowledgeUploadFileService.FileRef;
// 引入 TraceContext：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 TraceIdGenerator：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 DuplicateKeyException：DuplicateKeyException 提供的类型或方法支持。
import org.springframework.dao.DuplicateKeyException;
// 引入 MultipartFile：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.multipart.MultipartFile;

// 注册由 Spring 注入的业务服务。
@Service
// 校验知识文件并流式计算摘要，分阶段登记与上传；异常时先核实提交结果再决定是否补偿。
public class KnowledgeFileReceptionService {

    // 允许上传或读取的最大文件字节数为 10 MiB，实际读流也必须检查该边界。
    static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;
    // 计算并保存 LOG（本类日志记录器）：LoggerFactory.getLogger(KnowledgeFileReceptionService.class)。
    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeFileReceptionService.class);
    // 使用 Map 的 of 处理当前参数，结果用于本段业务约束校验。
    private static final Map<String, String> CONTENT_TYPES = Map.of(
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            "pdf", "application/pdf",
            // 为当前构造或调用提供解析后的文档。
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            // 为当前构造或调用提供提取的正文。
            "html", "text/html",
            // 为当前构造或调用提供提取的正文。
            "htm", "text/html",
            // 为当前构造或调用提供提取的正文。
            "txt", "text/plain");

    // 声明或接收 fileStorage：文件状态与对象存储门面。
    private final FileObjectStorageService fileStorage;
    // 声明或接收 registration：知识文件登记事务服务。
    private final KnowledgeUploadRegistrationService registration;
    // 声明或接收 authorization：知识管理实时权限校验服务。
    private final KnowledgeManagementAuthorization authorization;
    // 声明或接收 traces：追踪标识生成器。
    private final TraceIdGenerator traces;

    // 构造KnowledgeFileReceptionService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeFileReceptionService(FileObjectStorageService fileStorage,
            // 声明或接收 registration：知识文件登记事务服务；authorization：知识管理实时权限校验服务；traces：追踪标识生成器。
            KnowledgeUploadRegistrationService registration,KnowledgeManagementAuthorization authorization,TraceIdGenerator traces) {
        // 保存构造依赖：文件状态与对象存储门面。
        this.fileStorage=fileStorage;
        // 保存构造依赖：知识文件登记事务服务。
        this.registration=registration;
        // 保存构造依赖：知识管理实时权限校验服务。
        this.authorization=authorization;
        // 保存构造依赖：追踪标识生成器。
        this.traces=traces;
    }

    // 要求当前不在事务中，避免对象存储、向量或索引调用占用数据库长事务。
    @Transactional(propagation=Propagation.NEVER)
    // 接收受支持知识文件，完成登记并返回索引任务回执。
    public KnowledgeFileReceptionResult receive(long sourceId,MultipartFile file) {
        // 根据知识源标识判断是否进入本分支（sourceId<=0）；条件触发则参数格式或边界不符合接口约定。
        if(sourceId<=0)throw new ApiException(ErrorCode.VALIDATION_FAILED,"sourceId must be a positive supported identifier.");
        // 计算并保存 upload（upload）：copyAndValidate(file)（文件数据）。
        Upload upload=copyAndValidate(file);
        // 计算并保存 fileId（文件标识）：0。
        long fileId=0;
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 actor（当前操作身份）：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
            var actor=authorization.requireManager();
            // 上传前检查当前权限和知识源可用性。
            registration.preflight(sourceId,actor);
            // 更新 fileId（文件标识）为生成新的文件元数据唯一标识。
            fileId=fileStorage.nextId();
            // 建立 ref（上传文件身份与内容快照）：包含上传者、桶、对象键和摘要的文件身份快照。
            var ref=new FileRef(fileId,actor.userId(),fileStorage.bucket(),objectKey(sourceId,upload.extension()),
                    // 传入upload的原始文件名，供当前对象映射或边界校验使用。
                    upload.originalName(),upload.contentType(),upload.sizeBytes(),upload.contentHash());
            // 计算并保存 ticket（上传登记预留凭据）：空值。
            KnowledgeUploadRegistrationService.Ticket ticket=null;
            // 计算并保存 putAttempted（是否已尝试写对象存储）：不成立。
            boolean putAttempted=false;
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try {
                // 更新 ticket（上传登记预留凭据）为知识文件登记事务服务中的索引流水线阶段。
                ticket=registration.stage(sourceId,actor,ref,TraceContext.currentTraceId().orElseGet(traces::next));
                // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                authorization.recheck(actor);
                // 更新 putAttempted（是否已尝试写对象存储）为成立。
                putAttempted=true;
                // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
                try {
                    // 将本地文件上传到指定私有对象位置。
                    fileStorage.put(ref.key(),upload.temporaryFile(),upload.contentType());
                }
                // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
                catch(RuntimeException storageFailure){
                    // 依赖暂时不可用的稳定错误，避免透传底层异常。
                    throw unavailable();
                }
                // 返回原子登记文件激活、知识版本、索引任务和接收审计。
                return registration.register(ticket,actor);
            }
            // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
            catch(RuntimeException failure) {
                // 计算并保存 inspected（是否查明登记提交结果）：ticket==null（上传登记预留凭据）。
                boolean inspected=ticket==null;
                // 计算并保存 committed（已经提交的登记回执）：空值。
                KnowledgeFileReceptionResult committed=null;
                // 根据上传登记预留凭据判断是否进入本分支（ticket!=null)）。
                if(ticket!=null) {
                    // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
                    try {
                        // 更新 committed（已经提交的登记回执）为知识文件登记事务服务中的已经提交的登记回执。
                        committed=registration.committed(ticket);
                        // 更新 inspected（是否查明登记提交结果）为成立。
                        inspected=true;
                    }
                    // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
                    catch(RuntimeException observationFailure){
                        // 记录任务或文件标识及安全错误分类，便于排查且不输出私有文件正文。
                        LOG.warn("knowledge_upload_outcome_unavailable fileId={} type={}",fileId,observationFailure.getClass().getSimpleName());
                    }
                }
                // 根据已经提交的登记回执判断是否进入本分支（committed!=null)）。
                if(committed!=null) {
                    // A lost commit acknowledgement must never delete a registered object.
                    // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
                    authorization.recheck(actor);
                    // 返回已经提交的登记回执。
                    return committed;
                }
                // 根据是否已尝试写对象存储判断是否进入本分支（inspected)abandonQuietly(ref,putAttempted);）。
                if(inspected)abandonQuietly(ref,putAttempted);
                // 根据捕获的失败判断是否进入本分支（failure instanceof DuplicateKeyException）；条件触发则当前状态或并发版本与预期不符。
                if(failure instanceof DuplicateKeyException)throw new ApiException(ErrorCode.STATE_CONFLICT,"Knowledge upload conflicts with an existing registration.");
                // 根据捕获的失败判断是否进入本分支（failure instanceof ApiException api）；条件触发则向上层传播本次失败，避免报告业务成功。
                if(failure instanceof ApiException api)throw api;
                // 依赖暂时不可用的稳定错误，避免透传底层异常。
                throw unavailable();
            }
        }
        // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
        finally {
            // 尽力清理本次临时副本，失败只记日志保留原业务结果。
            deleteTemporaryFile(upload.temporaryFile(),fileId);
        }
    }

    // 提交未登记文件的失败状态后尝试删对象，清理失败保留后续恢复机会。
    private void abandonQuietly(FileRef ref,boolean putAttempted) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // The short transaction locks the exact owned row, rejects every reference
            // and commits FAILED before any external deletion is permitted.
            // 根据知识文件登记事务服务判断是否进入本分支（registration.abandon(ref)&&putAttempted)fileStorage.delete(ref.key());）。
            if(registration.abandon(ref)&&putAttempted)fileStorage.delete(ref.key());
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch(RuntimeException cleanupFailure) {
            // 记录任务或文件标识及安全错误分类，便于排查且不输出私有文件正文。
            LOG.warn("knowledge_upload_cleanup_pending fileId={} type={}",ref.id(),cleanupFailure.getClass().getSimpleName());
        }
    }

    // 构造依赖暂时不可用的稳定错误，避免透传底层异常。
    private ApiException unavailable(){
        // 依赖故障，返回固定消息避免暴露内部细节。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge upload is currently unavailable.");
    }

    // 先校验文件元数据，再复制并检查实际字节与文件头。
    private Upload copyAndValidate(MultipartFile file) {
        // 计算并保存 originalName（原始文件名）：normalizeName(file == null ? null : file.getOriginalFilename())（文件数据）。
        String originalName = normalizeName(file == null ? null : file.getOriginalFilename());
        // 计算并保存 extension（规范化后的文件扩展名）：extension(originalName)（规范化后的文件扩展名、原始文件名）。
        String extension = extension(originalName);
        // 计算并保存 contentType（文件 MIME 类型）：打开私有对象输入流，调用者负责关闭。
        String contentType = CONTENT_TYPES.get(extension);
        // 根据文件 MIME 类型判断是否进入本分支（contentType == null)）。
        if (contentType == null) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("Only PDF, DOCX, HTML, and TXT knowledge files are allowed.");
        }
        // 实际文件大小必须落在允许范围内。
        if (file.isEmpty() || file.getSize() <= 0 || file.getSize() > MAX_SIZE_BYTES) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("The knowledge file must be between 1 byte and 10 MiB.");
        }
        // 计算并保存 declared（客户端声明的 MIME 类型）：normalizeContentType(file.getContentType())（文件数据）。
        String declared = normalizeContentType(file.getContentType());
        // 根据文件 MIME 类型判断是否进入本分支（!contentType.equals(declared))）。
        if (!contentType.equals(declared)) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("The filename extension and declared MIME type do not match.");
        }
        // 计算并保存 temporary（上传内容的临时文件）：createTemporaryFile()。
        Path temporary = createTemporaryFile();
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 upload（upload）：copy(file, temporary, originalName, extension, contentType)（文件数据、上传内容的临时文件、原始文件名）。
            Upload upload = copy(file, temporary, originalName, extension, contentType);
            // 核对实际文件头与允许格式，拒绝声明与内容不一致的上传。
            if ((extension.equals("pdf") && !startsWith(upload.signature(), "%PDF-".getBytes()))
                    // 核对实际文件头与允许格式，拒绝声明与内容不一致的上传；此项与上方条件共同决定是否允许继续。
                    || (extension.equals("docx") && !startsWith(upload.signature(), new byte[] {'P', 'K'}))) {
                // 输入字段或业务规则校验失败的错误。
                throw invalid("The file content signature does not match its MIME type.");
            }
            // 返回upload。
            return upload;
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch (RuntimeException exception) {
            // 尽力清理本次临时副本，失败只记日志保留原业务结果。
            deleteTemporaryFile(temporary, 0);
            // 向上层传播本次失败，避免报告业务成功。
            throw exception;
        }
    }

    // 逐段复制知识文件，同时限制大小并累计摘要和文件头。
    private Upload copy(MultipartFile file, Path target, String name, String extension,
            // 声明或接收 contentType：文件 MIME 类型。
            String contentType) {
        // 计算并保存 digest（SHA-256 摘要累积器）：sha256()（文件内容 SHA-256 摘要）。
        MessageDigest digest = sha256();
        // 建立 signature（文件头魔数）：字节缓冲区。
        byte[] signature = new byte[16];
        // 计算并保存 signatureLength（已保存的文件头长度）：0。
        int signatureLength = 0;
        // 计算并保存 total（总量）：0。
        long total = 0;
        // 建立 buffer（分段读写缓冲区）：字节缓冲区。
        byte[] buffer = new byte[8192];
        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (InputStream input = file.getInputStream();
                // 计算并保存 output（目标输出流）：临时文件输出流。
                OutputStream output = Files.newOutputStream(target, StandardOpenOption.TRUNCATE_EXISTING)) {
            // 声明或接收 read：本次实际读取的字节数。
            int read;
            // 根据分段读写缓冲区判断是否进入本分支（(read = input.read(buffer)) != -1)）。
            while ((read = input.read(buffer)) != -1) {
                // 累计实际读取字节数，后续据此校验真实流大小和上传上限。
                total += read;
                // 实际文件大小必须落在允许范围内。
                if (total > MAX_SIZE_BYTES) {
                    // 输入字段或业务规则校验失败的错误。
                    throw invalid("The knowledge file must not exceed 10 MiB.");
                }
                // 计算并保存 copied（已复制文件的摘要与大小）：Math.min(read, signature.length - signatureLength)（本次实际读取的字节数、文件头魔数、已保存的文件头长度）。
                int copied = Math.min(read, signature.length - signatureLength);
                // 根据已复制文件的摘要与大小判断是否进入本分支（copied > 0)）。
                if (copied > 0) {
                    // 只复制已读到且属于目标缓冲区范围的文件头字节。
                    System.arraycopy(buffer, 0, signature, signatureLength, copied);
                    // 推进已保存的文件头长度，用于后续边界、序号或预算判断。
                    signatureLength += copied;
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
            throw invalid("The knowledge file could not be read.");
        }
        // 根据总量判断是否进入本分支（total==0）；条件触发则输入字段或业务规则校验失败的错误。
        if(total==0)throw invalid("The knowledge file must not be empty.");
        // 计算并保存 actualSignature（实际读到的文件头魔数）：java.util.Arrays.copyOf(signature, signatureLength)（文件头魔数、已保存的文件头长度）。
        byte[] actualSignature = java.util.Arrays.copyOf(signature, signatureLength);
        // 返回Upload 数据。
        return new Upload(target, name, extension, contentType, total, digest.digest(), actualSignature);
    }

    // 使用 UTC 年月和随机 UUID 生成服务端对象路径。
    private String objectKey(long sourceId, String extension) {
        // 计算并保存 today（UTC 日期）：LocalDate中的当前 UTC 时间。
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        // 返回"knowledge/%d/%d/%02d/%s.%s".formatted(。
        return "knowledge/%d/%d/%02d/%s.%s".formatted(
                // 读取UTC 日期提供的 getYear 值，供当前校验或结果映射使用。
                sourceId, today.getYear(), today.getMonthValue(), UUID.randomUUID(), extension);
    }

    // 创建仅供本次文件检查和上传使用的临时副本。
    private Path createTemporaryFile() {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 返回本次操作专用临时文件。
            return Files.createTempFile("smart-mall-knowledge-", ".upload");
        }
        // 捕获流读取或临时文件 IO 失败，转换业务错误或记录清理日志。
        catch (IOException exception) {
            // 本地临时资源等内部能力不可用。
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "Temporary upload storage is unavailable.");
        }
    }

    // 尽力清理本次临时副本，失败只记日志保留原业务结果。
    private void deleteTemporaryFile(Path path, long fileId) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 只清理本次临时副本，文件不存在时不影响结果。
            Files.deleteIfExists(path);
        }
        // 捕获流读取或临时文件 IO 失败，转换业务错误或记录清理日志。
        catch (IOException exception) {
            // 记录任务或文件标识及安全错误分类，便于排查且不输出私有文件正文。
            LOG.warn("knowledge_temporary_file_cleanup_failed fileId={}",
                    // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段尽力清理本次临时副本，失败只记日志保留原业务结果。
                    Long.toUnsignedString(fileId));
        }
    }

    // 去除文件名首尾空白并拒绝路径分隔符、控制字符和非法长度。
    private String normalizeName(String value) {
        // 计算并保存 name（待校验名称）：value == null ? "" : value.trim()（待校验值）。
        String name = value == null ? "" : value.trim();
        // 根据待校验名称判断是否进入本分支（name.isEmpty() || name.length() > 255 || name.contains("/") || name.contains("\\"))）。
        if (name.isEmpty() || name.length() > 255 || name.contains("/") || name.contains("\\")) {
            // 输入字段或业务规则校验失败的错误。
            throw invalid("The original filename is invalid.");
        }
        // 根据待校验名称判断是否进入本分支（name.chars().anyMatch(Character::isISOControl)）；条件触发则输入字段或业务规则校验失败的错误。
        if(name.chars().anyMatch(Character::isISOControl))throw invalid("The original filename is invalid.");
        // 返回待校验名称。
        return name;
    }

    // 从原文件名提取并转小写扩展名。
    private String extension(String name) {
        // 计算并保存 dot（文件扩展名分隔位置）：name.lastIndexOf('.')（待校验名称）。
        int dot = name.lastIndexOf('.');
        // 返回dot <= 0 || dot == name.length() - 1 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT)（文件扩展名分隔位置、待校验名称）。
        return dot <= 0 || dot == name.length() - 1 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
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
        // 返回(parameter >= 0 ? value.substring(0, parameter) : value).trim().toLowerCase(Locale.ROOT)（MIME 参数分隔位置、待校验值）。
        return (parameter >= 0 ? value.substring(0, parameter) : value).trim().toLowerCase(Locale.ROOT);
    }

    // 逐字节检查文件头是否与预期魔数一致。
    private boolean startsWith(byte[] value, byte[] prefix) {
        // 根据预期文件头前缀判断是否进入本分支（value.length < prefix.length)）。
        if (value.length < prefix.length) {
            // 返回未命中或不符合条件，调用方不得把该结果当作已成功处理。
            return false;
        }
        // 按明确的起止边界逐项遍历，检查当前页、字符、片段或向量下标。
        for (int i = 0; i < prefix.length; i++) {
            // 根据预期文件头前缀判断是否进入本分支（value[i] != prefix[i])）。
            if (value[i] != prefix[i]) {
                // 返回未命中或不符合条件，调用方不得把该结果当作已成功处理。
                return false;
            }
        }
        // 所有前置检查通过，返回本次条件成立或操作已命中的结果。
        return true;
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

    // 构造输入字段或业务规则校验失败的错误。
    private ApiException invalid(String message) {
        // 输入文件或业务条件违反规则。
        return new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }

    // 已校验临时文件、大小、文件头和摘要的内部快照。
    private record Upload(Path temporaryFile, String originalName, String extension,
            // 声明或接收 contentType：文件 MIME 类型；sizeBytes：文件字节数；contentHash：内容摘要；signature：文件头魔数。
            String contentType, long sizeBytes, byte[] contentHash, byte[] signature) {
    }
}
