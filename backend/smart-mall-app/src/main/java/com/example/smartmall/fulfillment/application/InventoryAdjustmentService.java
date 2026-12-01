// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 引入 FulfillmentIdGenerator，用于为履约持久化记录提供全局编号的端口。
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
// 引入 InventoryAdjustment，用于保存库存调整数量版本操作者和请求摘要，供审计与幂等重放。
import com.example.smartmall.fulfillment.domain.InventoryAdjustment;
// 引入 InventoryAdjustmentRepository，用于定义授权库存锁定、现存量版本更新及幂等调整流水读写的数据访问契约。
import com.example.smartmall.fulfillment.domain.InventoryAdjustmentRepository;
// 引入 LockedInventoryBalance，用于封装事务锁定的库存余额数量及乐观版本。
import com.example.smartmall.fulfillment.domain.LockedInventoryBalance;
// 引入 WarehouseAccessScope，用于表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 TraceContext，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.trace.TraceContext;
// 引入 TraceIdGenerator，用于生成符合链路追踪格式的编号。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 ObjectMapper，用于将快照事件或测试载荷转换为 JSON 的工具。
import com.fasterxml.jackson.databind.ObjectMapper;
// 使用 MessageDigest 生成安全随机凭证或计算请求摘要。
import java.security.MessageDigest;
// 使用 NoSuchAlgorithmException 生成安全随机凭证或计算请求摘要。
import java.security.NoSuchAlgorithmException;
// 使用 LocalDateTime 表示或计算业务时间。
import java.time.LocalDateTime;
// 使用 ZoneOffset 表示或计算业务时间。
import java.time.ZoneOffset;
// 使用 Arrays 保存集合可选结果或处理编码。
import java.util.Arrays;
// 使用 Map 保存集合可选结果或处理编码。
import java.util.Map;
// 使用 TreeMap 保存集合可选结果或处理编码。
import java.util.TreeMap;
// 引入 DuplicateKeyException，用于数据库唯一键冲突异常，模拟并发写入或重复扣减。
import org.springframework.dao.DuplicateKeyException;
// 使用 DataAccessException 识别数据库故障或唯一键竞争。
import org.springframework.dao.DataAccessException;
// 引入 Service，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Service;
// 引入 PlatformTransactionManager，用于测试事务管理器，用提交与回滚回调核验事务行为。
import org.springframework.transaction.PlatformTransactionManager;
// 使用 TransactionDefinition 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionDefinition;
// 使用 TransactionException 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionException;
// 引入 TransactionTemplate，用于围绕回调代码建立提交回滚边界的事务模板。
import org.springframework.transaction.support.TransactionTemplate;

// 将业务编排服务交给 Spring 容器管理。
@Service
// 按仓库范围与乐观版本调整现存库存，记录审计流水并校验幂等重放。
public class InventoryAdjustmentService {

    // 保存本模块持久化访问接口依赖或数据，供本类方法复用。
    private final InventoryAdjustmentRepository repository;
    // 保存业务记录编号生成器依赖或数据，供本类方法复用。
    private final FulfillmentIdGenerator idGenerator;
    // 保存链路追踪编号生成器依赖或数据，供本类方法复用。
    private final TraceIdGenerator traceIdGenerator;
    // 保存当前权限与仓库范围复验服务依赖或数据，供本类方法复用。
    private final InventoryManagementAuthorization authorization;
    // 保存JSON 序列化与反序列化工具依赖或数据，供本类方法复用。
    private final ObjectMapper objectMapper;
    // 保存显式管理事务边界的模板依赖或数据，供本类方法复用。
    private final TransactionTemplate transactionTemplate;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public InventoryAdjustmentService(
            // 声明本模块持久化访问接口。
            InventoryAdjustmentRepository repository,
            // 声明业务记录编号生成器。
            FulfillmentIdGenerator idGenerator,
            // 声明链路追踪编号生成器。
            TraceIdGenerator traceIdGenerator,
            // 声明当前权限与仓库范围复验服务。
            InventoryManagementAuthorization authorization,
            // 声明JSON 序列化与反序列化工具。
            ObjectMapper objectMapper,
            // 声明事务管理器。
            PlatformTransactionManager transactionManager) {
        // 保存构造注入的本模块持久化访问接口，供后续业务步骤复用。
        this.repository = repository;
        // 保存构造注入的业务记录编号生成器，供后续业务步骤复用。
        this.idGenerator = idGenerator;
        // 保存构造注入的链路追踪编号生成器，供后续业务步骤复用。
        this.traceIdGenerator = traceIdGenerator;
        // 保存构造注入的当前权限与仓库范围复验服务，供后续业务步骤复用。
        this.authorization = authorization;
        // 保存构造注入的JSON 序列化与反序列化工具，供后续业务步骤复用。
        this.objectMapper = objectMapper;
        // 基于注入事务管理器创建显式事务模板，后续写操作通过它控制事务边界。
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        // 为业务写入启用独立新事务，避免复用上层可能已有的事务。
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        // 使用读已提交隔离级别，让事务内复验可以读取最新已提交的权限。
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        // 限制事务最长执行时间，避免长期持有业务行锁。
        this.transactionTemplate.setTimeout(5);
    }

