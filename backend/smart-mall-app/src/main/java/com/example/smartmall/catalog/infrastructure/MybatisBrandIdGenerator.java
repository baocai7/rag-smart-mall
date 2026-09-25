package com.example.smartmall.catalog.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.catalog.domain.BrandIdGenerator;
import org.springframework.stereotype.Component;

@Component
public class MybatisBrandIdGenerator implements BrandIdGenerator {

    @Override
    public long nextId() {
        return IdWorker.getId();
    }
}
