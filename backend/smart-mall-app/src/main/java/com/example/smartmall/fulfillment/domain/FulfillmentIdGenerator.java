// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 为履约持久化记录提供全局编号的端口。
public interface FulfillmentIdGenerator {

    // 生成新的业务记录编号。
    long nextId();
}
