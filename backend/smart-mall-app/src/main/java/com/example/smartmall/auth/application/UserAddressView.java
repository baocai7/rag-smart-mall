// 声明用户收货地址所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 通过构造器接收用户收货地址所需依赖，并保存供后续业务调用。
public record UserAddressView(
        // 接收记录 ID，供本方法或记录组件使用。
        long id,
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
        // 接收是否默认地址，供本方法或记录组件使用。
        boolean defaultAddress) {
}
