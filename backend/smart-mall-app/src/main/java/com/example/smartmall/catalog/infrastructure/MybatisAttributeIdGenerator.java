package com.example.smartmall.catalog.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.catalog.domain.AttributeIdGenerator;
import org.springframework.stereotype.Component;

@Component
public class MybatisAttributeIdGenerator implements AttributeIdGenerator {

    @Override
    public long nextId() {
        return IdWorker.getId();
    }
}
