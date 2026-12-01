// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入显式表达可能不存在的结果。
import java.util.Optional;

// 定义商品持久化访问契约，将业务规则与具体 JDBC 实现分离。
public interface ProductWriteRepository {

    // 通过 FOR UPDATE 锁定目标记录，供同一事务内的规则与版本校验使用。
    Optional<ProductRecord> findForUpdate(long id);

    // 检查商品编号唯一性，并排除本次正在操作的 ID。
    boolean existsProductNo(String productNo, long excludedId);

    // 检查引用的类目尚未删除。
    boolean categoryExists(long categoryId);

    // 检查引用的品牌尚未删除。
    boolean brandExists(long brandId);

    // 把商品字段绑定到 INSERT 语句，创建初始版本的数据库记录。
    void insert(
            // 记录标识。
            long id,
            // 商品编号。
            String productNo,
            // 类目 ID。
            long categoryId,
            // 品牌 ID。
            Long brandId,
            // 商品标题。
            String title,
            // 商品副标题。
            String subtitle,
            // 商品卖点。
            String sellingPoints,
            // 商品详情存储文本。
            String detailHtml,
            // 售后服务说明。
            String servicePolicy,
            // 命令中的操作者 ID。
            long actorUserId);

    // 在目标 ID 和期望版本都匹配时更新商品字段，并用影响行数反馈并发冲突。
    boolean update(
            // 记录标识。
            long id,
            // 类目 ID。
            long categoryId,
            // 品牌 ID。
            Long brandId,
            // 商品标题。
            String title,
            // 商品副标题。
            String subtitle,
            // 商品卖点。
            String sellingPoints,
            // 商品详情存储文本。
            String detailHtml,
            // 售后服务说明。
            String servicePolicy,
            // 调用方持有的记录版本。
            long expectedVersion,
            // 命令中的操作者 ID。
            long actorUserId);

    // 处理商品的 bumpVersion 操作。
    boolean bumpVersion(long id, long expectedVersion, long actorUserId);

    // 定义商品数据库记录。
    record ProductRecord(
            // 记录标识。
            long id,
            // 商品编号。
            String productNo,
            // 类目 ID。
            long categoryId,
            // 品牌 ID。
            Long brandId,
            // 商品标题。
            String title,
            // 商品副标题。
            String subtitle,
            // 商品卖点。
            String sellingPoints,
            // 商品详情存储文本。
            String detailHtml,
            // 售后服务说明。
            String servicePolicy,
            // 状态。
            String status,
            // 记录版本。
            long version) {
    }
}
