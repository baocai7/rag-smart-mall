// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;

// 把受支持文件解析为带页码正文与复核标记的端口。
public interface KnowledgeDocumentParser {

    // 校验请求或文件内容并转换为业务可用的数据结构。
    ParsedKnowledgeDocument parse(Path path, String extension);
}
