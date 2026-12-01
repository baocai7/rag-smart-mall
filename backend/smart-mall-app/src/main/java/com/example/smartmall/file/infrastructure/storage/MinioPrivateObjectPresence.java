// 文件管理模块：MinIO 对象存储适配。
package com.example.smartmall.file.infrastructure.storage;

// 引入 PrivateObjectPresence：仅查询私有对象是否存在的端口，不返回正文和私有地址。
import com.example.smartmall.file.domain.PrivateObjectPresence;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 MinioClient：MinIO 私有对象操作与签名参数。
import io.minio.MinioClient;
// 引入 StatObjectArgs：MinIO 私有对象操作与签名参数。
import io.minio.StatObjectArgs;
// 引入 ErrorResponseException：MinIO 私有对象操作与签名参数。
import io.minio.errors.ErrorResponseException;
// 引入 ConditionalOnProperty：按配置开关选择组件实现。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入 Component：Spring 组件注册。
import org.springframework.stereotype.Component;

// 注册当前模块组件。
@Component
// 只在指定配置开关匹配时启用当前实现。
@ConditionalOnProperty(prefix="smart-mall.infrastructure.minio",name="enabled",havingValue="true")
// 只探测私有对象是否存在；仅 NoSuchKey 表示不存在，其他故障不能伪装成对象已消失。
public class MinioPrivateObjectPresence implements PrivateObjectPresence {
    // 声明或接收 client：外部服务客户端。
    private final MinioClient client;
    // 构造MinioPrivateObjectPresence，保存依赖或校验数据快照，供后续业务处理使用。
    public MinioPrivateObjectPresence(MinioClient client){
        // 保存构造依赖：外部服务客户端。
        this.client=client;
    }
    // 探测对象是否存在，仅明确的不存在结果返回 false。
    @Override public boolean exists(String bucket,String key){
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try{
            // 使用 外部服务客户端 的 statObject 处理当前参数，结果用于本段探测对象是否存在，仅明确的不存在结果返回 false。
            client.statObject(StatObjectArgs.builder().bucket(bucket).object(key).build());
            // 所有前置检查通过，返回本次条件成立或操作已命中的结果。
            return true;
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch(ErrorResponseException exception){
            // 根据本次捕获的异常判断是否进入本分支（"NoSuchKey".equals(exception.errorResponse().code()))return false;）；满足时返回不成立。
            if("NoSuchKey".equals(exception.errorResponse().code()))return false;
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw unavailable();
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch(Exception exception){
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw unavailable();
        }
    }
    // 构造依赖暂时不可用的稳定错误，避免透传底层异常。
    private ApiException unavailable(){
        // 依赖故障，返回固定消息避免暴露内部细节。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Private upload observation is currently unavailable.");
    }
}
