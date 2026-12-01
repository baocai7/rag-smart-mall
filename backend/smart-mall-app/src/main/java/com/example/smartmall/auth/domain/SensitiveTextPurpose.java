// 声明敏感文本字段用途所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 枚举敏感文本字段用途允许的取值，集中约束业务编码。
public enum SensitiveTextPurpose {
    // 传入当前表达式确定的业务值，对应上方调用或结果构造中的参数。
    ADDRESS_RECEIVER("sys_user_address.receiver"),
    // 传入当前表达式确定的业务值，对应上方调用或结果构造中的参数。
    ADDRESS_PHONE("sys_user_address.phone"),
    // 传入当前表达式确定的业务值，对应上方调用或结果构造中的参数。
    ADDRESS_DETAIL("sys_user_address.detail");

    // 声明字段用途对应的附加认证数据依赖，由构造器注入后供业务使用。
    private final String associatedData;

    // 通过构造器接收敏感文本字段用途所需依赖，并保存供后续业务调用。
    SensitiveTextPurpose(String associatedData) {
        // 保存字段用途对应的附加认证数据依赖或配置，供实例方法复用。
        this.associatedData = associatedData;
    }

    // associatedData。
    public String associatedData() {
        // 返回字段用途对应的附加认证数据。
        return associatedData;
    }
}
