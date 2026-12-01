// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入类目写入命令。
import com.example.smartmall.catalog.application.UpdateCategoryCommand;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ApiException;
// 引入统一业务异常及对外错误编码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入JSON 字段类型及显式 null 检查。
import com.fasterxml.jackson.databind.JsonNode;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.Min;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.Size;

// 定义类目请求体；字段上的校验注解约束输入格式，具体业务规则由应用服务继续检查。
public record UpdateCategoryRequest(
        // 显示名称；长度不超过 128。
        @Size(max = 128) String name,
        // 父类目 ID。
        JsonNode parentId,
        // 排序规则；不得小于 0。
        @Min(0) Integer sort,
        // 记录版本；不得小于 0。
        @Min(0) Long version) {

    // 将请求体转换为应用层更新命令，保留字段是否显式提供的标记。
    public UpdateCategoryCommand toCommand() {
        // 区分父类目字段缺省与显式 null：缺省保留原父节点，null 表示移为根类目。
        boolean parentSpecified = parentId != null;
        // 设置parentValue：空值，表示该可选字段未设置。
        String parentValue = null;
        // 请求显式提供非空父类目字段，需要从 JSON 字符串读取父 ID。
        if (parentSpecified && !parentId.isNull()) {
            // 父类目 ID 必须使用 JSON 字符串形式，拒绝隐式类型转换。
            if (!parentId.isTextual()) {
                // 抛出错误：输入不满足字段约束。
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        "parentId must be a string or null.");
            }
            // 设置parentValue：父类目 ID的textValue。
            parentValue = parentId.textValue();
        }
        // 返回类目写入命令。
        return new UpdateCategoryCommand(name, parentSpecified, parentValue, sort, version, 0);
    }
}
