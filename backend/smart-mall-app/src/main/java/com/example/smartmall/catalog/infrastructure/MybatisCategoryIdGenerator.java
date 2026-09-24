package com.example.smartmall.catalog.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.catalog.domain.CategoryIdGenerator;
import org.springframework.stereotype.Component;

@Component
public class MybatisCategoryIdGenerator implements CategoryIdGenerator {

    @Override
    public long nextId() {
        return IdWorker.getId();
    }
}
