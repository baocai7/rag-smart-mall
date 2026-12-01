// 声明审计导出后台任务所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.application;

// 引入 AuditLogEntry：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogEntry;
// 引入 AuditLogQuery：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogQuery;
// 引入 AuditLogRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.AuditLogRepository;
// 引入 FileObjectStorageService：文件对象存储模块提供的类型或工具。
import com.example.smartmall.file.application.FileObjectStorageService;
// 引入 JsonNode：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 ObjectMapper：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 BufferedWriter：读写导出流并处理 I/O 失败。
import java.io.BufferedWriter;
// 引入 IOException：读写导出流并处理 I/O 失败。
import java.io.IOException;
// 引入 StandardCharsets：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.charset.StandardCharsets;
// 引入 Files：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.file.Files;
// 引入 Path：处理 UTF-8 文本、二进制缓冲区或临时导出文件。
import java.nio.file.Path;
// 引入 MessageDigest：使用安全随机源、摘要算法及密码学异常。
import java.security.MessageDigest;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 ZoneOffset：处理业务时间、时区及有效期。
import java.time.ZoneOffset;
// 引入 ArrayList：使用集合、可选值、编码及文本工具。
import java.util.ArrayList;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 UUID：使用集合、可选值、编码及文本工具。
import java.util.UUID;
// 引入 Logger：记录后台处理或依赖故障的诊断日志。
import org.slf4j.Logger;
// 引入 LoggerFactory：记录后台处理或依赖故障的诊断日志。
import org.slf4j.LoggerFactory;
// 引入 ConditionalOnProperty：按配置决定是否启用组件。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入 Scheduled：为后台导出扫描配置定时执行。
import org.springframework.scheduling.annotation.Scheduled;
// 引入 Component：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Component;

// 注册可注入的基础设施或后台任务组件。
@Component
// 仅在该配置条件满足时启用审计导出后台组件。
@ConditionalOnProperty(prefix = "smart-mall.admin.audit-export", name = "enabled",
        // 更新havingValue为约定的文本或状态常量。
        havingValue = "true", matchIfMissing = true)
// 审计导出后台任务：领取已批准任务，将选定日志生成防公式注入的 CSV 并上传；定期清理过期与失败遗留文件。
public class AuditExportWorkerService {
    // 约定 MAX_EXPORT_ROWS：单次审计导出允许的最大记录数。
    private static final int MAX_EXPORT_ROWS = 100_000;
    // 取得LoggerFactory经 getLogger 处理得到的业务值，保存为诊断日志器供后续使用。
    private static final Logger log = LoggerFactory.getLogger(AuditExportWorkerService.class);
    // 声明审计日志数据仓储依赖，由构造器注入后供业务使用。
    private final AuditLogRepository repository;
    // 声明文件对象存储服务依赖，由构造器注入后供业务使用。
    private final FileObjectStorageService storage;
    // 声明JSON 编解码器依赖，由构造器注入后供业务使用。
    private final ObjectMapper mapper;
    // 声明导出任务允许的最长运行秒数依赖，由构造器注入后供业务使用。
    private final int maxRunningAgeSeconds;

    // 由 Spring 注入构造器或测试需要的依赖实例。
    @org.springframework.beans.factory.annotation.Autowired
    // 通过构造器接收审计导出后台任务所需依赖，并保存供后续业务调用。
    public AuditExportWorkerService(AuditLogRepository repository, FileObjectStorageService storage,
            // 接收JSON 编解码器，供本方法或记录组件使用。
            ObjectMapper mapper,
            // 从外部配置读取此依赖参数，并采用声明的默认值。
            @org.springframework.beans.factory.annotation.Value("${smart-mall.admin.audit-export.max-running-age-seconds:900}") int maxRunningAgeSeconds) {
        // 若当前数据与业务边界比较所得的判定，立即返回或拒绝继续处理。
        if (maxRunningAgeSeconds < 1) throw new IllegalArgumentException("Audit export running age must be positive");
        // 保存审计日志数据仓储依赖或配置，供实例方法复用。
        this.repository = repository;
        // 保存文件对象存储服务依赖或配置，供实例方法复用。
        this.storage = storage;
        // 保存JSON 编解码器依赖或配置，供实例方法复用。
        this.mapper = mapper;
        // 保存导出任务允许的最长运行秒数依赖或配置，供实例方法复用。
        this.maxRunningAgeSeconds = maxRunningAgeSeconds;
    }

