// 声明工作台指标及其权限定义所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.domain;

// 枚举工作台指标及其权限定义允许的取值，集中约束业务编码。
public enum DashboardMetric {
    // 传入CATALOG_REVIEW、PRODUCT_INDEX_FAILURES、KNOWLEDGE_INDEX_FAILURES，按上方方法或记录构造器的参数顺序绑定。
    CATALOG_REVIEW, PRODUCT_INDEX_FAILURES, KNOWLEDGE_INDEX_FAILURES,
    // 传入SUPPORT_ACTIVE、FULFILLMENT_WAITING、PLATFORM_ALERTS，按上方方法或记录构造器的参数顺序绑定。
    SUPPORT_ACTIVE, FULFILLMENT_WAITING, PLATFORM_ALERTS
}
