// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeVersionActionReceiptService：用原始明确确认的操作查询历史提交回执，在读取前后核验当前发布权限。
import com.example.smartmall.knowledge.application.KnowledgeVersionActionReceiptService;
// 引入 Operation：Operation 提供的类型或方法支持。
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.Operation;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.api.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 CurrentPrincipalProvider：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 *：HTTP 状态、头部和响应类型。
import org.springframework.http.*;
// 引入 PreAuthorize：Spring 接口或当前用户权限校验。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 MultiValueMap：MultiValueMap 提供的类型或方法支持。
import org.springframework.util.MultiValueMap;
// 引入 *：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.*;

// 注册返回 HTTP 响应的控制器。
@RestController
// 声明当前控制器的公共 URL 前缀。
@RequestMapping(value = ApiPaths.ADMIN + "/knowledge/versions/{versionId}", produces = MediaType.APPLICATION_JSON_VALUE)
// 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
@PreAuthorize("hasAuthority('knowledge:manage')")
// 声明 @io.swagger.v3.oas.annotations.security.SecurityRequirement 注解所约定的框架绑定或校验行为。
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name = "bearerAuth")
// 校验原始操作确认请求，返回历史提交回执和独立当前状态观测。
public class AdminKnowledgeVersionActionReceiptController {
    // 声明或接收 service：当前接口依赖的业务服务。
    private final KnowledgeVersionActionReceiptService service;
    // 声明或接收 principals：当前登录身份提供器。
    private final CurrentPrincipalProvider principals;
    // 构造AdminKnowledgeVersionActionReceiptController，保存依赖或校验数据快照，供后续业务处理使用。
    public AdminKnowledgeVersionActionReceiptController(KnowledgeVersionActionReceiptService service, CurrentPrincipalProvider principals) {
        // 保存构造依赖：当前接口依赖的业务服务。
        this.service = service;
        // 保存构造依赖：当前登录身份提供器。
        this.principals = principals;
    }

    // 把 POST 路由绑定到当前写入或动作入口。
    @PostMapping(value = "/{operation}/result", consumes = MediaType.APPLICATION_JSON_VALUE)
    // 声明 @io.swagger.v3.oas.annotations.Operation 注解所约定的框架绑定或校验行为。
    @io.swagger.v3.oas.annotations.Operation(summary = "Verify this actor's original confirmed knowledge action without executing it",
            // 更新 requestBody（requestBody）为@io.swagger.v3.oas.annotations.parameters.RequestBody(required = true。
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
                    // 更新 content（知识正文）为@io.swagger.v3.oas.annotations.media.Content(schema = @io.swagger.v3.oas.annotations.media.Schema(。
                    content = @io.swagger.v3.oas.annotations.media.Content(schema = @io.swagger.v3.oas.annotations.media.Schema(
                            // 更新 oneOf（oneOf）为{。
                            oneOf = {
                                // 把发布及回滚请求结构登记为允许反射使用的绑定类型。
                                KnowledgeVersionActionRequest.class, KnowledgeVersionRollbackRequest.class}
                            ))))
    // 读取匹配原始确认内容的历史结果或探测私有对象当前事实。
    public ResponseEntity<ApiResponse<KnowledgeVersionActionObservationResponse>> observe(@PathVariable String versionId,
            // 从 URL 路径读取目标标识。
            @PathVariable @io.swagger.v3.oas.annotations.Parameter(schema = @io.swagger.v3.oas.annotations.media.Schema(allowableValues = {"publish", "rollback", "disable"})) String operation,
            // 从查询参数绑定筛选或分页值。
            @RequestParam MultiValueMap<String, String> query, @RequestBody String body) {
        // 根据查询条件判断是否进入本分支（!query.isEmpty()）；条件触发则输入字段或业务规则校验失败的错误。
        if (!query.isEmpty()) throw invalid();
        // 计算并保存 action（业务或审计操作）：switch (operation) {（明确确认的版本操作）。
        Operation action = switch (operation) {
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "publish" -> Operation.PUBLISH;
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "rollback" -> Operation.ROLLBACK;
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "disable" -> Operation.DISABLE;
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            default -> throw invalid();
        }
        ;
        // 计算并保存 consent（用户对目标、操作及源版本的明确确认）：校验请求或文件内容并转换为业务可用的数据结构。
        var consent = KnowledgeVersionActionInputs.parse(versionId, body, action);
        // 建立 actor（当前操作身份）：当前登录身份提供器中的本次读取的当前状态。
        var actor = principals.current().orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
        // 返回封装成功响应并禁止客户端缓存。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                // 封装成功响应并禁止客户端缓存。
                ApiResponse.ok(KnowledgeVersionActionObservationResponse.from(service.observe(actor, consent))));
    }
    // 构造输入字段或业务规则校验失败的错误。
    private ApiException invalid() {
        // 参数格式或边界不符合接口约定。
        return new ApiException(ErrorCode.VALIDATION_FAILED, "Use a documented action and its original confirmed payload without query overrides.");
    }
}
