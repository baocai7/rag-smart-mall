// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 使用 NotBlank 校验接口入参。
import jakarta.validation.constraints.NotBlank;
// 使用 NotEmpty 校验接口入参。
import jakarta.validation.constraints.NotEmpty;
// 使用 NotNull 校验接口入参。
import jakarta.validation.constraints.NotNull;
// 使用 Size 校验接口入参。
import jakarta.validation.constraints.Size;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// ApplyAfterSaleRequest：封装接口请求参数；字段约束在参数校验阶段生效。
public record ApplyAfterSaleRequest(
        // 要求文本包含非空白字符。
        @NotBlank String type,
        // 接收并校验本次操作原因。
        @NotBlank @Size(max = 255) String reason,
        // 接收并校验业务补充说明。
        @Size(max = 2000) String description,
        // 要求集合至少包含一项。
        @NotEmpty List<ItemRequest> items,
        // 声明售后附件文件编号集合。
        List<String> fileIds
) {
    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record ItemRequest(
            // 要求字段必须提供非空值。
            @NotNull String orderItemId,
            // 声明本行商品数量。
            int quantity
    ) {}
}
