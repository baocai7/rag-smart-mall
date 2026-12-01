package com.example.smartmall.ai.api;

// 引入 PromptManagementService，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.ai.application.PromptManagementService;
// 引入 ModelProfile，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.ai.domain.ModelProfile;
// 引入 PromptTemplateSummary，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.ai.domain.PromptTemplateSummary;
// 引入 PromptVersion，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.ai.domain.PromptVersion;
// 引入 ApiPaths，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 CurrentPrincipal，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 JsonNode，提供JSON 编解码与结构化数据处理。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 Valid，提供输入字段的格式与长度校验。
import jakarta.validation.Valid;
// 引入 NotBlank，提供输入字段的格式与长度校验。
import jakarta.validation.constraints.NotBlank;
// 引入 NotNull，提供输入字段的格式与长度校验。
import jakarta.validation.constraints.NotNull;
// 引入 Size，提供输入字段的格式与长度校验。
import jakarta.validation.constraints.Size;
// 引入 LocalDateTime，提供时间、集合、数值或传输等基础类型。
import java.time.LocalDateTime;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 CacheControl，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize，提供Spring 组件装配、事务或 HTTP 集成。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 *，提供HTTP 路由与请求参数绑定。
import org.springframework.web.bind.annotation.*;

// 注册 REST 控制器，方法返回值交由 Spring 写入 HTTP 响应。
@RestController
// 设置本控制器统一的 HTTP 路由前缀。
@RequestMapping(ApiPaths.ADMIN + "/ai")
// 在进入方法前检查表达式要求的登录或权限条件，业务层仍会复核当前授权。
@PreAuthorize("hasAuthority('config:manage')")
// 提供模型档案及提示词模板/版本的管理接口；业务服务会再次核验操作者的现行管理权限。
public class AdminPromptManagementController {
    // 承接模型列表、提示词草稿和版本激活等业务规则，控制器仅处理 HTTP 输入输出。
    private final PromptManagementService service;
    // 从当前请求上下文获取认证主体，供草稿创建和激活记录真实操作者。
    private final CurrentPrincipalProvider principals;

    // 注入提示词业务服务和当前认证主体提供器。
    public AdminPromptManagementController(PromptManagementService service,
            // 认证主体提供器来自 Spring 注入，避免客户端自行指定作者或审批人。
            CurrentPrincipalProvider principals) {
        // 保存两个依赖，后续列表查询与写操作复用。
        this.service = service; this.principals = principals;
    }

    // 把下方方法绑定到此 HTTP 动词与路径，执行对应读取或写入操作。
    @GetMapping("/models")
    // 按可选能力和状态返回模型档案列表，响应禁止缓存以免展示过期管理配置。
    public ResponseEntity<ApiResponse<List<ModelResponse>>> models(
            // 模型能力类型，如聊天或向量。
            @RequestParam(required = false) String capability,
            // 该记录当前业务状态，状态流转由服务层约束。
            @RequestParam(required = false) String status) {
        // 返回 HTTP 200，并用 no-store 要求客户端及中间缓存不保存管理数据。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                // 业务层按能力和状态过滤模型档案，结果放入统一成功响应。
                .body(ApiResponse.ok(service.models(capability, status).stream()
                        // 将内部模型主键等领域字段转换为接口展示对象，再收集为列表。
                        .map(ModelResponse::from).toList()));
    }

    // 把下方方法绑定到此 HTTP 动词与路径，执行对应读取或写入操作。
    @GetMapping("/prompt-templates")
    // 按可选状态读取模板列表，包括每个模板当前激活版本号。
    public ResponseEntity<ApiResponse<List<TemplateResponse>>> templates(
            // 该记录当前业务状态，状态流转由服务层约束。
            @RequestParam(required = false) String status) {
        // 返回 HTTP 200，并用 no-store 要求客户端及中间缓存不保存管理数据。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                // 读取模板概要，避免列表接口暴露不需要的版本正文。
                .body(ApiResponse.ok(service.templates(status).stream()
                        // 逐条转换模板概要，主键统一以无符号十进制字符串返回。
                        .map(TemplateResponse::from).toList()));
    }

    // 把下方方法绑定到此 HTTP 动词与路径，执行对应读取或写入操作。
    @GetMapping("/prompt-templates/{templateCode}/versions")
    // 按稳定模板编码和可选状态读取版本历史。
    public ResponseEntity<ApiResponse<List<VersionResponse>>> versions(
            // 提示词模板的稳定业务代码；该记录当前业务状态，状态流转由服务层约束。
            @PathVariable String templateCode, @RequestParam(required = false) String status) {
        // 返回 HTTP 200，并用 no-store 要求客户端及中间缓存不保存管理数据。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                // 交由业务层校验模板编码和状态并查询版本。
                .body(ApiResponse.ok(service.versions(templateCode, status).stream()
                        // 将版本正文、内容摘要、变量模式与审批时间转换为接口数据。
                        .map(VersionResponse::from).toList()));
    }

    // 把下方方法绑定到此 HTTP 动词与路径，执行对应读取或写入操作。
    @PostMapping("/prompt-templates/{templateCode}/versions")
    // 在指定模板下创建草稿，作者使用当前认证主体，不能由请求体冒充。
    public ResponseEntity<ApiResponse<VersionResponse>> createDraft(@PathVariable String templateCode,
            // 校验 JSON 请求中的非空正文、长度上限及非空变量模式。
            @Valid @RequestBody CreateVersionRequest request) {
        // 返回 HTTP 200，并用 no-store 要求客户端及中间缓存不保存管理数据。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                // 创建草稿后把落库版本转换为响应，成功数据仍使用统一包装。
                .body(ApiResponse.ok(VersionResponse.from(service.createDraft(
                        // 传入模板编码、正文、变量模式及当前操作者，由业务层校验内容并生成摘要。
                        templateCode, request.content(), request.variablesSchema(), actor()))));
    }

