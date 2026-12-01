// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 生成随机结算预览凭证的端口。
public interface CheckoutPreviewTokenGenerator {

    // 以安全随机字节生成 URL 安全的结算预览凭证。
    String nextToken();
}
