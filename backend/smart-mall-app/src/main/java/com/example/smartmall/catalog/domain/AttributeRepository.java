// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入有序列表。
import java.util.List;
// 引入显式表达可能不存在的结果。
import java.util.Optional;

// 定义属性持久化访问契约，将业务规则与具体 JDBC 实现分离。
public interface AttributeRepository {

    // 读取管理端需要的完整目录记录，保留启停与版本等管理信息。
    List<ManagedAttribute> findAllManaged();

    // 按 ID 回查未删除的目录记录。
    Optional<ManagedAttribute> findManagedById(long id);

    // 检查业务编码是否与其他有效记录重复。
    boolean existsCode(String code);

    // 把属性字段绑定到 INSERT 语句，创建初始版本的数据库记录。
    void insert(long id, String code, String name, String valueType, String unit, String optionJson);
}
