// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 定义知识索引从等待、解析、分块、向量化、写入、验证、切换别名到结束的顺序阶段。
public enum KnowledgeIndexStage {
    // 传入或输出等待领取或执行。
    PENDING,
    // 传入或输出解析知识原文。
    PARSE,
    // 传入或输出规范化并拆分正文片段。
    SPLIT,
    // 传入或输出按批生成片段向量。
    EMBED,
    // 传入或输出向 ES 写入知识片段。
    WRITE_ES,
    // 传入或输出回读并核实索引片段。
    VERIFY,
    // 传入或输出确保新物理索引可从读别名访问。
    SWITCH_ALIAS,
    // 传入或输出流水线处理结束。
    DONE
}