    // 通过构造器接收审计导出后台任务所需依赖，并保存供后续业务调用。
    public AuditExportWorkerService(AuditLogRepository repository, FileObjectStorageService storage, ObjectMapper mapper) {
        // 委托完整构造器初始化，并显式提供此调用采用的默认参数。
        this(repository, storage, mapper, 900);
    }

    // 按配置的初始延迟和固定间隔扫描后台任务。
    @Scheduled(initialDelayString = "${smart-mall.admin.audit-export.initial-delay-ms:15000}",
            // 更新fixedDelayString为约定的文本或状态常量。
            fixedDelayString = "${smart-mall.admin.audit-export.scan-interval-ms:10000}")
    // 领取已审核的导出任务，生成 CSV、上传对象并完成任务状态。
    public void poll() {
        // 取得约定的文本或状态常量，保存为随机令牌或任务领取标识供后续使用。
        String token = "audit-" + UUID.randomUUID();
        // 取得原子领取一条已批准且可执行的导出任务的结果，保存为已领取的导出任务供后续使用。
        AuditLogRepository.AuditExportJob job = repository.claimApprovedExport(token);
        // 若已领取的导出任务为空，立即返回或拒绝继续处理。
        if (job == null) return;
        // 先将导出临时文件路径设为空，后续仅在实际取得资源后才清理或使用。
        Path source = null;
        // 初始化导出文件元数据 ID，供后续记录处理进度或判定清理范围。
        long fileId = 0;
        // 先将对象存储中的文件键设为空，后续仅在实际取得资源后才清理或使用。
        String objectKey = null;
        // 初始化文件元数据是否已激活，供后续记录处理进度或判定清理范围。
        boolean activated = false;
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 更新导出临时文件路径为按当前业务参数计算或拼接得到的值。
            source = Files.createTempFile("audit-export-", ".csv");
            // 取得按已审批的筛选范围读取待导出审计日志的结果，保存为审计导出后台任务记录列表供后续使用。
            List<AuditLogEntry> rows = repository.findForExport(query(job.scopeJson()));
            // 若导出记录数超过允许上限，进入此分支处理。
            if (rows.size() > MAX_EXPORT_ROWS) {
                // 抛出 IllegalStateException，阻止无效数据或失败状态继续处理。
                throw new IllegalStateException("Audit export exceeds the row limit.");
            }
            // 传入逐行输出已选审计字段，并对每个单元格做 CSV 转义的结果，对应上方调用或结果构造中的参数。
            writeCsv(source, rows);
            // 取得Files经 readAllBytes 处理得到的业务值，保存为文件或文本的字节数据供后续使用。
            byte[] bytes = Files.readAllBytes(source);
            // 更新导出文件元数据 ID为文件对象存储服务中的nextId。
            fileId = storage.nextId();
            // 更新对象存储中的文件键为约定的文本或状态常量。
            objectKey = "audit-export/" + Long.toUnsignedString(job.id()) + ".csv";
            // 建立待上传文件元数据并记录大小及摘要。
            storage.createUploading(fileId, objectKey, "audit-export-" + job.id() + ".csv",
                    // 传入约定的文本或状态常量、当前表达式确定的业务值、计算导出文件字节的 SHA-256 摘要的结果、约定的文本或状态常量、已领取的导出任务中的申请人 ID，按上方方法或记录构造器的参数顺序绑定。
                    "text/csv; charset=utf-8", bytes.length, sha256(bytes), "EXPORT", job.requestedBy());
            // 将已完成转义的 UTF-8 CSV 临时文件上传到本次导出对象键。
            storage.put(objectKey, source, "text/csv; charset=utf-8");
            // 将文件元数据标记为可用。
            storage.activate(fileId);
            // 记录元数据已激活，后续失败时据此决定是否还需清理可用文件元数据。
            activated = true;
            // 若导出任务完成状态的条件更新失败，进入此分支处理。
            if (!repository.completeExport(job.id(), fileId, LocalDateTime.now(ZoneOffset.UTC).plusHours(24))) {
                // 传入导出未正常完成时清理对象，并标记或移除相应文件元数据的结果，对应上方调用或结果构造中的参数。
                cleanupArtifact(fileId, objectKey, true);
                // 将导出任务标记失败并记录允许的错误码。
                repository.failExport(job.id(), "EXPORT_COMPLETION_CONFLICT");
                // 记录事件标识和诊断参数，供定位后台处理或依赖故障。
                log.warn("audit_export_completion_lost jobId={}", Long.toUnsignedString(job.id()));
            }
        // 捕获本次处理失败，执行下方错误转换、失败标记或资源清理。
        } catch (Exception ex) {
            // 若当前数据与业务边界比较所得的判定，进入此分支处理。
            if (fileId != 0) {
                // 传入导出未正常完成时清理对象，并标记或移除相应文件元数据的结果，对应上方调用或结果构造中的参数。
                cleanupArtifact(fileId, objectKey, activated);
            }
            // 将导出任务标记失败并记录允许的错误码。
            repository.failExport(job.id(), "EXPORT_GENERATION_FAILED");
            // 记录事件标识和诊断参数，供定位后台处理或依赖故障。
            log.error("audit_export_failed jobId={} exceptionType={}",
                    // 传入ID 的无符号十进制文本，避免前端数字精度丢失、ex经 getClass 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                    Long.toUnsignedString(job.id()), ex.getClass().getSimpleName());
        // 无论成功失败都释放本次处理持有的临时资源。
        } finally {
            // 退出生成流程后尝试删除临时 CSV；临时文件清理失败不覆盖主要任务结果。
            if (source != null) try { Files.deleteIfExists(source); } catch (IOException ignored) { }
        }
    }

