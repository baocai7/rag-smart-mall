// 文件管理模块：数据库和外部依赖适配。
package com.example.smartmall.file.infrastructure;

// 引入 IdWorker：数据库记录唯一标识生成。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 FileObjectIdGenerator：文件元数据唯一标识生成端口。
import com.example.smartmall.file.domain.FileObjectIdGenerator;
// 引入 Component：Spring 组件注册。
import org.springframework.stereotype.Component;

// 注册当前模块组件。
@Component
// 通过 MyBatis-Plus 雪花标识生成器为文件元数据分配标识。
public class MybatisFileObjectIdGenerator implements FileObjectIdGenerator {

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 生成新的文件元数据唯一标识。
    public long nextId() {
        // 返回新分配的雪花标识。
        return IdWorker.getId();
    }
}
