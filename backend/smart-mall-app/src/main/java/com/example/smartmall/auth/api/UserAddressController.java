// 声明用户收货地址所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.api;

// 引入 CreateUserAddressCommand：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.CreateUserAddressCommand;
// 引入 UpdateUserAddressCommand：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.UpdateUserAddressCommand;
// 引入 UserAddressService：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.UserAddressService;
// 引入 ApiPaths：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiPaths;
// 引入 ApiResponse：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.api.ApiResponse;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 Valid：声明输入字段和请求的校验约束。
import jakarta.validation.Valid;
// 引入 URI，用于本文件的类型声明与实现依赖。
import java.net.URI;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 CacheControl：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.CacheControl;
// 引入 ResponseEntity：设置 HTTP 状态、响应头与 Cookie 属性。
import org.springframework.http.ResponseEntity;
// 引入 PreAuthorize：使用认证、授权、密码散列或 JWT 能力。
import org.springframework.security.access.prepost.PreAuthorize;
// 引入 Validated，用于本文件的类型声明与实现依赖。
import org.springframework.validation.annotation.Validated;
// 引入 DeleteMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.DeleteMapping;
// 引入 GetMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.GetMapping;
// 引入 PatchMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.PatchMapping;
// 引入 PathVariable：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.PathVariable;
// 引入 PostMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.PostMapping;
// 引入 RequestBody：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestBody;
// 引入 RequestMapping：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RequestMapping;
// 引入 RestController：声明 HTTP 路由、请求绑定及控制器。
import org.springframework.web.bind.annotation.RestController;

// 注册 REST 控制器，由 Spring 将返回对象序列化为 HTTP 响应。
@RestController
// 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
@Validated
// 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
@RequestMapping(ApiPaths.BASE + "/users/me/addresses")
// 进入接口前由 Spring Security 校验这里声明的访问权限。
@PreAuthorize("hasRole('CUSTOMER')")
// 用户收货地址：接收 HTTP 参数，调用应用服务并构造响应。
public class UserAddressController {

    // 声明addressService依赖，由构造器注入后供业务使用。
    private final UserAddressService addressService;
    // 声明currentPrincipalProvider依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider currentPrincipalProvider;

