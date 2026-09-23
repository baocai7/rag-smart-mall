package com.example.smartmall.auth.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.auth.domain.UserAddressIdGenerator;
import org.springframework.stereotype.Component;

@Component
public class MybatisUserAddressIdGenerator implements UserAddressIdGenerator {

    @Override
    public long nextId() {
        return IdWorker.getId();
    }
}
