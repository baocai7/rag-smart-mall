// 本文件属于履约模块的HTTP 接口与传输对象包。
package com.example.smartmall.fulfillment.api;

// AdjustInventoryRequest：封装接口请求参数；字段约束在参数校验阶段生效。
public record AdjustInventoryRequest(
        // 声明现存量增减值。
        Integer deltaOnHand,
        // 声明数据版本号。
        Integer version,
        // 声明本次操作原因。
        String reason) {
}
