// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入商品应用服务。
import com.example.smartmall.catalog.application.PublicProductService;
// 引入商品原始筛选条件。
import com.example.smartmall.catalog.application.PublicProductListCriteria;
// 引入统一 API 路由前缀。
import com.example.smartmall.shared.api.ApiPaths;
// 引入统一成功与错误响应结构。
import com.example.smartmall.shared.api.ApiResponse;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入HTTP 状态、响应头及响应体。
import org.springframework.http.ResponseEntity;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.GetMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.PathVariable;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RequestParam;
// 引入Spring 路由、权限或请求字段校验。
import org.springframework.web.bind.annotation.RestController;

// 注册 REST 控制器，方法返回值交由 Spring 序列化为 HTTP 响应。
@RestController
// 设置此控制器的路由前缀。
@RequestMapping(ApiPaths.BASE + "/products")
// 提供公开商品查询 HTTP 接口，解析参数并将领域结果封装为统一响应。
public class PublicProductController {

    // 目录查询应用服务。
    private final PublicProductService service;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public PublicProductController(PublicProductService service) {
        // 保存注入的目录查询应用服务。
        this.service = service;
    }

    // 将此操作映射到 GET 查询 路由。
    @GetMapping
    // 解析商品筛选条件并返回统一分页或列表响应。
    public ResponseEntity<ApiResponse<PublicProductPageResponse>> list(
            // 请求中的关键字；从查询参数取得。
            @RequestParam(required = false) String q,
            // 类目 ID；从查询参数取得。
            @RequestParam(required = false) String categoryId,
            // 品牌名称或记录；从查询参数取得。
            @RequestParam(required = false) String brand,
            // 最低价格筛选值；从查询参数取得。
            @RequestParam(required = false) String minPrice,
            // 最高价格筛选值；从查询参数取得。
            @RequestParam(required = false) String maxPrice,
            // 仅查询上架商品的标记；从查询参数取得。
            @RequestParam(required = false) String onSaleOnly,
            // 排序规则；从查询参数取得。
            @RequestParam(required = false) String sort,
            // 页码（从 1 开始）；从查询参数取得。
            @RequestParam(required = false) String page,
            // 每页条数；从查询参数取得。
            @RequestParam(required = false) String size) {
        // 设置列表筛选条件：公开目录的类目、品牌、价格、排序与分页原始参数。
        PublicProductListCriteria criteria = new PublicProductListCriteria(
                q, categoryId, brand, minPrice, maxPrice, onSaleOnly, sort, page, size);
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse。
        return ResponseEntity.ok(ApiResponse.ok(PublicProductPageResponse.from(
                service.list(criteria))));
    }

    // 将此操作映射到 GET 查询 路由。
    @GetMapping("/{productId}")
    // 按商品 ID 读取详情，不存在时返回资源不存在错误。
    public ResponseEntity<ApiResponse<PublicProductDetailResponse>> detail(
            // 商品 ID；从路由路径取得。
            @PathVariable String productId) {
        // 返回HTTP 200 响应，并将业务结果封装到统一 ApiResponse。
        return ResponseEntity.ok(ApiResponse.ok(
                PublicProductDetailResponse.from(service.getDetail(parseId(productId)))));
    }

    // 把路径 ID 文本解析到当前支持的非负 long 范围，拒绝格式错误及范围溢出。
    private long parseId(String productId) {
        // 尝试解析数字，格式或范围异常交由后续分支转换成参数错误。
        try {
            // 设置记录标识：把 ID 或分页文本解析为整数，并保留溢出检查。
            long id = Long.parseUnsignedLong(productId);
            // 无符号 ID 超出当前支持的正 long 范围，拒绝该参数。
            if (id < 0) {
                // 抛出错误：数值格式或范围非法，交由外层统一转换为参数错误。
                throw new NumberFormatException();
            }
            // 返回记录标识。
            return id;
        // 把整数、金额的格式或精度问题转换为参数校验错误。
        } catch (NumberFormatException exception) {
            // 抛出错误：输入不满足字段约束。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "productId must be an unsigned integer within the supported ID range.");
        }
    }
}
