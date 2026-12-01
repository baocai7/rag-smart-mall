// 声明共享 API 契约包，集中定义各模块共用的响应、路径和 SSE 数据结构。
package com.example.smartmall.shared.api;

// 集中定义版本化 API、管理 API 和内部 API 的路径前缀。
public final class ApiPaths {

    // 定义 BASE 常量，供当前实现统一引用；具体取值见初始化表达式。
    public static final String BASE = "/api/v1";
    // 定义 ADMIN 常量，供当前实现统一引用；具体取值见初始化表达式。
    public static final String ADMIN = BASE + "/admin";
    // 定义 INTERNAL 常量，供当前实现统一引用；具体取值见初始化表达式。
    public static final String INTERNAL = BASE + "/internal";

    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private ApiPaths() {
    }
}
