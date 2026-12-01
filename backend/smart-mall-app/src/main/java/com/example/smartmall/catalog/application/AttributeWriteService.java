// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入属性主键分配端口。
import com.example.smartmall.catalog.domain.AttributeIdGenerator;
// 引入属性持久化访问端口。
import com.example.smartmall.catalog.domain.AttributeRepository;
// 引入管理端属性的编码、名称、类型、单位与选项定义。
import com.example.smartmall.catalog.domain.ManagedAttribute;
// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入读取当前认证身份和角色。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入JSON 编解码失败处理。
import com.fasterxml.jackson.core.JsonProcessingException;
// 引入JSON 编解码。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入可扩展列表。
import java.util.ArrayList;
// 引入无序去重集合。
import java.util.HashSet;
// 引入有序列表。
import java.util.List;
// 引入不依赖系统语言的大小写规范化。
import java.util.Locale;
// 引入去重集合。
import java.util.Set;
// 引入正则表达式规则。
import java.util.regex.Pattern;
// 引入统一处理数据库访问故障。
import org.springframework.dao.DataAccessException;
// 引入将数据库唯一键冲突转换为业务冲突。
import org.springframework.dao.DuplicateKeyException;
// 引入Spring 应用服务注册注解。
import org.springframework.stereotype.Service;
// 引入统一处理事务故障。
import org.springframework.transaction.TransactionException;
// 引入事务隔离级别。
import org.springframework.transaction.annotation.Isolation;
// 引入事务传播方式。
import org.springframework.transaction.annotation.Propagation;
// 引入Spring 事务边界。
import org.springframework.transaction.annotation.Transactional;

// 注册为 Spring 应用服务，负责组合目录业务规则。
@Service
// 创建商品属性定义，校验编码、值类型与选项列表，保存去空白且不重复的合法选项 JSON。
public class AttributeWriteService {

