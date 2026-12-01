// 搜索模块HTTP接口与响应模型所在包。
package com.example.smartmall.search.api;

// 引入ProductIndexCleanupService，用于把数据库中的代际保护事实与ES的索引UUID、别名观察合并成清理候选，生成绑定当前状态的确认指纹。
import com.example.smartmall.search.application.ProductIndexCleanupService;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.shared.api.*;
// 引入*，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.*;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 引入*，构造HTTP状态、响应封装及缓存策略。
import org.springframework.http.*;
// 引入PreAuthorize，提供当前搜索实现需要的PreAuthorize类型契约。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入MultiValueMap，提供当前搜索实现需要的MultiValueMap类型契约。
import org.springframework.util.MultiValueMap;
// 引入*，声明HTTP路由、参数绑定或异常映射。
import org.springframework.web.bind.annotation.*;

// 注册JSON HTTP控制器，返回值由Spring序列化为响应体。
@RestController
// 限定本控制器的HTTP资源路径。
@RequestMapping(value=ApiPaths.ADMIN+"/catalog/index-cleanup-candidates",produces=MediaType.APPLICATION_JSON_VALUE)
// 声明入口的角色或权限要求，服务层仍按当前SQL事实复核授权。
@PreAuthorize("hasAuthority('maintenance:manage')")
// 在接口文档声明Bearer认证要求，实际授权仍由入口和服务层核验。
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
// 管理端清理候选预览接口，只接收规定的分页参数并返回禁止缓存的候选观察结果。
public class AdminProductIndexCleanupController {
    // 保存当前HTTP用例应用服务，由当前对象后续步骤读取。
    private final ProductIndexCleanupService service;
    // 注入AdminProductIndexCleanupController所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public AdminProductIndexCleanupController(ProductIndexCleanupService service){this.service=service;}
    // 说明本HTTP操作在接口文档中的用途。
    @io.swagger.v3.oas.annotations.Operation(summary="Review known product index task targets; this resource cannot delete an index")
    // 向接口文档列出本入口允许的查询字段和格式，实际解析仍严格拒绝多余参数。
    @io.swagger.v3.oas.annotations.Parameters({
        // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
        @io.swagger.v3.oas.annotations.Parameter(name="cursor",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,schema=@io.swagger.v3.oas.annotations.media.Schema(type="string",pattern="[1-9][0-9]{0,18}")),
        // 定义接口文档中的模型名称或字段约束，便于调用方按契约构造确认输入。
        @io.swagger.v3.oas.annotations.Parameter(name="limit",in=io.swagger.v3.oas.annotations.enums.ParameterIn.QUERY,schema=@io.swagger.v3.oas.annotations.media.Schema(type="integer",minimum="1",maximum="20",defaultValue="10"))})
    // 把下方操作映射到声明的HTTP方法和路径。
    @GetMapping
    // 读取当前权限、代际、模型与目录规模，返回绑定当前状态的操作预览。
    public ResponseEntity<ApiResponse<ProductIndexCleanupService.CleanupPage>> preview(@io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query){
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if(!Set.of("cursor","limit").containsAll(query.keySet())||query.values().stream().anyMatch(v->v.size()!=1))throw invalid();
        // 计算并保存上一页末尾的标识游标，供当前步骤的后续校验或结果组装使用。
        Long cursor=query.containsKey("cursor")?id(query.getFirst("cursor")):null;
        // 初始化读取条数上限为10，后续仅在对应步骤得到确认后更新。
        int limit=10;
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if(query.containsKey("limit")){long n=id(query.getFirst("limit"));
            // 核验受影响行数或行映射序号之间的约束，条件不满足时按当前分支拒绝或处理。
            if(n>20)throw invalid();
            // 计算并保存读取条数上限，供当前步骤的后续校验或结果组装使用。
            limit=(int)n;}
        // 以HTTP 200返回统一成功封装，同时按当前入口禁止缓存结果。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.preview(cursor,limit)));
    }
    // 只接受规范正十进制ID并校验long范围。
    private long id(String value){try{if(value==null||!value.matches("[1-9][0-9]{0,18}"))throw invalid();
            // 声明或传递e（捕获到的内部异常），保持调用参数与当前业务范围一致。
            return Long.parseLong(value);}catch(NumberFormatException e){throw invalid();}}
    // 构造输入校验失败错误，拒绝不符合此入口约定的操作。
    private ApiException invalid(){return new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid index cleanup preview query.");}
}
