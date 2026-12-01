// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeVersionPublicationService：核实显式确认、当前发布权限、源版本及 ES 片段快照，再原子发布、回滚或停用知识版本。
import com.example.smartmall.knowledge.application.KnowledgeVersionPublicationService;
// 引入 Operation：Operation 提供的类型或方法支持。
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.Operation;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.api.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.security.*;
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
@RequestMapping(value=ApiPaths.ADMIN+"/knowledge/versions/{versionId}",produces=MediaType.APPLICATION_JSON_VALUE)
// 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
@PreAuthorize("hasAuthority('knowledge:manage')")
// 声明 @io.swagger.v3.oas.annotations.security.SecurityRequirement 注解所约定的框架绑定或校验行为。
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
// 提供带严格明确确认内容的知识版本发布、回滚与停用入口。
public class AdminKnowledgeVersionActionController {
    // 声明或接收 service：当前接口依赖的业务服务。
    private final KnowledgeVersionPublicationService service;
    // 声明或接收 principals：当前登录身份提供器。
    private final CurrentPrincipalProvider principals;
    // 构造AdminKnowledgeVersionActionController，保存依赖或校验数据快照，供后续业务处理使用。
    public AdminKnowledgeVersionActionController(KnowledgeVersionPublicationService service,CurrentPrincipalProvider principals){
        // 保存构造依赖：当前接口依赖的业务服务。
        this.service=service;
        // 保存构造依赖：当前登录身份提供器。
        this.principals=principals;
    }
    // 把 POST 路由绑定到当前写入或动作入口。
    @PostMapping(value="/publish",consumes=MediaType.APPLICATION_JSON_VALUE)
    // 声明 @io.swagger.v3.oas.annotations.Operation 注解所约定的框架绑定或校验行为。
    @io.swagger.v3.oas.annotations.Operation(summary="Confirm publication of one verified knowledge version",requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=KnowledgeVersionActionRequest.class))))
    // 核实确认、当前权限和 ES 内容后提交发布或回滚。
    public ResponseEntity<ApiResponse<KnowledgeVersionActionResponse>> publish(@PathVariable String versionId,@RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        // 返回apply(versionId,query,body,Operation.PUBLISH)（知识版本标识、查询条件、原始 JSON 请求体）。
        return apply(versionId,query,body,Operation.PUBLISH);
    }
    // 把 POST 路由绑定到当前写入或动作入口。
    @PostMapping(value="/rollback",consumes=MediaType.APPLICATION_JSON_VALUE)
    // 声明 @io.swagger.v3.oas.annotations.Operation 注解所约定的框架绑定或校验行为。
    @io.swagger.v3.oas.annotations.Operation(summary="Confirm rollback to one verified historical version with a reason",requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=KnowledgeVersionRollbackRequest.class))))
    // 要求回滚原因及精确确认后发布历史已停用版本。
    public ResponseEntity<ApiResponse<KnowledgeVersionActionResponse>> rollback(@PathVariable String versionId,@RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        // 返回apply(versionId,query,body,Operation.ROLLBACK)（知识版本标识、查询条件、原始 JSON 请求体）。
        return apply(versionId,query,body,Operation.ROLLBACK);
    }
    // 把 POST 路由绑定到当前写入或动作入口。
    @PostMapping(value="/disable",consumes=MediaType.APPLICATION_JSON_VALUE)
    // 声明 @io.swagger.v3.oas.annotations.Operation 注解所约定的框架绑定或校验行为。
    @io.swagger.v3.oas.annotations.Operation(summary="Confirm disabling the currently active knowledge version",requestBody=@io.swagger.v3.oas.annotations.parameters.RequestBody(required=true,content=@io.swagger.v3.oas.annotations.media.Content(schema=@io.swagger.v3.oas.annotations.media.Schema(implementation=KnowledgeVersionActionRequest.class))))
    // 核实显式确认、当前权限及乐观锁后停用生效版本。
    public ResponseEntity<ApiResponse<KnowledgeVersionActionResponse>> disable(@PathVariable String versionId,@RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        // 返回apply(versionId,query,body,Operation.DISABLE)（知识版本标识、查询条件、原始 JSON 请求体）。
        return apply(versionId,query,body,Operation.DISABLE);
    }
    // 严格解析本次操作确认后调用版本变更业务并禁用响应缓存。
    private ResponseEntity<ApiResponse<KnowledgeVersionActionResponse>> apply(String versionId,MultiValueMap<String,String> query,String body,Operation operation){
        // 根据查询条件判断是否进入本分支（!query.isEmpty()）；条件触发则参数格式或边界不符合接口约定。
        if(!query.isEmpty())throw new ApiException(ErrorCode.VALIDATION_FAILED,"Knowledge version actions do not accept query overrides.");
        // 计算并保存 consent（用户对目标、操作及源版本的明确确认）：校验请求或文件内容并转换为业务可用的数据结构。
        var consent=KnowledgeVersionActionInputs.parse(versionId,body,operation);
        // 建立 actor（当前操作身份）：当前登录身份提供器中的本次读取的当前状态。
        var actor=principals.current().orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required."));
        // 计算并保存 result（本次处理结果）：核实显式确认、当前权限及乐观锁后停用生效版本。
        var result=operation==Operation.DISABLE?service.disable(consent.versionId(),consent.expectedSourceVersion(),actor,consent)
                // 核实确认、当前权限和 ES 内容后提交发布或回滚。
                :service.publish(consent.versionId(),consent.expectedSourceVersion(),actor,operation==Operation.ROLLBACK,consent);
        // 返回封装成功响应并禁止客户端缓存。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(KnowledgeVersionActionResponse.from(result)));
    }
}
