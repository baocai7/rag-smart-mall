package com.example.smartmall.catalog.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.catalog.domain.ProductIdGenerator;
import org.springframework.stereotype.Component;

@Component
public class MybatisProductIdGenerator implements ProductIdGenerator {

    @Override
    public long nextId() {
        return IdWorker.getId();
    }
}
