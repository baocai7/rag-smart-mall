// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入有序列表。
import java.util.List;
// 引入显式表达可能不存在的结果。
import java.util.Optional;

// 定义品牌持久化访问契约，将业务规则与具体 JDBC 实现分离。
public interface BrandRepository {

    // 读取启用且未删除品牌的名称，按显示顺序返回。
    List<String> findPublicNames();

    // 读取管理端需要的完整目录记录，保留启停与版本等管理信息。
    List<ManagedBrand> findAllManaged();

    // 通过 FOR UPDATE 锁定目标记录，供同一事务内的规则与版本校验使用。
    Optional<BrandRecord> findForUpdate(long id);

    // 按 ID 回查未删除的目录记录。
    Optional<ManagedBrand> findManagedById(long id);

    // 检查业务编码是否与其他有效记录重复。
    boolean existsCode(String code, long excludedId);

    // 把品牌字段绑定到 INSERT 语句，创建初始版本的数据库记录。
    void insert(long id, String code, String name, String description, int sortOrder);

    // 在目标 ID 和期望版本都匹配时更新品牌字段，并用影响行数反馈并发冲突。
    boolean update(long id, String name, String description, int sortOrder, long expectedVersion);

    // 在检查当前权限、状态约束与期望版本后更新品牌的启停状态。
    boolean updateStatus(long id, String status, long expectedVersion);

    // 在 ID 与版本匹配时写入软删除时间并提升品牌版本。
    boolean softDelete(long id, long expectedVersion);

    // 检查品牌下是否仍有上架商品，防止禁用后产生不可用引用。
    boolean hasOnSaleProduct(long brandId);

    // 检查是否仍有未删除的商品引用此品牌。
    boolean hasProductReference(long brandId);
}
