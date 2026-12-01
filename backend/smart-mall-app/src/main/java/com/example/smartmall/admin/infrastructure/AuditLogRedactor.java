// 声明审计内容脱敏所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.infrastructure;

// 引入 JsonNode：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 ObjectMapper：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 ObjectNode：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.node.ObjectNode;
// 引入 Locale：使用集合、可选值、编码及文本工具。
import java.util.Locale;
// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;

/** Redacts sensitive audit values before audit rows leave the persistence adapter. */
// 审计内容脱敏：递归检查 JSON 字段名，遮蔽密码、令牌、手机号、地址等敏感值；无法解析的内容仅输出脱敏占位标记。
public final class AuditLogRedactor {
    // 约定 SENSITIVE_KEY_PARTS：审计内容脱敏使用的固定参数，集中约束 SENSITIVE_KEY_PARTS 的取值。
    private static final Set<String> SENSITIVE_KEY_PARTS = Set.of(
            // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
            "password", "token", "secret", "apikey", "authorization", "mobile", "phone",
            // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
            "address", "cipher", "privatekey", "cookie", "credential", "email",
            // 传入约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量、约定的文本或状态常量，按上方方法或记录构造器的参数顺序绑定。
            "identity", "idcard", "bankcard", "receiver");

    // 声明JSON 编解码器依赖，由构造器注入后供业务使用。
    private final ObjectMapper mapper;

    // 通过构造器接收审计内容脱敏所需依赖，并保存供后续业务调用。
    public AuditLogRedactor(ObjectMapper mapper) {
        // 保存JSON 编解码器依赖或配置，供实例方法复用。
        this.mapper = mapper;
    }

    // 解析审计 JSON 并递归遮蔽敏感值；无法解析时只返回脱敏占位标记。
    public String redact(String value) {
        // 若当前待校验值为空，进入此分支处理。
        if (value == null) {
            // 返回空值。
            return null;
        }
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 返回writeValueAsString的结果。
            return mapper.writeValueAsString(redactNode(mapper.readTree(value)));
        // 捕获本次处理失败，执行下方错误转换、失败标记或资源清理。
        } catch (Exception exception) {
            // 返回约定的文本或状态常量。
            return "{\"redacted\":true}";
        }
    }

    // 递归复制 JSON 对象或数组，敏感字段值替换为 REDACTED。
    private JsonNode redactNode(JsonNode node) {
        // 若JSON 为空或不是约定的对象结构，进入此分支处理。
        if (node.isObject()) {
            // 取得创建objectNode的结果，保存为JSON 对象节点供后续使用。
            ObjectNode copy = mapper.createObjectNode();
            // 逐个检查对象键；敏感键遮蔽值，其余键递归处理嵌套结构。
            node.fields().forEachRemaining(entry -> {
                // 取得使用稳定 Locale 转成小写的账号，保存为去分隔符并转小写的 JSON 字段名供后续使用。
                String normalizedKey = entry.getKey().toLowerCase(Locale.ROOT).replaceAll("[-_]", "");
                // 若值或权限集合满足当前业务允许范围，进入此分支处理。
                if (SENSITIVE_KEY_PARTS.stream().anyMatch(normalizedKey::contains)) {
                    // 向JSON 对象节点建立键与业务值的对应关系。
                    copy.put(entry.getKey(), "[REDACTED]");
                // 前一条件未满足时采用另一条业务处理路径。
                } else {
                    // 向JSON 对象节点更新测试状态或当前值。
                    copy.set(entry.getKey(), redactNode(entry.getValue()));
                }
            });
            // 返回JSON 对象节点。
            return copy;
        }
        // 若JSON 节点中的isArray，进入此分支处理。
        if (node.isArray()) {
            // 取得创建arrayNode的结果，保存为递归脱敏后的 JSON 数组供后续使用。
            var array = mapper.createArrayNode();
            // 递归脱敏数组中的每个元素，保持原数组顺序。
            node.forEach(value -> array.add(redactNode(value)));
            // 返回递归脱敏后的 JSON 数组。
            return array;
        }
        // 普通 JSON 标量不包含敏感字段名，保留其值并返回独立副本。
        return node.deepCopy();
    }
}
