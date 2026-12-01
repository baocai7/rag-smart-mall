// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 为交易持久化记录提供全局编号的端口。
public interface TradeIdGenerator {

    // 生成新的业务记录编号。
    long nextId();
}
