// 搜索模块HTTP接口与响应模型所在包。
package com.example.smartmall.search.api;

// 引入ProductIndexDiagnosticService，用于对比商品业务版本、已确认投影版本和实时ES文档版本。
import com.example.smartmall.search.application.ProductIndexDiagnosticService;
// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.shared.api.*;
// 引入*，将校验、权限、限流和依赖错误转换为统一业务异常。
import com.example.smartmall.shared.error.*;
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
@RequestMapping(value=ApiPaths.ADMIN+"/catalog/products/{productId}/index-diagnostic",produces=MediaType.APPLICATION_JSON_VALUE)
// 声明入口的角色或权限要求，服务层仍按当前SQL事实复核授权。
@PreAuthorize("hasAuthority('catalog:manage') and hasAuthority('index-job:manage')")
// 在接口文档声明Bearer认证要求，实际授权仍由入口和服务层核验。
@io.swagger.v3.oas.annotations.security.SecurityRequirement(name="bearerAuth")
// 管理端单商品索引诊断接口，要求规范商品ID且不接受多余查询参数。
public class AdminProductIndexDiagnosticController {
    // 保存当前HTTP用例应用服务，由当前对象后续步骤读取。
    private final ProductIndexDiagnosticService service;
    // 注入AdminProductIndexDiagnosticController所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public AdminProductIndexDiagnosticController(ProductIndexDiagnosticService service) { this.service=service; }

    // 把下方操作映射到声明的HTTP方法和路径。
    @GetMapping
    // 读取实时索引元数据，或将SQL与ES双侧观察合并为诊断结果。
    public ResponseEntity<ApiResponse<ProductIndexDiagnosticService.Diagnostic>> read(@PathVariable String productId,
            // 声明或传递query（单路搜索或管理端筛选条件），保持调用参数与当前业务范围一致。
            @io.swagger.v3.oas.annotations.Parameter(hidden=true) @RequestParam MultiValueMap<String,String> query) {
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if(!query.isEmpty())throw invalid();
        // 保存业务标识，由当前对象后续步骤读取。
        final long id;
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 按服务端固定格式校验输入，禁止非规范标识或无效值进入后续查询。
            if(productId==null||!productId.matches("[1-9][0-9]{0,18}"))throw invalid();
            // 把已通过格式检查的业务标识转换成数值，同时由异常分支处理溢出。
            id=Long.parseLong(productId);
        // 将格式、范围或契约校验失败转换为此入口约定的安全错误。
        } catch(NumberFormatException e) { throw invalid(); }
        // 以HTTP 200返回统一成功封装，同时按当前入口禁止缓存结果。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.read(id)));
    }
    // 构造输入校验失败错误，拒绝不符合此入口约定的操作。
    private ApiException invalid() { return new ApiException(ErrorCode.VALIDATION_FAILED,"Use one canonical product ID without query parameters."); }
}
