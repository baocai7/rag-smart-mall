package com.example.smartmall.auth.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.auth.domain.SessionIdGenerator;
import org.springframework.stereotype.Component;

@Component
public class MybatisSessionIdGenerator implements SessionIdGenerator {

    @Override
    public long nextId() {
        return IdWorker.getId();
    }
}
