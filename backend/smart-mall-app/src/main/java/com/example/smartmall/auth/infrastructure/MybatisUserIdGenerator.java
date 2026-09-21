package com.example.smartmall.auth.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.auth.domain.UserIdGenerator;
import org.springframework.stereotype.Component;

@Component
public class MybatisUserIdGenerator implements UserIdGenerator {

    @Override
    public long nextId() {
        return IdWorker.getId();
    }
}
