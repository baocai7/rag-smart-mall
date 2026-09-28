package com.example.smartmall.file.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.file.domain.FileObjectIdGenerator;
import org.springframework.stereotype.Component;

@Component
public class MybatisFileObjectIdGenerator implements FileObjectIdGenerator {

    @Override
    public long nextId() {
        return IdWorker.getId();
    }
}
