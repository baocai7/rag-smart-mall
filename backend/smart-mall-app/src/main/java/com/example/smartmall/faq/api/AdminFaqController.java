// 声明FAQ 问答与审核流程所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.api;

// 引入 FaqService：FAQ 问答模块提供的类型或工具。
import com.example.smartmall.faq.application.FaqService;
// 引入 ApiPaths：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 Valid：声明输入字段和请求的校验约束。
import jakarta.validation.Valid;
// 引入 URI，用于本文件的类型声明与实现依赖。
import java.net.URI;
// 引入 CacheControl：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 *：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.*;
// 引入 ServletUriComponentsBuilder：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

// 注册 REST 控制器，由 Spring 将返回对象序列化为 HTTP 响应。
@RestController
// 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
@RequestMapping(ApiPaths.ADMIN + "/cs/faqs")
// 进入接口前由 Spring Security 校验这里声明的访问权限。
@PreAuthorize("hasAuthority('faq:manage')")
// FAQ 问答与审核流程：接收 HTTP 参数，调用应用服务并构造响应。
public class AdminFaqController {

    // 声明FAQ 问答与审核流程应用服务依赖，由构造器注入后供业务使用。
    private final FaqService service;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;

    // 通过构造器接收FAQ 问答与审核流程所需依赖，并保存供后续业务调用。
    public AdminFaqController(FaqService service, CurrentPrincipalProvider principals) {
        // 保存FAQ 问答与审核流程应用服务依赖或配置，供实例方法复用。
        this.service = service;
        // 保存当前请求身份提供器依赖或配置，供实例方法复用。
        this.principals = principals;
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @GetMapping
    // 读取FAQ 问答与审核流程列表。
    public ResponseEntity<ApiResponse<FaqPageResponse>> list(
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required = false) String productId,
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required = false) String status,
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required = false) String page,
            // 从请求体、查询串或路径绑定下方接口参数。
            @RequestParam(required = false) String size) {
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(FaqPageResponse.from(
                // 读取FAQ 问答与审核流程列表。
                service.list(productId, status, page, size))));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @GetMapping("/{faqId}")
    // 构造包含问答版本的 FAQ 详情夹具。
    public ResponseEntity<ApiResponse<FaqDetailResponse>> detail(@PathVariable String faqId) {
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                // 构造包含问答版本的 FAQ 详情夹具。
                FaqDetailResponse.from(service.detail(faqId))));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PostMapping
    // 创建FAQ 问答与审核流程记录。
    public ResponseEntity<ApiResponse<FaqDetailResponse>> create(
            // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
            @RequestBody @Valid CreateFaqRequest request) {
        // 取得创建FAQ 问答与审核流程记录的结果，保存为FAQ 详情及版本列表响应 DTO供后续使用。
        FaqDetailResponse response = FaqDetailResponse.from(service.create(
                // 传入FAQ 问答与审核流程请求 DTO中的productId、FAQ 问答与审核流程请求 DTO中的FAQ 标题、FAQ 问答与审核流程请求 DTO中的FAQ 问题正文、FAQ 问答与审核流程请求 DTO中的FAQ 答案正文，按上方方法或记录构造器的参数顺序绑定。
                request.productId(), request.title(), request.question(), request.answer(),
                // 传入FAQ 问答与审核流程请求 DTO中的业务生效起点、FAQ 问答与审核流程请求 DTO中的业务生效终点、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                request.effectiveFrom(), request.effectiveTo(), actor()));
        // 取得按当前业务参数计算或拼接得到的值，保存为location供后续使用。
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{faqId}")
                // 把新建资源 ID 填入路径模板，生成创建响应的 Location 地址。
                .buildAndExpand(response.faq().id()).toUri();
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.created(location).cacheControl(CacheControl.noStore())
                // 将业务结果封装到统一响应体。
                .body(ApiResponse.ok(response));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PostMapping("/{faqId}/versions")
    // 创建版本号。
    public ResponseEntity<ApiResponse<FaqDetailResponse>> createVersion(
            // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
            @PathVariable String faqId, @RequestBody @Valid FaqDraftRequest request) {
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                // 校验 FAQ 预期版本并新增问答草稿版本。
                FaqDetailResponse.from(service.createDraftVersion(faqId, request.expectedFaqVersion(),
                        // 传入FaqDraft请求 DTO中的FAQ 问题正文、FaqDraft请求 DTO中的FAQ 答案正文、FaqDraft请求 DTO中的业务生效起点，按上方方法或记录构造器的参数顺序绑定。
                        request.question(), request.answer(), request.effectiveFrom(),
                        // 传入FaqDraft请求 DTO中的业务生效终点、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                        request.effectiveTo(), actor()))));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PutMapping("/{faqId}/versions/{versionId}")
    // 仅允许更新仍为草稿且未审核关联知识的 FAQ 版本。
    public ResponseEntity<ApiResponse<FaqDetailResponse>> updateDraft(
            // 从请求体、查询串或路径绑定下方接口参数。
            @PathVariable String faqId, @PathVariable String versionId,
            // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
            @RequestBody @Valid FaqDraftRequest request) {
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                // 仅允许更新仍为草稿且未审核关联知识的 FAQ 版本。
                FaqDetailResponse.from(service.updateDraft(faqId, versionId, request.expectedFaqVersion(),
                        // 传入FaqDraft请求 DTO中的FAQ 问题正文、FaqDraft请求 DTO中的FAQ 答案正文、FaqDraft请求 DTO中的业务生效起点，按上方方法或记录构造器的参数顺序绑定。
                        request.question(), request.answer(), request.effectiveFrom(),
                        // 传入FaqDraft请求 DTO中的业务生效终点、构造或设置当前测试身份的结果，按上方方法或记录构造器的参数顺序绑定。
                        request.effectiveTo(), actor()))));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PostMapping("/{faqId}/versions/{versionId}/submit")
    // 将合法 FAQ 草稿提交审核，并递增主记录版本。
    public ResponseEntity<ApiResponse<FaqDetailResponse>> submit(
            // 从请求体、查询串或路径绑定下方接口参数。
            @PathVariable String faqId, @PathVariable String versionId,
            // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
            @RequestBody @Valid FaqActionRequest request) {
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                // 将合法 FAQ 草稿提交审核，并递增主记录版本。
                FaqDetailResponse.from(service.submit(faqId, versionId, request.expectedFaqVersion(), actor()))));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PostMapping("/{faqId}/versions/{versionId}/approve")
    // 审核待审 FAQ，构造知识正文及幂等摘要，原子创建知识索引任务。
    public ResponseEntity<ApiResponse<FaqApprovalResponse>> approve(
            // 从请求体、查询串或路径绑定下方接口参数。
            @PathVariable String faqId, @PathVariable String versionId,
            // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
            @RequestBody @Valid FaqActionRequest request) {
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                // 审核待审 FAQ，构造知识正文及幂等摘要，原子创建知识索引任务。
                FaqApprovalResponse.from(service.approve(faqId, versionId, request.expectedFaqVersion(), actor()))));
    }

    // 构造或设置当前测试身份。
    private CurrentPrincipal actor() {
        // 返回当前请求的有效认证主体。
        return principals.current().orElseThrow(() ->
                // 传入ApiException 异常对象，对应上方调用或结果构造中的参数。
                new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
    }
}
