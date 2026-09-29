package com.example.smartmall.trade.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.trade.domain.TradeIdGenerator;
import org.springframework.stereotype.Component;

@Component
public class MybatisTradeIdGenerator implements TradeIdGenerator {

    @Override
    public long nextId() {
        return IdWorker.getId();
    }
}