    // 把下方方法绑定到此 HTTP 动词与路径，执行对应读取或写入操作。
    @PostMapping("/prompt-versions/{versionId}/activation")
    // 把指定提示词版本设为激活，审批身份取自当前请求。
    public ResponseEntity<ApiResponse<VersionResponse>> activate(@PathVariable String versionId) {
        // 返回 HTTP 200，并用 no-store 要求客户端及中间缓存不保存管理数据。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                // 激活成功后返回重新读取的版本状态及审批信息。
                .body(ApiResponse.ok(VersionResponse.from(service.activate(versionId, actor()))));
    }

    // 写接口必须取得当前认证主体，缺失时明确返回未认证错误。
    private CurrentPrincipal actor() {
        // 从服务端上下文取身份，未登录时拒绝创建或审批提示词。
        return principals.current().orElseThrow(() -> new com.example.smartmall.shared.error.ApiException(
                // 使用统一 UNAUTHORIZED 错误，不使用客户端提供的作者信息。
                com.example.smartmall.shared.error.ErrorCode.UNAUTHORIZED, "Authentication is required."));
    }

    // 定义草稿输入：正文必填且最多十万字符，变量模式 JSON 不能为 null。
    public record CreateVersionRequest(@NotBlank @Size(max = 100_000) String content,
            // 变量模式以结构化 JSON 接收，具体允许的模式及变量由业务服务验证。
            @NotNull JsonNode variablesSchema) { }
    // 管理端模型档案视图：公开主键、档案编码、供应商和能力类型；不包含供应商认证密钥。
    public record ModelResponse(String id, String profileCode, String provider, String capability,
            // 供应商模型名称；基础地址在配置中的键名，不是认证密钥；向量模型输出维数，聊天档案可为空；模型上下文容量配置。
            String modelName, String baseUrlConfigKey, Integer embeddingDims, Integer contextWindow,
            // 扩展模型选项的 JSON 表示；该记录当前业务状态，状态流转由服务层约束；数据库并发控制或配置版本号。
            String optionsJson, String status, int version) {
        // 将数据库 long 主键转换为无符号字符串，保留模型档案的非敏感配置。
        static ModelResponse from(ModelProfile p) { return new ModelResponse(Long.toUnsignedString(p.id()),
                // 返回档案编码、供应商、能力、实际模型名以及基础地址的配置键名。
                p.profileCode(), p.provider(), p.capability(), p.modelName(), p.baseUrlConfigKey(),
                // 补充向量维度、上下文窗口、扩展选项、业务状态与配置版本。
                p.embeddingDims(), p.contextWindow(), p.optionsJson(), p.status(), p.version()); }
    }
    // 定义模板列表概要：模板身份、名称、用途、状态、当前激活版本与创建者。
    public record TemplateResponse(String id, String templateCode, String name, String purpose,
            // 该记录当前业务状态，状态流转由服务层约束；当前生效提示词版本号，没有生效版本时可为空；创建该模板或版本的用户 ID。
            String status, Integer activeVersionNo, String createdBy) {
        // 转换模板概要，避免 JavaScript 对大整数 ID 的精度丢失。
        static TemplateResponse from(PromptTemplateSummary t) { return new TemplateResponse(
                // 返回无符号模板 ID、稳定编码、名称、用途与状态。
                Long.toUnsignedString(t.id()), t.templateCode(), t.name(), t.purpose(), t.status(),
                // 保留可空激活版本号，创建者 ID 同样编码为无符号字符串。
                t.activeVersionNo(), Long.toUnsignedString(t.createdBy())); }
    }
    // 定义版本详情：正文、内容摘要、变量模式、状态及创建/审批信息。
    public record VersionResponse(String id, String templateCode, int versionNo, String content,
            // 内容摘要，用于追踪正文版本；提示词变量模式的 JSON 定义；该记录当前业务状态，状态流转由服务层约束；创建该模板或版本的用户 ID。
            String contentHash, JsonNode variablesSchema, String status, String createdBy,
            // 批准版本生效的用户 ID，草稿可为空；记录创建时间；提示词版本生效时间。
            String approvedBy, LocalDateTime createdAt, LocalDateTime activatedAt) {
        // 把数据库中的版本快照转换成 HTTP 可序列化视图。
        static VersionResponse from(PromptVersion v) {
            // 暂存从数据库 JSON 字符串还原的变量模式节点。
            JsonNode schema;
            // 尝试把变量模式字符串解析为 JSON，接口直接返回结构化模式。
            try { schema = new com.fasterxml.jackson.databind.ObjectMapper().readTree(v.variablesSchema()); }
            // 历史模式字符串损坏时用 JSON null 降级，避免整个管理列表无法返回。
            catch (Exception ex) { schema = com.fasterxml.jackson.databind.node.NullNode.getInstance(); }
            // 版本主键使用无符号十进制字符串，保留模板编码及版本序号。
            return new VersionResponse(Long.toUnsignedString(v.id()), v.templateCode(), v.versionNo(),
                    // 返回正文、摘要、已解析变量模式和状态，创建者 ID 同样转为字符串。
                    v.content(), v.contentHash(), schema, v.status(), Long.toUnsignedString(v.createdBy()),
                    // 草稿可无审批人；存在审批人时转换 ID，同时返回创建与激活时间。
                    v.approvedBy() == null ? null : Long.toUnsignedString(v.approvedBy()), v.createdAt(), v.activatedAt());
        }
    }
}
