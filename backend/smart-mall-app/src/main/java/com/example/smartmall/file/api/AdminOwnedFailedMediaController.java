// 文件管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.file.api;

// 引入 OwnedFailedMediaQueryService：分页列出当前用户在配置桶中创建的失败商品媒体，仅返回有限文件元数据。
import com.example.smartmall.file.application.OwnedFailedMediaQueryService;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.api.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 Set：集合、可选值及数据校验。
import java.util.Set;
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
@RequestMapping(ApiPaths.BASE+"/admin/files/product-media")
// 提供当前用户失败商品媒体的有限分页列表，拒绝扩展查询范围。
public class AdminOwnedFailedMediaController {
    // 声明或接收 service：当前接口依赖的业务服务。
    private final OwnedFailedMediaQueryService service;
    // 构造AdminOwnedFailedMediaController，保存依赖或校验数据快照，供后续业务处理使用。
    public AdminOwnedFailedMediaController(OwnedFailedMediaQueryService service){
        // 保存构造依赖：当前接口依赖的业务服务。
        this.service=service;
    }
    // 把 GET 路由绑定到当前只读入口。
    @GetMapping("/failed")
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 按已校验的范围和分页边界返回业务列表。
    public ResponseEntity<ApiResponse<OwnedFailedMediaQueryService.Page>> list(@RequestParam MultiValueMap<String,String> query){
        // 根据查询条件判断是否进入本分支（!Set.of("page","size").containsAll(query.keySet())）；条件触发则输入字段或业务规则校验失败的错误。
        if(!Set.of("page","size").containsAll(query.keySet()))throw invalid();
        // 计算并保存 page（页码）：number(query,"page",1,200),size=number(query,"size",10,50)（解析后的整数、查询条件、页码）。
        int page=number(query,"page",1,200),size=number(query,"size",10,50);
        // 返回封装成功响应并禁止客户端缓存。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(service.list(page,size)));
    }
    // 校验查询参数或 JSON 数值的类型、唯一性及数值边界。
    private int number(MultiValueMap<String,String> q,String name,int fallback,int max){
        // 根据待校验名称判断是否进入本分支（!q.containsKey(name))return fallback;）；满足时返回fallback。
        if(!q.containsKey(name))return fallback;
        // 计算并保存 values（values）：打开私有对象输入流，调用者负责关闭。
        var values=q.get(name);
        // 根据每页条数判断是否进入本分支（values==null||values.size()!=1||values.getFirst()==null||!values.getFirst().matches("[1-9][0-9]）；条件触发则输入字段或业务规则校验失败的错误。
        if(values==null||values.size()!=1||values.getFirst()==null||!values.getFirst().matches("[1-9][0-9]{0,2}"))throw invalid();
        // 计算并保存 value（待校验值）：Integer.parseInt(values.getFirst())。
        int value=Integer.parseInt(values.getFirst());
        // 根据待校验值判断是否进入本分支（value>max）；条件触发则输入字段或业务规则校验失败的错误。
        if(value>max)throw invalid();
        // 返回待校验值。
        return value;
    }
    // 构造输入字段或业务规则校验失败的错误。
    private ApiException invalid(){
        // 参数格式或边界不符合接口约定。
        return new ApiException(ErrorCode.VALIDATION_FAILED,"Only single page=1..200 and size=1..50 are allowed.");
    }
}