    // 通过构造器接收用户收货地址所需依赖，并保存供后续业务调用。
    public UserAddressController(
            // 接收addressService，供本方法或记录组件使用。
            UserAddressService addressService,
            // 接收currentPrincipalProvider，供本方法或记录组件使用。
            CurrentPrincipalProvider currentPrincipalProvider) {
        // 保存addressService依赖或配置，供实例方法复用。
        this.addressService = addressService;
        // 保存currentPrincipalProvider依赖或配置，供实例方法复用。
        this.currentPrincipalProvider = currentPrincipalProvider;
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @GetMapping
    // 读取用户收货地址列表。
    public ResponseEntity<ApiResponse<List<UserAddressResponse>>> list() {
        // 将用户所属地址逐项映射为响应 DTO，组成脱敏地址列表供接口返回。
        List<UserAddressResponse> addresses = addressService.list().stream()
                // 把当前元素转换为响应、业务值或视图。
                .map(UserAddressResponse::from)
                // 汇总为不可变结果列表。
                .toList();
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(addresses));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PostMapping
    // 创建用户收货地址记录。
    public ResponseEntity<ApiResponse<UserAddressResponse>> create(
            // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
            @Valid @RequestBody CreateUserAddressRequest request) {
        // 取得从安全上下文取得本次请求所属用户 ID的结果，保存为用户 ID供后续使用。
        long userId = currentUserId();
        // 取得UserAddressResponse经 from 处理得到的业务值，保存为用户收货地址响应 DTO供后续使用。
        UserAddressResponse response = UserAddressResponse.from(addressService.create(
                // 传入用户收货地址对象，对应上方调用或结果构造中的参数。
                new CreateUserAddressCommand(
                        // 传入用户 ID、用户收货地址请求 DTO中的收件人姓名、用户收货地址请求 DTO中的手机号、用户收货地址请求 DTO中的省级行政区编码，按上方方法或记录构造器的参数顺序绑定。
                        userId, request.receiver(), request.phone(), request.provinceCode(),
                        // 传入用户收货地址请求 DTO中的市级行政区编码、用户收货地址请求 DTO中的区县行政区编码、用户收货地址请求 DTO中的详细地址，按上方方法或记录构造器的参数顺序绑定。
                        request.cityCode(), request.districtCode(), request.detail(),
                        // 传入用户收货地址请求 DTO中的地址标签、用户收货地址请求 DTO中的是否默认地址，按上方方法或记录构造器的参数顺序绑定。
                        request.addressLabel(), request.defaultAddress())));
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity
                // 为创建成功响应设置 Location 地址。
                .created(URI.create(ApiPaths.BASE + "/users/me/addresses/" + response.id()))
                // 设置禁止存储等响应缓存策略。
                .cacheControl(CacheControl.noStore())
                // 将业务结果封装到统一响应体。
                .body(ApiResponse.ok(response));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PatchMapping("/{addressId}")
    // 更新用户收货地址记录。
    public ResponseEntity<ApiResponse<UserAddressResponse>> update(
            // 从请求体、查询串或路径绑定下方接口参数。
            @PathVariable String addressId,
            // 在请求绑定或记录创建时检查声明的必填、长度、格式及数值约束。
            @Valid @RequestBody UpdateUserAddressRequest request) {
        // 取得UserAddressResponse经 from 处理得到的业务值，保存为用户收货地址响应 DTO供后续使用。
        UserAddressResponse response = UserAddressResponse.from(addressService.update(
                // 传入用户收货地址对象，对应上方调用或结果构造中的参数。
                new UpdateUserAddressCommand(
                        // 传入从安全上下文取得本次请求所属用户 ID的结果、把地址路径参数校验为支持范围内的正整数的结果、用户收货地址请求 DTO中的收件人姓名、用户收货地址请求 DTO中的手机号，按上方方法或记录构造器的参数顺序绑定。
                        currentUserId(), parseAddressId(addressId), request.receiver(), request.phone(),
                        // 传入用户收货地址请求 DTO中的省级行政区编码、用户收货地址请求 DTO中的市级行政区编码、用户收货地址请求 DTO中的区县行政区编码，按上方方法或记录构造器的参数顺序绑定。
                        request.provinceCode(), request.cityCode(), request.districtCode(),
                        // 传入用户收货地址请求 DTO中的详细地址、用户收货地址请求 DTO中的地址标签，按上方方法或记录构造器的参数顺序绑定。
                        request.detail(), request.addressLabel())));
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(response));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @PatchMapping("/{addressId}/default")
    // 将指定地址设为默认地址。
    public ResponseEntity<ApiResponse<UserAddressResponse>> setDefault(
            // 从请求体、查询串或路径绑定下方接口参数。
            @PathVariable String addressId) {
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.ok(
                // 传入UserAddressResponse经 from 处理得到的业务值，对应上方调用或结果构造中的参数。
                UserAddressResponse.from(addressService.setDefault(currentUserId(), parseAddressId(addressId)))));
    }

    // 将下方处理逻辑映射到注解声明的 HTTP 路径或请求方法。
    @DeleteMapping("/{addressId}")
    // 删除用户收货地址记录。
    public ResponseEntity<Void> delete(@PathVariable String addressId) {
        // 传入addressService经 delete 处理得到的业务值，对应上方调用或结果构造中的参数。
        addressService.delete(currentUserId(), parseAddressId(addressId));
        // 返回统一业务响应，并由下方构造过程设置 HTTP 状态、响应头或响应体。
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    // 从安全上下文取得本次请求所属用户 ID。
    private long currentUserId() {
        // 取得currentPrincipalProvider中的当前记录或身份，保存为当前认证主体供后续使用。
        CurrentPrincipal principal = currentPrincipalProvider.current()
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new IllegalStateException("Authenticated principal is unavailable"));
        // 返回当前认证主体中的用户 ID。
        return principal.userId();
    }

    // 把地址路径参数校验为支持范围内的正整数。
    private long parseAddressId(String value) {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得去除首尾空白后的文本，保存为记录 ID供后续使用。
            long id = Long.parseUnsignedLong(value.trim());
            // 若当前数据与业务边界比较所得的判定，进入此分支处理。
            if (id <= 0) {
                // 抛出 NumberFormatException，阻止无效数据或失败状态继续处理。
                throw new NumberFormatException();
            }
            // 返回记录 ID。
            return id;
        // 处理运行时失败；按本分支释放资源、记录清理故障或保持原异常。
        } catch (RuntimeException exception) {
            // 以参数校验失败错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    // 传入约定的文本或状态常量，对应上方调用或结果构造中的参数。
                    "addressId must be a positive integer within the supported ID range.");
        }
    }
}
