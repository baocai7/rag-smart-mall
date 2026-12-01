// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入品牌写入命令。
import com.example.smartmall.catalog.application.UpdateBrandCommand;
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

// 定义品牌请求体；字段上的校验注解约束输入格式，具体业务规则由应用服务继续检查。
public record UpdateBrandRequest(
        // 显示名称；长度不超过 128。
        @Size(max = 128) String name,
        // 描述文本。
        JsonNode description,
        // 排序规则；不得小于 0。
        @Min(0) Integer sort,
        // 记录版本；不得小于 0。
        @Min(0) Long version) {

    // 将请求体转换为应用层更新命令，保留字段是否显式提供的标记。
    public UpdateBrandCommand toCommand() {
        // 区分描述字段缺省与显式 null：缺省保留旧描述，null 表示清空。
        boolean descriptionSpecified = description != null;
        // 设置descriptionValue：空值，表示该可选字段未设置。
        String descriptionValue = null;
        // 请求显式提供非空描述字段，读取该文本作为更新值。
        if (descriptionSpecified && !description.isNull()) {
            // 品牌描述不是 JSON 字符串，拒绝非文本更新。
            if (!description.isTextual()) {
                // 抛出错误：输入不满足字段约束。
                throw new ApiException(ErrorCode.VALIDATION_FAILED,
                        "description must be a string or null.");
            }
            // 设置descriptionValue：描述文本的textValue。
            descriptionValue = description.textValue();
        }
        // 返回品牌写入命令。
        return new UpdateBrandCommand(
                name, descriptionSpecified, descriptionValue, sort, version, 0);
    }
}
