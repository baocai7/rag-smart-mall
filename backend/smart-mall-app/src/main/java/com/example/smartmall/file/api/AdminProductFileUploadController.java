// 文件管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.file.api;

// 引入 ProductMediaUploadService：校验文件名、大小、扩展名、MIME 和文件魔数，计算摘要后上传私有对象并维护失败补偿状态。
import com.example.smartmall.file.application.ProductMediaUploadService;
// 引入 ApiPaths：统一 API 路径与响应包装。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：统一 API 路径与响应包装。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 HttpStatus：HTTP 状态、头部和响应类型。
import org.springframework.http.HttpStatus;
// 引入 MediaType：HTTP 状态、头部和响应类型。
import org.springframework.http.MediaType;
// 引入 ResponseEntity：HTTP 状态、头部和响应类型。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：Spring 接口或当前用户权限校验。
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping(ApiPaths.BASE + "/admin/files")
// 接收商品媒体 multipart 上传请求，将当前用户身份传给业务服务并返回已创建文件。
public class AdminProductFileUploadController {

    // 声明或接收 service：当前接口依赖的业务服务。
    private final ProductMediaUploadService service;
    // 声明或接收 currentPrincipalProvider：当前登录身份提供器。
    private final CurrentPrincipalProvider currentPrincipalProvider;

    // 构造AdminProductFileUploadController，保存依赖或校验数据快照，供后续业务处理使用。
    public AdminProductFileUploadController(
            // 声明或接收 service：当前接口依赖的业务服务。
            ProductMediaUploadService service,
            // 声明或接收 currentPrincipalProvider：当前登录身份提供器。
            CurrentPrincipalProvider currentPrincipalProvider) {
        // 保存构造依赖：当前接口依赖的业务服务。
        this.service = service;
        // 保存构造依赖：当前登录身份提供器。
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    // 把 POST 路由绑定到当前写入或动作入口。
    @PostMapping(value = "/product-media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 校验商品媒体后上传私有对象并返回已激活文件元数据。
    public ResponseEntity<ApiResponse<ProductMediaUploadResponse>> upload(
            // 读取 multipart 中命名的上传文件部分。
            @RequestPart("file") MultipartFile file) {
        // 计算并保存 uploaded（已上传文件元数据）：校验商品媒体后上传私有对象并返回已激活文件元数据。
        var uploaded = service.upload(file, currentUserId());
        // 返回ResponseEntity中的业务状态。
        return ResponseEntity.status(HttpStatus.CREATED)
                // 禁止缓存本次响应，避免复用敏感回执或过期下载地址。
                .header("Cache-Control", "no-store")
                // 把业务结果封装为统一 API 响应体。
                .body(ApiResponse.ok(ProductMediaUploadResponse.from(uploaded)));
    }

    // 从当前登录身份读取有效用户标识，缺失时拒绝继续。
    private long currentUserId() {
        // 返回当前登录身份提供器中的本次读取的当前状态。
        return currentPrincipalProvider.current().filter(p -> p.userId() > 0)
                // 目标或有效身份缺失时立即报告对应错误，禁止继续后续处理。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 为当前构造或调用提供用户标识。
                .userId();
    }
}
