// 文件管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.file.api;

// 引入 ManagedFileAccessService：查询管理员可访问的商品媒体，并在返回五分钟签名地址前复核数据库商品管理权限。
import com.example.smartmall.file.application.ManagedFileAccessService;
// 引入 ApiPaths：统一 API 路径与响应包装。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 URI：URI 提供的类型或方法支持。
import java.net.URI;
// 引入 CacheControl：HTTP 状态、头部和响应类型。
import org.springframework.http.CacheControl;
// 引入 HttpStatus：HTTP 状态、头部和响应类型。
import org.springframework.http.HttpStatus;
// 引入 ResponseEntity：HTTP 状态、头部和响应类型。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：Spring 接口或当前用户权限校验。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 GetMapping：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.GetMapping;
// 引入 PathVariable：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.PathVariable;
// 引入 RequestMapping：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RestController：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.RestController;

// 注册返回 HTTP 响应的控制器。
@RestController
// 声明当前控制器的公共 URL 前缀。
@RequestMapping(ApiPaths.BASE + "/admin/files")
// 为具备当前商品管理权限的用户返回有效媒体签名地址的临时重定向。
public class AdminProductFileController {

    // 声明或接收 service：当前接口依赖的业务服务。
    private final ManagedFileAccessService service;

    // 构造AdminProductFileController，保存依赖或校验数据快照，供后续业务处理使用。
    public AdminProductFileController(ManagedFileAccessService service) {
        // 保存构造依赖：当前接口依赖的业务服务。
        this.service = service;
    }

    // 把 GET 路由绑定到当前只读入口。
    @GetMapping("/{fileId}/content")
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 设置 HTTP 测试请求正文或获取文件内容入口。
    public ResponseEntity<Void> content(@PathVariable String fileId) {
        // 计算并保存 location（有时效的下载跳转地址）：只对满足当前访问范围的有效媒体生成五分钟签名下载地址。
        URI location = service.createProductMediaUrl(parseId(fileId));
        // 返回ResponseEntity中的业务状态。
        return ResponseEntity.status(HttpStatus.TEMPORARY_REDIRECT)
                // 把临时签名地址写入 HTTP Location 头。
                .location(location)
                // 禁止缓存本次响应，避免复用敏感回执或过期下载地址。
                .cacheControl(CacheControl.noStore())
                // 完成当前请求参数或 HTTP 响应对象的构造。
                .build();
    }

    // 解析支持范围内的标识，拒绝格式错误或溢出。
    private long parseId(String fileId) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 id（记录标识）：Long.parseUnsignedLong(fileId)（文件标识）。
            long id = Long.parseUnsignedLong(fileId);
            // 条件 id < 0) 决定当前分支。
            if (id < 0) {
                // 把格式、符号或数值溢出纳入标识校验失败处理。
                throw new NumberFormatException();
            }
            // 返回记录标识。
            return id;
        }
        // 把格式错误和数值溢出统一映射为参数校验失败。
        catch (NumberFormatException exception) {
            // 参数格式或边界不符合接口约定。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "fileId must be an unsigned integer within the supported ID range.");
        }
    }
}
