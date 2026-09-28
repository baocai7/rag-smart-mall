package com.example.smartmall.catalog.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.catalog.domain.ProductMediaIdGenerator;
import org.springframework.stereotype.Component;

@Component
public class MybatisProductMediaIdGenerator implements ProductMediaIdGenerator {

    @Override
    public long nextId() {
        return IdWorker.getId();
    }
}
