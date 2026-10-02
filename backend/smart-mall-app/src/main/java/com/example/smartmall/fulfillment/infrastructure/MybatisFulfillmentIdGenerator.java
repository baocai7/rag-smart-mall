package com.example.smartmall.fulfillment.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
import org.springframework.stereotype.Component;

@Component
public class MybatisFulfillmentIdGenerator implements FulfillmentIdGenerator {

    @Override
    public long nextId() {
        return IdWorker.getId();
    }
}
