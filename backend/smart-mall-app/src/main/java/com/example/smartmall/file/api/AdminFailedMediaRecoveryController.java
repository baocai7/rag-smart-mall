// 文件管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.file.api;

// 引入 OwnedFailedMediaRecoveryService：从登录身份和数据库对象路径限定恢复范围，要求显式确认并在处理后复核权限。
import com.example.smartmall.file.application.OwnedFailedMediaRecoveryService;
// 引入 ApiPaths：统一 API 路径与响应包装。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：统一 API 路径与响应包装。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 JsonParser：严格 JSON 解析与请求字段校验。
import com.fasterxml.jackson.core.JsonParser;
// 引入 *：严格 JSON 解析与请求字段校验。
import com.fasterxml.jackson.databind.*;
// 引入 CacheControl：HTTP 状态、头部和响应类型。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity：HTTP 状态、头部和响应类型。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：Spring 接口或当前用户权限校验。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 MultiValueMap：MultiValueMap 提供的类型或方法支持。
import org.springframework.util.MultiValueMap;
// 引入 *：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.bind.annotation.*;

// 注册返回 HTTP 响应的控制器。
@RestController
// 声明当前控制器的公共 URL 前缀。
@RequestMapping(ApiPaths.BASE+"/admin/files")
// 只接受单一 confirmed=true JSON 请求，对当前所有者失败媒体执行恢复清理。
public class AdminFailedMediaRecoveryController {
    // 严格 JSON 读取器，拒绝重复键及根节点之后的多余内容。
    private static final ObjectReader JSON=new ObjectMapper().readerFor(JsonNode.class)
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            .with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    // 声明或接收 service：当前接口依赖的业务服务。
    private final OwnedFailedMediaRecoveryService service;
    // 构造AdminFailedMediaRecoveryController，保存依赖或校验数据快照，供后续业务处理使用。
    public AdminFailedMediaRecoveryController(OwnedFailedMediaRecoveryService service){
        // 保存构造依赖：当前接口依赖的业务服务。
        this.service=service;
    }

    // 把 POST 路由绑定到当前写入或动作入口。
    @PostMapping(value="/{fileId}/recovery",consumes="application/json")
    // 在 HTTP 入口校验所需权限，业务内部仍核对数据库当前授权。
    @PreAuthorize("hasAuthority('catalog:manage')")
    // 核对当前所有者、显式确认及失败文件状态后恢复清理。
    public ResponseEntity<ApiResponse<Receipt>> recover(@PathVariable String fileId,@RequestParam MultiValueMap<String,String> query,@RequestBody String body){
        // 根据查询条件判断是否进入本分支（!query.isEmpty()||body.length()>128）；条件触发则输入字段或业务规则校验失败的错误。
        if(!query.isEmpty()||body.length()>128)throw invalid();
        // 声明或接收 id：记录标识。
        long id;
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 根据文件标识判断是否进入本分支（!fileId.matches("[1-9][0-9]）；条件触发则输入字段或业务规则校验失败的错误。
            if(!fileId.matches("[1-9][0-9]{0,18}"))throw invalid();
            // 更新 id（记录标识）为Long.parseLong(fileId)（文件标识）。
            id=Long.parseLong(fileId);
        }
        // 把格式错误和数值溢出统一映射为参数校验失败。
        catch(NumberFormatException e){
            // 输入字段或业务规则校验失败的错误。
            throw invalid();
        }
        // 声明或接收 input：输入数据或输入流。
        JsonNode input;
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 更新 input（输入数据或输入流）为JSON.readTree(body)（启用严格解析的 JSON 读取器、原始 JSON 请求体）。
            input=JSON.readTree(body);
        }
        // 捕获流读取或临时文件 IO 失败，转换业务错误或记录清理日志。
        catch(java.io.IOException e){
            // 输入字段或业务规则校验失败的错误。
            throw invalid();
        }
        // 根据显式确认标记判断是否进入本分支（input==null||!input.isObject()||input.size()!=1||!input.has("confirmed")||!input.get("confirmed").isBoolean()||!input.get("confirmed").booleanValue()）；条件触发则输入字段或业务规则校验失败的错误。
        if(input==null||!input.isObject()||input.size()!=1||!input.has("confirmed")||!input.get("confirmed").isBoolean()||!input.get("confirmed").booleanValue())throw invalid();
        // 计算并保存 result（本次处理结果）：核对当前所有者、显式确认及失败文件状态后恢复清理。
        var result=service.recover(id,true);
        // 返回将标识转换为十进制文本。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(new Receipt(Long.toString(id),result.name())));
    }
    // 构造输入字段或业务规则校验失败的错误。
    private ApiException invalid(){
        // 参数格式或边界不符合接口约定。
        return new ApiException(ErrorCode.VALIDATION_FAILED,"Only a positive fileId and JSON confirmed=true are accepted; query parameters are not allowed.");
    }
    // 精确操作的持久回执或对外确认结果。
    public record Receipt(String fileId,String recoveryState){
    }
}
