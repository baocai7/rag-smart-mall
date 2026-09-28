package com.example.smartmall.catalog.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.catalog.domain.ProductSkuIdGenerator;
import org.springframework.stereotype.Component;

@Component
public class MybatisProductSkuIdGenerator implements ProductSkuIdGenerator {

    @Override
    public long nextId() {
        return IdWorker.getId();
    }
}
