// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入有序列表。
import java.util.List;
// 引入显式表达可能不存在的结果。
import java.util.Optional;

// 定义类目持久化访问契约，将业务规则与具体 JDBC 实现分离。
public interface CategoryRepository {

    // 读取启用类目定义，用于公开类目树或可索引视图的祖先链校验。
    List<CategoryDefinition> findEnabled();

    // 读取管理端需要的完整目录记录，保留启停与版本等管理信息。
    List<ManagedCategory> findAllManaged();

    // 通过 FOR UPDATE 锁定目标记录，供同一事务内的规则与版本校验使用。
    Optional<CategoryRecord> findForUpdate(long id);

    // 按 ID 回查未删除的目录记录。
    Optional<ManagedCategory> findManagedById(long id);

    // 检查业务编码是否与其他有效记录重复。
    boolean existsCode(String code, long excludedId);

    // 把类目字段绑定到 INSERT 语句，创建初始版本的数据库记录。
    void insert(long id, Long parentId, String code, String name, int level, String path, int sortOrder);

    // 在目标 ID 和期望版本都匹配时更新类目字段，并用影响行数反馈并发冲突。
    boolean update(long id, Long parentId, String name, int level, String path,
            // 显示排序值。
            int sortOrder, long expectedVersion);

    // 在检查当前权限、状态约束与期望版本后更新类目的启停状态。
    boolean updateStatus(long id, String status, long expectedVersion);

    // 在 ID 与版本匹配时写入软删除时间并提升类目版本。
    boolean softDelete(long id, long expectedVersion);

    // 检查是否仍有未删除的直接子类目，阻止删除父类目。
    boolean hasActiveChild(long parentId);

    // 检查是否仍有未删除的商品引用此类目。
    boolean hasActiveProduct(long categoryId);

    // 按祖先路径前缀读取并锁定后代类目，支持整棵子树移动。
    List<CategoryRecord> findSubtreeForUpdate(String pathPrefix);

    // 写入后代类目的新层级和祖先路径，并提升版本。
    void updateHierarchy(long id, int level, String path);
}