    // 按配置的初始延迟和固定间隔扫描后台任务。
    @Scheduled(initialDelayString = "${smart-mall.admin.audit-export.cleanup-initial-delay-ms:60000}",
            // 更新fixedDelayString为约定的文本或状态常量。
            fixedDelayString = "${smart-mall.admin.audit-export.cleanup-interval-ms:60000}")
    // 删除过期导出对象和元数据，再标记申请已过期。
    public void cleanupExpired() {
        // 逐项处理批量查询需要清理的过期导出记录的结果，使每条记录遵循相同业务规则。
        for (AuditLogRepository.ExpiredAuditExport expired : repository.findExpiredExports(50)) {
            // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
            try {
                // 存在过期对象键时删除存储对象，失败则保留记录以供后续扫描重试。
                if (expired.objectKey() != null) storage.delete(expired.objectKey());
                // 对象删除成功后清理对应文件元数据，避免继续暴露下载入口。
                if (expired.fileId() != null) storage.deleteMetadata(expired.fileId());
                // 仅在存储清理完成后迁移过期状态；条件更新失败时跳过本条记录。
                if (!repository.markExpired(expired.id())) continue;
            // 处理运行时失败；按本分支释放资源、记录清理故障或保持原异常。
            } catch (RuntimeException ex) {
                // 记录事件标识和诊断参数，供定位后台处理或依赖故障。
                log.error("audit_export_cleanup_failed jobId={} exceptionType={}",
                        // 传入ID 的无符号十进制文本，避免前端数字精度丢失、ex经 getClass 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                        Long.toUnsignedString(expired.id()), ex.getClass().getSimpleName());
            }
        }
    }

    // 按配置的初始延迟和固定间隔扫描后台任务。
    @Scheduled(initialDelayString = "${smart-mall.admin.audit-export.cleanup-initial-delay-ms:60000}",
            // 更新fixedDelayString为约定的文本或状态常量。
            fixedDelayString = "${smart-mall.admin.audit-export.cleanup-interval-ms:60000}")
    // 终止超时导出任务，并重试清理失败任务遗留的对象。
    public void cleanupFailedArtifacts() {
        // Recovery terminates jobs past the configured age; it never regenerates an approved export.
        // 每轮最多终止 50 条超过运行时长上限的任务；这里只标记失败，不重新生成导出。
        repository.failStaleExports(maxRunningAgeSeconds, 50);
        // 逐项处理查找当前桶中失败导出任务遗留的文件对象的结果，使每条记录遵循相同业务规则。
        for (AuditLogRepository.FailedExportArtifact artifact : repository.findFailedExportArtifacts(storage.bucket(), 50)) {
            // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
            try {
                // 删除对象存储中的导出文件。
                storage.delete(artifact.objectKey());
                // 确认文件对象删除后标记元数据已清理。
                repository.markFailedExportArtifactDeleted(artifact.jobId(), artifact.fileId(), storage.bucket());
            // 处理运行时失败；按本分支释放资源、记录清理故障或保持原异常。
            } catch (RuntimeException failure) {
                // Keep metadata eligible for the next scan if storage or metadata cleanup failed.
                // 记录事件标识和诊断参数，供定位后台处理或依赖故障。
                log.warn("audit_export_failed_artifact_cleanup_failed jobId={} fileId={} exceptionType={}",
                        // 传入待清理的失败导出文件中的导出任务 ID、待清理的失败导出文件中的导出文件元数据 ID、failure经 getClass 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                        artifact.jobId(), artifact.fileId(), failure.getClass().getSimpleName());
            }
        }
    }

    // 构造并校验查询条件，限定筛选范围及读取上限。
    private AuditLogQuery query(String scopeJson) throws IOException {
        // 取得读取tree的结果，保存为导出筛选条件供后续使用。
        JsonNode filters = mapper.readTree(scopeJson).path("filters");
        // 构造并返回AuditLogQuery对象，字段按下方实参组织。
        return new AuditLogQuery(longValue(filters, "actorUserId"), text(filters, "actionCode"),
                // 传入去除正文首尾空白，并校验必填和长度上限的结果、去除正文首尾空白，并校验必填和长度上限的结果、去除正文首尾空白，并校验必填和长度上限的结果，按上方方法或记录构造器的参数顺序绑定。
                text(filters, "targetType"), text(filters, "targetId"), text(filters, "resultCode"),
                // 传入去除正文首尾空白，并校验必填和长度上限的结果、解析可选 ISO 本地日期时间的结果、解析可选 ISO 本地日期时间的结果、空值、空值、按当前业务参数计算或拼接得到的值，按上方方法或记录构造器的参数顺序绑定。
                text(filters, "traceId"), date(filters, "from"), date(filters, "to"), null, null, MAX_EXPORT_ROWS + 1);
    }

    // 逐行输出已选审计字段，并对每个单元格做 CSV 转义。
    private void writeCsv(Path target, List<AuditLogEntry> rows) throws IOException {
        // 以 UTF-8 打开 CSV 写入流，离开此块时自动关闭。
        try (BufferedWriter out = Files.newBufferedWriter(target, StandardCharsets.UTF_8)) {
            // 向 CSV 文件写入表头、转义后的数据或行分隔符。
            out.write("id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,before_json,after_json,created_at\n");
            // 逐项处理审计导出后台任务记录列表，使每条记录遵循相同业务规则。
            for (AuditLogEntry row : rows) {
                // 取得List经 of 处理得到的业务值，保存为待聚合的数据供后续使用。
                List<String> values = List.of(Long.toUnsignedString(row.id()), safe(row.traceId()),
                        // 传入根据当前数据与业务边界比较所得的判定选择约定的文本或状态常量或ID 的无符号十进制文本，避免前端数字精度丢失，对应上方调用或结果构造中的参数。
                        row.actorUserId() == null ? "" : Long.toUnsignedString(row.actorUserId()),
                        // 传入把空字符串字段转换为空文本，供 CSV 输出的结果、把空字符串字段转换为空文本，供 CSV 输出的结果、把空字符串字段转换为空文本，供 CSV 输出的结果、把空字符串字段转换为空文本，供 CSV 输出的结果，按上方方法或记录构造器的参数顺序绑定。
                        safe(row.actorRoleCode()), safe(row.actionCode()), safe(row.targetType()), safe(row.targetId()),
                        // 传入把空字符串字段转换为空文本，供 CSV 输出的结果、把空字符串字段转换为空文本，供 CSV 输出的结果、把空字符串字段转换为空文本，供 CSV 输出的结果、单条查询结果经 createdAt 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                        safe(row.resultCode()), safe(row.beforeJson()), safe(row.afterJson()), row.createdAt().toString());
                // 向 CSV 文件写入表头、转义后的数据或行分隔符。
                out.write(values.stream().map(this::csv).reduce((a, b) -> a + "," + b).orElse(""));
                // 向 CSV 文件写入表头、转义后的数据或行分隔符。
                out.write('\n');
            }
        }
    }

    // 识别首个有效字符以阻止公式注入，再双引号转义单元格。
    private String csv(String value) {
        // 若当前待校验值为空，立即返回或拒绝继续处理。
        if (value == null) return "";
        // 初始化第一个非空白且非控制字符的位置，供后续记录处理进度或判定清理范围。
        int firstSignificant = 0;
        // 在数据长度、数量或结构不符合当前约束时重复推进当前位置。
        while (firstSignificant < value.length()
                // 继续以且组合条件：当前位置仍是空白或控制字符，需要继续寻找有效首字符。
                && (Character.isWhitespace(value.charAt(firstSignificant))
                        // 继续以或组合条件：当前位置仍是空白或控制字符，需要继续寻找有效首字符。
                        || Character.isISOControl(value.charAt(firstSignificant)))) {
            // 越过空白或控制字符，继续检查真正决定是否触发电子表格公式的首字符。
            firstSignificant++;
        }
        // 若首个有效字符可能被电子表格解释为公式前缀，进入此分支处理。
        if (firstSignificant < value.length() && "=+-@".indexOf(value.charAt(firstSignificant)) >= 0) {
            // 对以公式触发字符开头的单元格加单引号前缀，阻止电子表格执行其内容。
            value = "'" + value;
        }
        // 把字段内部双引号加倍转义，并用外层双引号包围整个 CSV 单元格。
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    // 导出未正常完成时清理对象，并标记或移除相应文件元数据。
    private void cleanupArtifact(long fileId, String objectKey, boolean activated) {
        // 若对象存储中的文件键有值，进入此分支处理。
        if (objectKey != null) {
            // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
            try { storage.delete(objectKey); } catch (RuntimeException cleanupError) {
                // 记录事件标识和诊断参数，供定位后台处理或依赖故障。
                log.error("audit_export_object_cleanup_failed fileId={} exceptionType={}",
                        // 传入ID 的无符号十进制文本，避免前端数字精度丢失、cleanupError经 getClass 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                        Long.toUnsignedString(fileId), cleanupError.getClass().getSimpleName());
            }
        }
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try { storage.fail(fileId); } catch (RuntimeException ignored) { }
        // 若文件元数据是否已激活，进入此分支处理。
        if (activated) {
            // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
            try { storage.deleteMetadata(fileId); } catch (RuntimeException cleanupError) {
                // 记录事件标识和诊断参数，供定位后台处理或依赖故障。
                log.error("audit_export_metadata_cleanup_failed fileId={} exceptionType={}",
                        // 传入ID 的无符号十进制文本，避免前端数字精度丢失、cleanupError经 getClass 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                        Long.toUnsignedString(fileId), cleanupError.getClass().getSimpleName());
            }
        }
    }

    // 把空字符串字段转换为空文本，供 CSV 输出。
    private static String safe(String value) { return value == null ? "" : value; }

    // 计算导出文件字节的 SHA-256 摘要。
    private byte[] sha256(byte[] bytes) throws Exception { return MessageDigest.getInstance("SHA-256").digest(bytes); }
    // 去除正文首尾空白，并校验必填和长度上限。
    private static String text(JsonNode node, String name) { return node.hasNonNull(name) ? node.get(name).asText() : null; }
    // 从 JSON 可选字段读取无符号整数。
    private static Long longValue(JsonNode node, String name) {
        // 取得去除正文首尾空白，并校验必填和长度上限的结果，保存为当前待校验值供后续使用。
        String value = text(node, name); return value == null ? null : Long.parseUnsignedLong(value);
    }
    // 解析可选 ISO 本地日期时间。
    private static LocalDateTime date(JsonNode node, String name) {
        // 取得去除正文首尾空白，并校验必填和长度上限的结果，保存为当前待校验值供后续使用。
        String value = text(node, name); return value == null ? null : LocalDateTime.parse(value);
    }
}
