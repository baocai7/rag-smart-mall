// 声明用户收货地址所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.api;

// 引入 UserAddressView：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.application.UserAddressView;
// 引入 JsonProperty：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.annotation.JsonProperty;

// 通过构造器接收用户收货地址所需依赖，并保存供后续业务调用。
public record UserAddressResponse(
        // 接收记录 ID，供本方法或记录组件使用。
        String id,
        // 接收脱敏后的收件人姓名，供本方法或记录组件使用。
        String receiverMasked,
        // 接收脱敏后的联系电话，供本方法或记录组件使用。
        String phoneMasked,
        // 接收省级行政区编码，供本方法或记录组件使用。
        String provinceCode,
        // 接收市级行政区编码，供本方法或记录组件使用。
        String cityCode,
        // 接收区县行政区编码，供本方法或记录组件使用。
        String districtCode,
        // 接收脱敏后的详细地址，供本方法或记录组件使用。
        String detailMasked,
        // 接收地址标签，供本方法或记录组件使用。
        String addressLabel,
        // 显式约定 JSON 字段与 Java 组件的映射。
        @JsonProperty("isDefault") boolean defaultAddress) {

    // 将业务层对象映射为接口响应。
    static UserAddressResponse from(UserAddressView view) {
        // 构造并返回用户收货地址对象，字段按下方实参组织。
        return new UserAddressResponse(
                // 传入ID 的无符号十进制文本，避免前端数字精度丢失，对应上方调用或结果构造中的参数。
                Long.toUnsignedString(view.id()),
                // 传入view中的脱敏后的收件人姓名，对应上方调用或结果构造中的参数。
                view.receiverMasked(),
                // 传入view中的脱敏后的联系电话，对应上方调用或结果构造中的参数。
                view.phoneMasked(),
                // 传入view中的省级行政区编码，对应上方调用或结果构造中的参数。
                view.provinceCode(),
                // 传入view中的市级行政区编码，对应上方调用或结果构造中的参数。
                view.cityCode(),
                // 传入view中的区县行政区编码，对应上方调用或结果构造中的参数。
                view.districtCode(),
                // 传入view中的脱敏后的详细地址，对应上方调用或结果构造中的参数。
                view.detailMasked(),
                // 传入view中的地址标签，对应上方调用或结果构造中的参数。
                view.addressLabel(),
                // 传入view中的是否默认地址，对应上方调用或结果构造中的参数。
                view.defaultAddress());
    }
}