    // 校验库存调整参数，在实时仓库授权下事务写入并支持幂等重放。
    public InventoryAdjustmentResult adjust(AdjustInventoryCommand command) {
        // 准备库存余额编号：把外部编号解析为正整数并统一报告参数错误所得结果。
        long inventoryId = positiveId(command.inventoryId());
        // 准备本次库存增减值：要求现存库存调整量非空且不为零所得结果。
        int delta = requireDelta(command.deltaOnHand());
        // 准备数据版本号：要求非负且可安全递增的版本号所得结果。
        int version = requireVersion(command.version());
        // 准备本次操作原因：要求填写原因并限制规范化后的长度所得结果。
        String reason = requireReason(command.reason());
        // 准备本次使用的键值：要求提供长度合格的幂等键并清理首尾空白所得结果。
        String key = requireIdempotencyKey(command.idempotencyKey());
        // 准备用于比较幂等请求的摘要：按固定字段顺序序列化请求并计算 SHA-256 幂等摘要所得结果。
        byte[] requestHash = requestHash(inventoryId, delta, version, reason);

        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
            try {
                // 返回防止事务模板异常返回空结果被当成成功所得结果。
                return requireResult(transactionTemplate.execute(status -> {
                    // 准备本次鉴权得到的仓库访问范围：读取当前数据库授权，取得可访问的仓库范围所得结果。
                    WarehouseAccessScope scope = authorization.requireCurrentScope();
                    // 准备本次处理结果：锁定授权库存并核验版本和预占下限，更新现存量及调整流水所得结果。
                    InventoryAdjustmentResult result = create(scope, scope.userId(), inventoryId,
                            // 按调用顺序传入本次库存增减值、数据版本号、本次操作原因、本次使用的键值、用于比较幂等请求的摘要。
                            delta, version, reason, key, requestHash);
                    // 复验当前身份权限并再次锁定仍可访问的库存。
                    recheckInventory(scope, inventoryId);
                    // 返回本次处理结果。
                    return result;
                }));
            // 捕获数据库唯一键竞争；此处按流程重查匹配幂等记录或返回业务冲突。
            } catch (DuplicateKeyException exception) {
                // The failed transaction has rolled back. A raced replay gets fresh admission
                // and warehouse checks in its own transaction, including before returning data.
                // 返回防止事务模板异常返回空结果被当成成功所得结果。
                return requireResult(transactionTemplate.execute(status -> {
                    // 准备本次鉴权得到的仓库访问范围：读取当前数据库授权，取得可访问的仓库范围所得结果。
                    WarehouseAccessScope scope = authorization.requireCurrentScope();
                    // 复验当前身份权限并再次锁定仍可访问的库存。
                    recheckInventory(scope, inventoryId);
                    // 准备并发请求先写入的幂等记录：查询该幂等键对应的历史处理记录所得结果。
                    InventoryAdjustment raced = repository.findByIdempotencyKey(key)
                            // 缺少所需数据时抛出对应业务异常，停止继续处理。
                            .orElseThrow(() -> conflict(
                                    // 传入本分支使用的固定文本说明或测试载荷片段。
                                    "Inventory adjustment conflicted with another request."));
                    // 准备本次处理结果：校验原请求主体与摘要，决定重放原结果或报告幂等冲突所得结果。
                    InventoryAdjustmentResult result = replayOrConflict(
                            // 按调用顺序传入并发请求先写入的幂等记录、本次鉴权得到的仓库访问范围中的用户编号、用于比较幂等请求的摘要。
                            raced, scope.userId(), requestHash);
                    // 复验当前身份权限并再次锁定仍可访问的库存。
                    recheckInventory(scope, inventoryId);
                    // 返回本次处理结果。
                    return result;
                }));
            }
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 以“从当前登录主体和数据库取得库存管理权限与仓库范围，并提供最终复验中的预设的依赖不可用异常”终止当前流程，保留对应业务错误语义。
            throw InventoryManagementAuthorization.unavailable();
        }
    }

    // 防止事务模板异常返回空结果被当成成功。
    private InventoryAdjustmentResult requireResult(InventoryAdjustmentResult result) {
        // 本次处理结果未找到或未提供时进入错误或缺省处理。
        if (result == null) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Inventory adjustment returned no result.");
        }
        // 返回本次处理结果。
        return result;
    }

    // 在本次操作边界重新校验当前身份和对应权限，身份变化或撤权时抛错。
    private void recheckInventory(WarehouseAccessScope scope, long inventoryId) {
        // 准备当前读取或复验得到的值：在返回或写入边界重新确认身份与实时授权。
        WarehouseAccessScope current = authorization.recheck(scope);
        // 在当前授权仓库范围内锁定库存余额。
        repository.lockAccessibleInventory(current, inventoryId)
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> notFound("Inventory balance was not found."));
    }

    // 锁定授权库存并核验版本和预占下限，更新现存量及调整流水。
    private InventoryAdjustmentResult create(
            // 声明本次鉴权得到的仓库访问范围。
            WarehouseAccessScope scope,
            // 声明操作账号编号。
            long actorUserId,
            // 声明库存余额编号。
            long inventoryId,
            // 声明本次库存增减值。
            int delta,
            // 声明调用方期望的数据版本号。
            int expectedVersion,
            // 声明本次操作原因。
            String reason,
            // 声明本次使用的键值。
            String key,
            // 声明用于比较幂等请求的摘要。
            byte[] requestHash) {
        // 准备锁定后的库存余额：在当前授权仓库范围内锁定库存余额所得结果。
        LockedInventoryBalance balance = repository.lockAccessibleInventory(scope, inventoryId).orElse(null);
        // 锁定后的库存余额未找到或未提供时进入错误或缺省处理。
        if (balance == null) {
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            authorization.recheck(scope);
            // 当前范围内未找到资源，抛出未找到错误。
            throw notFound("Inventory balance was not found.");
        }
        // 准备此前已存在的记录或结果：查询该幂等键对应的历史处理记录所得结果。
        var existing = repository.findByIdempotencyKey(key);
        // 已存在同一幂等业务记录时进入重放或冲突判断，避免重复写入。
        if (existing.isPresent()) {
            // 校验幂等内容后返回原有结果，内容不同时报告冲突所得结果。
            return replayOrConflict(existing.get(), actorUserId, requestHash);
        }
        // 请求版本不等于锁定库存的当前版本时拒绝过期调整。
        if (balance.version() != expectedVersion) {
            // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
            throw conflict("Inventory version changed before adjustment.");
        }
        // 先使用 long 计算调整后现存量，防止 int 相加溢出绕过库存边界校验。
        long afterOnHand = (long) balance.onHandQuantity() + delta;
        // 库存数量无法覆盖预占或本次发货，或调整值越界时拒绝变更。
        if (afterOnHand < balance.reservedQuantity() || afterOnHand > Integer.MAX_VALUE) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(
                    // 在当前参数位置传入违反数量库存或时序业务约束。
                    ErrorCode.BUSINESS_RULE_VIOLATION,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Adjusted on-hand quantity must cover reserved quantity.");
        }
        // 按预期版本调整现存量并检查预占下限，未成功时拒绝调整。
        if (!repository.updateOnHand(inventoryId, expectedVersion, delta)) {
            // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
            throw conflict("Inventory version changed before adjustment.");
        }

        // 创建库存调整流水：保存库存调整数量版本操作者和请求摘要，供审计与幂等重放。
        InventoryAdjustment adjustment = new InventoryAdjustment(
                // 生成新的业务记录编号。
                idGenerator.nextId(),
                // 在当前参数位置传入库存余额编号。
                inventoryId,
                // 在当前参数位置传入锁定后的库存余额中的仓库编号。
                balance.warehouseId(),
                // 在当前参数位置传入锁定后的库存余额中的规格商品编号。
                balance.skuId(),
                // 在当前参数位置传入本次使用的键值。
                key,
                // 在当前参数位置传入用于比较幂等请求的摘要。
                requestHash,
                // 在当前参数位置传入本次库存增减值。
                delta,
                // 在当前参数位置传入锁定后的库存余额中的现存库存数量。
                balance.onHandQuantity(),
                // 已确认数值处于 int 范围后转换，作为调整后的现存量写入审计结果。
                (int) afterOnHand,
                // 在当前参数位置传入锁定后的库存余额中的预占库存数量。
                balance.reservedQuantity(),
                // 在当前参数位置传入调用方期望的数据版本号。
                expectedVersion,
                // 返回本次成功变更后的新版本号，下一次修改必须基于此版本。
                expectedVersion + 1,
                // 在当前参数位置传入本次操作原因。
                reason,
                // 在当前参数位置传入操作账号编号。
                actorUserId,
                // 优先复用格式合格的当前链路号，否则生成新编号。
                currentTraceId(),
                // 在当前参数位置传入按 UTC 记录当前库存流水创建时间。
                LocalDateTime.now(ZoneOffset.UTC));
        // 保存库存调整前后数量版本与幂等摘要。
        repository.insertAdjustment(adjustment);
        // 返回库存调整流水及是否重放标记，供接口输出调整前后数量和版本。
        return new InventoryAdjustmentResult(adjustment, false);
    }

    // 校验原请求主体与摘要，决定重放原结果或报告幂等冲突。
    private InventoryAdjustmentResult replayOrConflict(
            // 按调用顺序传入此前已存在的记录或结果、操作账号编号、用于比较幂等请求的摘要。
            InventoryAdjustment existing, long actorUserId, byte[] requestHash) {
        // 幂等调整记录必须属于当前操作者，后续同时比较请求摘要。
        if (existing.actorUserId() != actorUserId
                // 同时按字节内容比较本次请求与原记录的摘要，摘要不同即拒绝重放。
                || !Arrays.equals(existing.requestHash(), requestHash)) {
            // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
            throw conflict("Idempotency-Key was reused with a different adjustment request.");
        }
        // 返回库存调整流水及是否重放标记，供接口输出调整前后数量和版本。
        return new InventoryAdjustmentResult(existing, true);
    }

    // 按固定字段顺序序列化请求并计算 SHA-256 幂等摘要。
    private byte[] requestHash(long inventoryId, int delta, int version, String reason) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 初始化字段有序的摘要输入映射，用于按字段名稳定排序后计算摘要。
            Map<String, Object> canonical = new TreeMap<>();
            // 把本项字段或分组写入字段有序的摘要输入映射，供后续查找或摘要计算。
            canonical.put("deltaOnHand", delta);
            // 把本项字段或分组写入字段有序的摘要输入映射，供后续查找或摘要计算。
            canonical.put("inventoryId", inventoryId);
            // 把本项字段或分组写入字段有序的摘要输入映射，供后续查找或摘要计算。
            canonical.put("reason", reason);
            // 把本项字段或分组写入字段有序的摘要输入映射，供后续查找或摘要计算。
            canonical.put("version", version);
            // 返回计算用于稳定比较请求内容的 SHA-256 摘要所得结果。
            return sha256(objectMapper.writeValueAsBytes(canonical));
        // 捕获 Exception exception，按该业务入口的失败语义处理。
        } catch (Exception exception) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("Unable to hash inventory adjustment.", exception);
        }
    }

    // 把外部编号解析为正整数并统一报告参数错误。
    private long positiveId(String value) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备记录编号：输入文本清除首尾空白后的值。
            long id = Long.parseLong(value.trim());
            // 当记录编号不超过0 这一固定数值时处理此分支。
            if (id <= 0) {
                // 把零值负值或超界值转入统一的参数格式错误处理。
                throw new NumberFormatException();
            }
            // 返回记录编号。
            return id;
        // 捕获 RuntimeException exception，按该业务入口的失败语义处理。
        } catch (RuntimeException exception) {
            // 参数不符合声明的格式或范围，抛出校验错误。
            throw validation("inventoryId must be a positive integer.");
        }
    }

    // 要求现存库存调整量非空且不为零。
    private int requireDelta(Integer value) {
        // 当待处理的输入值等于空值，或待处理的输入值等于0 这一固定数值时处理此分支。
        if (value == null || value == 0) {
            // 参数不符合声明的格式或范围，抛出校验错误。
            throw validation("deltaOnHand must be a non-zero integer.");
        }
        // 返回待处理的输入值。
        return value;
    }

    // 要求非负且可安全递增的版本号。
    private int requireVersion(Integer value) {
        // 版本号必须为非负数且不能达到 int 上限，以便本次写入后安全递增。
        if (value == null || value < 0 || value == Integer.MAX_VALUE) {
            // 参数不符合声明的格式或范围，抛出校验错误。
            throw validation("version must be an integer between 0 and 2147483646.");
        }
        // 返回待处理的输入值。
        return value;
    }

    // 要求填写原因并限制规范化后的长度。
    private String requireReason(String value) {
        // 当待处理的输入值等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (value == null || value.isBlank()) {
            // 参数不符合声明的格式或范围，抛出校验错误。
            throw validation("reason is required.");
        }
        // 准备本次操作原因：输入文本清除首尾空白后的值。
        String reason = value.trim();
        // 当当前文本或字节数组的长度大于500 这一固定数值时处理此分支。
        if (reason.length() > 500) {
            // 参数不符合声明的格式或范围，抛出校验错误。
            throw validation("reason must contain at most 500 characters.");
        }
        // 返回本次操作原因。
        return reason;
    }

    // 要求提供长度合格的幂等键并清理首尾空白。
    private String requireIdempotencyKey(String value) {
        // 当待处理的输入值等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (value == null || value.isBlank()) {
            // 参数不符合声明的格式或范围，抛出校验错误。
            throw validation("Idempotency-Key is required.");
        }
        // 准备本次使用的键值：输入文本清除首尾空白后的值。
        String key = value.trim();
        // 当当前文本或字节数组的长度大于64 这一固定数值时处理此分支。
        if (key.length() > 64) {
            // 参数不符合声明的格式或范围，抛出校验错误。
            throw validation("Idempotency-Key must be between 1 and 64 characters.");
        }
        // 返回本次使用的键值。
        return key;
    }

    // 优先复用格式合格的当前链路号，否则生成新编号。
    private String currentTraceId() {
        // 返回优先复用格式合格的当前链路号，否则生成新编号所得结果。
        return TraceContext.currentTraceId()
                // 仅保留满足此处业务条件的元素。
                .filter(value -> value.length() == 26)
                // 没有当前值时按此回调生成替代值。
                .orElseGet(traceIdGenerator::next);
    }

    // 计算用于稳定比较请求内容的 SHA-256 摘要。
    private byte[] sha256(byte[] value) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 对规范化请求字节执行 SHA-256 并返回摘要。
            return MessageDigest.getInstance("SHA-256").digest(value);
        // 捕获 NoSuchAlgorithmException exception，按该业务入口的失败语义处理。
        } catch (NoSuchAlgorithmException exception) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    // 构造请求参数不满足格式或边界要求的校验错误。
    private ApiException validation(String message) {
        // 返回请求校验失败异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    // 构造业务资源不存在或不属于当前访问范围的未找到错误。
    private ApiException notFound(String message) {
        // 返回资源未找到异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, message);
    }

    // 构造状态版本或幂等请求不一致的业务冲突错误。
    private ApiException conflict(String message) {
        // 返回业务状态冲突异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
