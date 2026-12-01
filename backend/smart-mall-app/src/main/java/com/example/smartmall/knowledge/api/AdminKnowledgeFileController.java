// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 KnowledgeFileReceptionService：校验知识文件并流式计算摘要，分阶段登记与上传；异常时先核实提交结果再决定是否补偿。
import com.example.smartmall.knowledge.application.KnowledgeFileReceptionService;
// 引入 ApiPaths：统一 API 路径与响应包装。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：统一 API 路径与响应包装。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 HttpStatus：HTTP 状态、头部和响应类型。
import org.springframework.http.HttpStatus;
// 引入 MediaType：HTTP 状态、头部和响应类型。
import org.springframework.http.MediaType;
// 引入 ResponseEntity：HTTP 状态、头部和响应类型。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：Spring 接口或当前用户权限校验。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 PathVariable：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.PathVariable;
// 引入 PostMapping：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.PostMapping;
// 引入 RequestMapping：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RequestPart：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RequestPart;
// 引入 RestController：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RestController;
// 引入 MultipartFile：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.multipart.MultipartFile;

// 注册返回 HTTP 响应的控制器。
@RestController
// 声明当前控制器的公共 URL 前缀。
@RequestMapping(ApiPaths.ADMIN + "/knowledge/sources/{sourceId}/versions")
// 接收知识源文件上传请求并返回受理回执。
public class AdminKnowledgeFileController {

    // 声明或接收 service：当前接口依赖的业务服务。
    private final KnowledgeFileReceptionService service;

    // 构造AdminKnowledgeFileController，保存依赖或校验数据快照，供后续业务处理使用。
    public AdminKnowledgeFileController(
            // 声明或接收 service：当前接口依赖的业务服务。
            KnowledgeFileReceptionService service) {
        // 保存构造依赖：当前接口依赖的业务服务。
        this.service = service;
    }

    // 把 POST 路由绑定到当前写入或动作入口。
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('knowledge:manage')")
    // 接收受支持知识文件，完成登记并返回索引任务回执。
    public ResponseEntity<ApiResponse<KnowledgeFileReceptionResponse>> receive(
            // 从 URL 路径读取目标标识。
            @PathVariable String sourceId,
            // 读取 multipart 中命名的上传文件部分。
            @RequestPart("file") MultipartFile file) {
        // 返回ResponseEntity中的业务状态。
        return ResponseEntity.status(HttpStatus.ACCEPTED).header("Cache-Control","no-store")
                // 把业务结果封装为统一 API 响应体。
                .body(ApiResponse.ok(KnowledgeFileReceptionResponse.from(
                        // 接收受支持知识文件，完成登记并返回索引任务回执。
                        service.receive(parseId(sourceId), file))));
    }

    // 解析支持范围内的标识，拒绝格式错误或溢出。
    private long parseId(String value) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 id（记录标识）：Long.parseUnsignedLong(value)（待校验值）。
            long id=Long.parseUnsignedLong(value);
            // 条件 id<=0 决定当前分支；条件触发则把格式、符号或数值溢出纳入标识校验失败处理。
            if(id<=0)throw new NumberFormatException();
            // 返回记录标识。
            return id;
        }
        // 把格式错误和数值溢出统一映射为参数校验失败。
        catch (NumberFormatException exception) {
            // 向上层传播本次失败，避免报告业务成功。
            throw new com.example.smartmall.shared.error.ApiException(
                    // 为当前构造或调用提供稳定失败分类。
                    com.example.smartmall.shared.error.ErrorCode.VALIDATION_FAILED,
                    "sourceId must be an unsigned integer within the supported ID range.");
        }
    }

}
