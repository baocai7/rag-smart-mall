// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

// 提供当前生效的订单待付款保留时间。
public interface OrderPaymentRetentionProvider {
    // 返回当前生效的配置或身份；具体来源由当前实现决定。
    OrderPaymentRetention current();
}
