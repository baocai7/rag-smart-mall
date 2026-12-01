// 声明用户角色所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.api;

// 引入 UserRoleChangeResult：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.UserRoleChangeResult;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;

// 通过构造器接收用户角色所需依赖，并保存供后续业务调用。
public record UserRoleResponse(String userId, List<String> roleCodes, boolean changed) {

    // 将业务层对象映射为接口响应。
    static UserRoleResponse from(UserRoleChangeResult result) {
        // 构造并返回用户角色对象，字段按下方实参组织。
        return new UserRoleResponse(
                // 传入ID 的无符号十进制文本，避免前端数字精度丢失，对应上方调用或结果构造中的参数。
                Long.toUnsignedString(result.userId()),
                // 传入按映射、过滤或排序规则处理后的集合，对应上方调用或结果构造中的参数。
                result.roleCodes().stream().sorted().toList(),
                // 传入本次处理结果中的changed，对应上方调用或结果构造中的参数。
                result.changed());
    }
}
