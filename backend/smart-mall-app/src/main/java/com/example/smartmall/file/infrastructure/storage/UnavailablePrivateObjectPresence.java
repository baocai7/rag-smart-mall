// 文件管理模块：MinIO 对象存储适配。
package com.example.smartmall.file.infrastructure.storage;

// 引入 PrivateObjectPresence：仅查询私有对象是否存在的端口，不返回正文和私有地址。
import com.example.smartmall.file.domain.PrivateObjectPresence;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 ConditionalOnProperty：按配置开关选择组件实现。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入 Component：Spring 组件注册。
import org.springframework.stereotype.Component;

// 注册当前模块组件。
@Component
// 只在指定配置开关匹配时启用当前实现。
@ConditionalOnProperty(prefix="smart-mall.infrastructure.minio",name="enabled",havingValue="false",matchIfMissing=true)
// 在对象存储未启用时报告不可观测，避免把依赖故障当作对象不存在。
public class UnavailablePrivateObjectPresence implements PrivateObjectPresence {
    // 探测对象是否存在，仅明确的不存在结果返回 false。
    @Override public boolean exists(String bucket,String key){
        // 依赖故障，返回固定消息避免暴露内部细节。
        throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Private upload observation is currently unavailable.");
    }
}
