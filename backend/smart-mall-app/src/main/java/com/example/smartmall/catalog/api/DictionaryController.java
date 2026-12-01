// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入字典应用服务。
import com.example.smartmall.catalog.application.DictionaryService;
// 引入统一 API 路由前缀。
import com.example.smartmall.shared.api.ApiPaths;
// 引入统一成功与错误响应结构。
import com.example.smartmall.shared.api.ApiResponse;
// 引入正则表达式规则。
import jakarta.validation.constraints.Pattern;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.Size;
// 引入HTTP 状态、响应头及响应体。
import org.springframework.http.ResponseEntity;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.validation.annotation.Validated;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.GetMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.PathVariable;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RestController;

// 注册 REST 控制器，方法返回值交由 Spring 序列化为 HTTP 响应。
@RestController
// 启用控制器方法参数约束校验。
@Validated
// 设置此控制器的路由前缀。
@RequestMapping(ApiPaths.BASE + "/dictionaries")
// 提供公开字典查询 HTTP 接口，解析参数并将领域结果封装为统一响应。
public class DictionaryController {

    // 字典读取与缓存服务。
    private final DictionaryService dictionaryService;

    // 注入字典处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public DictionaryController(DictionaryService dictionaryService) {
        // 保存注入的字典读取与缓存服务。
        this.dictionaryService = dictionaryService;
    }

    // 将此操作映射到 GET 查询 路由。
    @GetMapping("/{typeCode}/items")
    // 读取路由指定的字典类型，将字典与条目封装为统一 HTTP 成功响应。
    public ResponseEntity<ApiResponse<DictionaryResponse>> get(
            @PathVariable
            @Size(min = 1, max = 64)
            @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]*$", message = "must be a dictionary type code")
            // 字典类型编码。
            String typeCode) {
        // 设置转换后的接口响应数据：将应用服务返回的领域数据映射为接口响应字段。
        DictionaryResponse response = DictionaryResponse.from(dictionaryService.get(typeCode));
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse。
        return ResponseEntity.ok(ApiResponse.ok(response));
    }
}
