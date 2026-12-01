// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入显式表达可能不存在的结果。
import java.util.Optional;

// 定义字典持久化访问契约，将业务规则与具体 JDBC 实现分离。
public interface DictionaryRepository {

    // 按类型编码读取启用字典类型和启用条目。
    Optional<DictionaryDefinition> findEnabledByTypeCode(String typeCode);
}
