package com.example.smartmall.embedding.domain;

// 区分向量维数不一致与其他供应商错误，便于上层阻止错误索引写入。
public class EmbeddingDimensionMismatchException extends RuntimeException {

    // 用调用方提供的维数错误描述构造异常。
    public EmbeddingDimensionMismatchException(String message) {
        // 保留维数校验失败的业务说明。
        super(message);
    }
}
