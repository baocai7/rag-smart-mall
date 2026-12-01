// 声明手机号密文与查询摘要所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 通过构造器接收手机号密文与查询摘要所需依赖，并保存供后续业务调用。
public record ProtectedMobile(byte[] cipherText, byte[] lookupHash) {

    // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
    public ProtectedMobile {
        // 更新加密后的字节数据为字节数组副本，隔离调用方对内部敏感数据的修改。
        cipherText = cipherText.clone();
        // 更新手机号查询摘要为字节数组副本，隔离调用方对内部敏感数据的修改。
        lookupHash = lookupHash.clone();
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // cipherText。
    public byte[] cipherText() {
        // 返回字节数组副本，避免调用方改写内部敏感数据。
        return cipherText.clone();
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // lookupHash。
    public byte[] lookupHash() {
        // 返回字节数组副本，避免调用方改写内部敏感数据。
        return lookupHash.clone();
    }
}