    // 限制业务编码为大写字母开头，后续仅允许大写字母、数字和下划线，长度不超过 64。
    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,63}");
    // 支持文本、数值、布尔值和选项四种属性类型。
    private static final Set<String> VALUE_TYPES = Set.of("TEXT", "NUMBER", "BOOLEAN", "OPTION");

    // 目录数据访问端口。
    private final AttributeRepository repository;
    // 业务标识生成器。
    private final AttributeIdGenerator idGenerator;
    // JSON 序列化与解析工具。
    private final ObjectMapper objectMapper;
    // 商品管理详情与实时权限读取端口。
    private final ProductAdministrationRepository administrationRepository;
    // 当前登录身份提供器。
    private final CurrentPrincipalProvider principals;

    // 注入属性处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public AttributeWriteService(AttributeRepository repository,
            // 业务标识生成器。
            AttributeIdGenerator idGenerator,
            // JSON 序列化与解析工具。
            ObjectMapper objectMapper,
            // 商品管理详情与实时权限读取端口。
            ProductAdministrationRepository administrationRepository,
            // 当前登录身份提供器。
            CurrentPrincipalProvider principals) {
        // 保存注入的目录数据访问端口。
        this.repository = repository;
        // 保存注入的业务标识生成器。
        this.idGenerator = idGenerator;
        // 保存注入的JSON 序列化与解析工具。
        this.objectMapper = objectMapper;
        // 保存注入的商品管理详情与实时权限读取端口。
        this.administrationRepository = administrationRepository;
        // 保存注入的当前登录身份提供器。
        this.principals = principals;
    }

    // 使用写事务，每次开启独立事务，读取已提交数据，超时 10 秒，由 Spring 管理提交与回滚。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 校验属性创建输入与当前权限，写入数据后重新读取完整管理结果。
    public ManagedAttribute create(CreateAttributeCommand command) {
        // 设置业务编码：将业务编码去空白并转成大写，校验固定字符集合与长度。
        String code = normalizeCode(command.code());
        // 设置显示名称：去掉名称两端空白，并要求 1 到 128 个字符。
        String name = normalizeName(command.name());
        // 取得属性值类型：校验并解析当前字段。
        String valueType = normalizeValueType(command.valueType());
        // 取得数值属性单位：校验并解析当前字段。
        String unit = normalizeUnit(command.unit());
        // 取得属性允许选项的 JSON：校验并解析当前字段。
        String optionJson = normalizeOptions(valueType, command.options());
        // 在事务内检查当前权限并完成属性读写，统一处理持久化故障。
        try {
            // 设置已通过权限校验的操作者 ID：重新核验登录身份与实时 catalog:manage 权限后得到的操作者 ID。
            long actor = authorize();
            // 命令中的操作者与当前登录用户不一致，拒绝代他人操作。
            if (actor != command.actorUserId()) {
                // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
                throw denied();
            }
            // 设置记录标识：为本次新资源或事件生成唯一标识。
            long id = idGenerator.nextId();
            // 属性编码已存在，复核权限后报告唯一性冲突。
            if (repository.existsCode(code)) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：属性编码已存在。
                throw conflict("Attribute code already exists.");
            }
            // 在事务内检查当前权限并完成属性读写，统一处理持久化故障。
            try {
                // 将已校验的属性字段写入数据库。
                repository.insert(id, code, name, valueType, unit, optionJson);
            // 捕获数据库唯一键冲突，转换为目录业务冲突；事务随异常回滚。
            } catch (DuplicateKeyException exception) {
                // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
                recheck(actor);
                // 抛出错误：属性编码已存在。
                throw conflict("Attribute code already exists.");
            }
            // 设置创建后重新读取的完整记录：回查刚写入的管理端记录，并在缺失时按实际权限和数据情况返回错误。
            var created = requireManaged(id, actor);
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 返回创建后重新读取的完整记录。
            return created;
        // 将数据库或事务故障统一转换为依赖暂不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 抛出错误：数据库或事务依赖暂时不可用。
            throw unavailable();
        }
    }

    // 将业务编码去空白并转成大写，校验固定字符集合与长度。
    private String normalizeCode(String value) {
        // 设置业务编码：去掉两端空白并按固定区域规则统一为大写。
        String code = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        // 编码不符合大写字母开头及后续大写字母、数字、下划线的规则。
        if (!CODE.matcher(code).matches()) {
            // 抛出错误：请求参数不满足格式、范围或必填约束。
            throw validation("Attribute code must match [A-Z][A-Z0-9_]{0,63}.");
        }
        // 返回业务编码。
        return code;
    }

    // 去掉名称两端空白，并要求 1 到 128 个字符。
    private String normalizeName(String value) {
        // 设置显示名称：去掉两端空白的输入文本；未提供时使用空字符串。
        String name = value == null ? "" : value.trim();
        // 名称去空白后为空或超过 128 个字符，拒绝保存。
        if (name.isEmpty() || name.length() > 128) {
            // 抛出错误：属性名称需为 1 到 128 个字符。
            throw validation("Attribute name must contain 1 to 128 characters.");
        }
        // 返回显示名称。
        return name;
    }

    // 处理属性的 normalizeValueType 操作。
    private String normalizeValueType(String value) {
        // 设置属性值类型：去掉两端空白并按固定区域规则统一为大写。
        String valueType = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        // 属性类型不属于文本、数字、布尔或选项，拒绝保存。
        if (!VALUE_TYPES.contains(valueType)) {
            // 抛出错误：属性类型只允许文本、数值、布尔或选项。
            throw validation("Attribute valueType must be TEXT, NUMBER, BOOLEAN, or OPTION.");
        }
        // 返回属性值类型。
        return valueType;
    }

    // 处理属性的 normalizeUnit 操作。
    private String normalizeUnit(String value) {
        // 未提供可选值，按当前字段的空值规则处理。
        if (value == null) {
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // 设置数值属性单位：去掉输入文本两端的空白。
        String unit = value.trim();
        // 数值单位超过 32 个字符，拒绝保存。
        if (unit.length() > 32) {
            // 抛出错误：属性单位最多 32 个字符。
            throw validation("Attribute unit must not exceed 32 characters.");
        }
        // 返回非空单位文本，空白单位统一为 null。
        return unit.isEmpty() ? null : unit;
    }

    // 处理属性的 normalizeOptions 操作。
    private String normalizeOptions(String valueType, List<String> values) {
        // 设置允许的属性选项：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        List<String> options = values == null ? List.of() : values;
        // 非选项类型不允许携带预定义选项列表。
        if (!"OPTION".equals(valueType)) {
            // 非 OPTION 属性却提供选项，拒绝混用属性类型。
            if (!options.isEmpty()) {
                // 抛出错误：只有选项属性可以定义选项列表。
                throw validation("Only OPTION attributes may provide options.");
            }
            // 返回空值，表示该可选字段未设置。
            return null;
        }
        // OPTION 属性没有任何可选值，拒绝创建无选项定义。
        if (options.isEmpty()) {
            // 抛出错误：选项属性必须至少定义一个选项。
            throw validation("OPTION attributes must provide at least one option.");
        }
        // 设置规范化后的值：可按顺序追加的列表。
        List<String> normalized = new ArrayList<>(options.size());
        // 设置用于检查重复值的集合：用于去重的集合。
        Set<String> unique = new HashSet<>();
        // 逐项处理待处理的值，完成集合中每个元素的校验或结果组装。
        for (String value : options) {
            // 设置选项文本：去掉两端空白的输入文本；未提供时使用空字符串。
            String option = value == null ? "" : value.trim();
            // 每个预定义选项必须为 1 到 64 个字符。
            if (option.isEmpty() || option.length() > 64) {
                // 抛出错误：每个属性选项需为 1 到 64 个字符。
                throw validation("Each attribute option must contain 1 to 64 characters.");
            }
            // 去掉空白后该选项已经出现，拒绝重复选项。
            if (!unique.add(option)) {
                // 抛出错误：选项去掉空白后不能重复。
                throw validation("Attribute options must be unique after trimming.");
            }
            // 向当前命令、记录或响应传入add。
            normalized.add(option);
        }
        // 执行可能失败的解析、读取或编码，并在异常分支保持明确的失败语义。
        try {
            // 返回将当前结构编码成 JSON 字符串。
            return objectMapper.writeValueAsString(normalized);
        // JSON 编解码失败不能产生完整目录数据，按内部错误终止。
        } catch (JsonProcessingException exception) {
            // 抛出错误：数据编码或内部处理失败。
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "Attribute options could not be encoded.");
        }
    }

    // 回查刚写入的管理端记录，并在缺失时按实际权限和数据情况返回错误。
    private ManagedAttribute requireManaged(long id, long actor) {
        // 设置查询到的记录：读取指定 ID 的管理端目录记录。
        var found = repository.findManagedById(id).orElse(null);
        // 回查记录不存在，先复核权限再处理缺失。
        if (found == null) {
            // 输出结果或敏感错误前，再次核验当前用户身份及目录管理权限。
            recheck(actor);
            // 抛出错误：数据编码或内部处理失败。
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "Created attribute could not be loaded.");
        }
        // 返回查询到的记录。
        return found;
    }

    // 重新读取登录用户及当前目录管理权限，拒绝未登录或权限已失效的操作者。
    private long authorize() {
        // 设置已通过权限校验的操作者 ID：当前请求中已认证且用户 ID 有效的登录主体。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 缺少必要数据时抛出指定错误，避免以空值继续执行业务。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 从已通过校验的登录主体取得用户 ID。
                .userId();
        // 当前用户已不具备目录管理权限，拒绝操作。
        if (!administrationRepository.mayManage(actor)) {
            // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
            throw denied();
        }
        // 返回已通过权限校验的操作者 ID。
        return actor;
    }

    // 再次授权并核对操作者未变化，使权限撤销或身份切换不会被本次查询结果掩盖。
    private void recheck(long actor) {
        // 再次授权后用户身份发生变化，拒绝本次结果。
        if (authorize() != actor) {
            // 抛出错误：操作者身份不一致或实时目录管理权限已失效。
            throw denied();
        }
    }

    // 构建目录管理权限不足错误。
    private ApiException denied() {
        // 返回目录管理权限不足对应的统一 API 异常。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current catalog permission is required.");
    }

    // 把数据库或事务故障转换为依赖暂不可用错误。
    private ApiException unavailable() {
        // 返回数据库、事务或依赖暂时不可用对应的统一 API 异常。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Attribute administration is currently unavailable.");
    }

    // 构建参数校验失败错误，并保留具体字段原因。
    private ApiException validation(String message) {
        // 返回输入不满足字段约束对应的统一 API 异常。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }

    // 构建版本或唯一性冲突错误。
    private ApiException conflict(String message) {
        // 返回数据版本或唯一性冲突对应的统一 API 异常。
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
