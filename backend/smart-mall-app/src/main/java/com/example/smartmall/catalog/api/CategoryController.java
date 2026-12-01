// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入类目应用服务。
import com.example.smartmall.catalog.application.CategoryTreeService;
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
@RequestMapping(ApiPaths.BASE + "/categories")
// 提供公开类目查询 HTTP 接口，解析参数并将领域结果封装为统一响应。
public class CategoryController {

    // 公开类目树构建服务。
    private final CategoryTreeService categoryTreeService;

    // 注入类目处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public CategoryController(CategoryTreeService categoryTreeService) {
        // 保存注入的公开类目树构建服务。
        this.categoryTreeService = categoryTreeService;
    }

    // 将此操作映射到 GET 查询 路由。
    @GetMapping
    // 读取启用类目，建立父子分组并稳定排序，最后递归生成目录树。
    public ResponseEntity<ApiResponse<List<CategoryResponse>>> getTree() {
        // 设置转换后的接口响应数据：为当前集合建立逐项转换的数据流。
        List<CategoryResponse> response = categoryTreeService.getTree().stream()
                // 将每条已读取数据转换为所需的类目结果结构。
                .map(CategoryResponse::from)
                // 收集转换后的元素，形成不可修改的结果列表。
                .toList();
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse。
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
