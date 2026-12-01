// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入显式表达可能不存在的结果。
import java.util.Optional;

// 定义字典缓存的读取、回填与失效契约；数据库仍作为字典事实来源。
public interface DictionaryCache {

    // 按标识读取当前数据，未找到时返回 Optional.empty。
    Optional<DictionaryDefinition> find(String typeCode);

    // 按类型编码写入字典 JSON 缓存，并设置配置中的有效期；失败时仅记录日志。
    void put(DictionaryDefinition dictionary);

    // 清理指定字典类型的缓存键。
    void invalidate(String typeCode);
}
