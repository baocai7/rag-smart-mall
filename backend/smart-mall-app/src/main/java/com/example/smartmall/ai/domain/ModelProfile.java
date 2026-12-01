package com.example.smartmall.ai.domain;

// 管理端可见的模型配置档案，引用基础地址配置键而非认证密钥。
// 字段 id：数据库主键，区别于对外公开编号。
// 字段 profileCode：模型配置档案的稳定代码。
// 字段 provider：模型供应商标识。
// 字段 capability：模型能力类型，如聊天或向量。
public record ModelProfile(long id, String profileCode, String provider, String capability,
        // 供应商模型名称；基础地址在配置中的键名，不是认证密钥；向量模型输出维数，聊天档案可为空；模型上下文容量配置。
        String modelName, String baseUrlConfigKey, Integer embeddingDims, Integer contextWindow,
        // 扩展模型选项的 JSON 表示；该记录当前业务状态，状态流转由服务层约束；数据库并发控制或配置版本号。
        String optionsJson, String status, int version) { }
