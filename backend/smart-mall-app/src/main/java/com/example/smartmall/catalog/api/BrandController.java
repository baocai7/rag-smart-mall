// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入品牌应用服务。
import com.example.smartmall.catalog.application.BrandDirectoryService;
// 引入统一 API 路由前缀。
import com.example.smartmall.shared.api.ApiPaths;
// 引入统一成功与错误响应结构。
import com.example.smartmall.shared.api.ApiResponse;
// 引入有序列表。
import java.util.List;
// 引入HTTP 状态、响应头及响应体。
import org.springframework.http.ResponseEntity;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.GetMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RestController;

// 注册 REST 控制器，方法返回值交由 Spring 序列化为 HTTP 响应。
@RestController
// 设置此控制器的路由前缀。
@RequestMapping(ApiPaths.BASE + "/brands")
// 提供公开品牌查询 HTTP 接口，解析参数并将领域结果封装为统一响应。
public class BrandController {

    // 目录查询应用服务。
    private final BrandDirectoryService service;

    // 注入品牌处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public BrandController(BrandDirectoryService service) {
        // 保存注入的目录查询应用服务。
        this.service = service;
    }

    // 将此操作映射到 GET 查询 路由。
    @GetMapping
    // 解析品牌筛选条件并返回统一分页或列表响应。
    public ResponseEntity<ApiResponse<List<String>>> list() {
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse。
        return ResponseEntity.ok(ApiResponse.ok(service.listAvailableNames()));
    }
}
