// 本文件属于交易模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.trade.infrastructure;

// 引入 AfterSaleRecord，用于售后主信息退款金额商品附件与操作事件的聚合记录。
import com.example.smartmall.trade.domain.AfterSaleRecord;
// 引入 AfterSaleEventRecord，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.AfterSaleRecord.AfterSaleEventRecord;
// 引入 AfterSaleItemRecord，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.AfterSaleRecord.AfterSaleItemRecord;
// 引入 AfterSaleRepository，用于定义售后单商品附件事件读写、售后数量占用与退货补库的数据访问契约。
import com.example.smartmall.trade.domain.AfterSaleRepository;
// 引入 AfterSaleStatus，用于列出售后状态并解析外部传入的状态编码。
import com.example.smartmall.trade.domain.AfterSaleStatus;
// 引入 AfterSaleType，用于区分仅退款和退货退款两种售后处理类型。
import com.example.smartmall.trade.domain.AfterSaleType;
// 引入 OrderStatus，用于列出订单状态并将外部状态文本规范化，ALL 表示不筛选状态。
import com.example.smartmall.trade.domain.OrderStatus;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 ResultSet 读取数据库列或转换数据库时间。
import java.sql.ResultSet;
// 使用 SQLException 读取数据库列或转换数据库时间。
import java.sql.SQLException;
// 使用 Timestamp 读取数据库列或转换数据库时间。
import java.sql.Timestamp;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 引入 ArrayList，用于按顺序收集测试请求或业务明细的列表。
import java.util.ArrayList;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Map 保存集合可选结果或处理编码。
import java.util.Map;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 JdbcTemplate 执行参数化 SQL 或映射查询结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Repository;

// 注册数据库访问适配器，便于注入及异常转换。
@Repository
// 通过 JDBC 参数化 SQL 实现售后单商品附件事件读写、售后数量占用与退货补库。
public class JdbcAfterSaleRepository implements AfterSaleRepository {

    // 保存JDBC 参数化查询与写入入口依赖或数据，供本类方法复用。
    private final JdbcTemplate jdbcTemplate;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public JdbcAfterSaleRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造注入的JDBC 参数化查询与写入入口，供后续业务步骤复用。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 检查账号当前是否具有提交本人售后申请的权限。
    public boolean canCreateOwnAfterSale(long actorId) {
        // 执行下方实时数据库授权查询，仅明确返回真时允许该业务操作。
        // SQL 查询：用户表、用户角色关联表、角色表、角色权限关联表、权限表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id = u.id
                  JOIN sys_role r ON r.id = ur.role_id AND r.status = 'ACTIVE' AND r.role_code = 'CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id = r.id
                  JOIN sys_permission p ON p.id = rp.permission_id AND p.permission_code = 'after-sale:create-own'
                  WHERE u.id = ? AND u.status = 'ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 检查账号当前是否具有读取本人订单的权限。
    public boolean canReadOwnOrder(long actorId) {
        // 执行下方实时数据库授权查询，仅明确返回真时允许该业务操作。
        // SQL 查询：用户表、用户角色关联表、角色表、角色权限关联表、权限表；问号参数由调用处按顺序绑定。
        // 根据数据库中仍有效的账号角色和权限判断当前授权。
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id = u.id
                  JOIN sys_role r ON r.id = ur.role_id AND r.status = 'ACTIVE' AND r.role_code = 'CUSTOMER'
                  JOIN sys_role_permission rp ON rp.role_id = r.id
                  JOIN sys_permission p ON p.id = rp.permission_id AND p.permission_code = 'order:read-own'
                  WHERE u.id = ? AND u.status = 'ACTIVE' AND u.deleted_at IS NULL)
                """, Boolean.class, actorId));
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 读取指定编号的售后单并装配关联数据。
    public Optional<AfterSaleRecord> findById(long afterSaleId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        List<AfterSaleRecord> results = jdbcTemplate.query(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT * FROM mall_after_sale WHERE id = ?",
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (rs, rowNum) -> mapRow(rs),
                // 在当前参数位置传入售后单编号。
                afterSaleId);
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (results.isEmpty()) {
            // 没有找到符合条件的业务记录，返回空的 Optional 让上层决定缺省值或资源错误。
            return Optional.empty();
        }
        // 返回构造当前测试声明的值或参数组合所得结果。
        return Optional.of(populateRelations(results.getFirst()));
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按编号读取当前用户拥有的业务记录。
    public Optional<AfterSaleRecord> findOwnedById(long userId, long afterSaleId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        List<AfterSaleRecord> results = jdbcTemplate.query(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT * FROM mall_after_sale WHERE id = ? AND user_id = ?",
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (rs, rowNum) -> mapRow(rs),
                // 按调用顺序传入售后单编号、用户编号。
                afterSaleId, userId);
        // 当当前集合或可选结果为空的判断时处理此分支。
        if (results.isEmpty()) {
            // 没有找到符合条件的业务记录，返回空的 Optional 让上层决定缺省值或资源错误。
            return Optional.empty();
        }
        // 返回构造当前测试声明的值或参数组合所得结果。
        return Optional.of(populateRelations(results.getFirst()));
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 读取订单关联的售后单。
    public List<AfterSaleRecord> findByOrderId(long orderId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        List<AfterSaleRecord> results = jdbcTemplate.query(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT * FROM mall_after_sale WHERE order_id = ? ORDER BY id DESC",
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (rs, rowNum) -> mapRow(rs),
                // 在当前参数位置传入订单编号。
                orderId);
        // 初始化装配明细附件和事件后的售后单集合，用于按顺序收集本次数据。
        List<AfterSaleRecord> full = new ArrayList<>(results.size());
        // 逐项处理查询结果集合，每次取出一个售后单数据。
        for (AfterSaleRecord record : results) {
            // 向装配明细附件和事件后的售后单集合收集为售后主记录补齐商品明细附件和状态事件所得结果。
            full.add(populateRelations(record));
        }
        // 返回装配明细附件和事件后的售后单集合。
        return full;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 分页读取当前用户自己的售后单。
    public List<AfterSaleRecord> findOwnedList(long userId, int page, int size) {
        // 准备分页查询跳过的记录数：取当前数值与允许下限的较大者以避免负页码或零条数。
        int offset = Math.max(0, page) * Math.max(1, size);
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        List<AfterSaleRecord> results = jdbcTemplate.query(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT * FROM mall_after_sale WHERE user_id = ? ORDER BY id DESC LIMIT ? OFFSET ?",
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (rs, rowNum) -> mapRow(rs),
                // 按调用顺序传入用户编号、每页条数、分页查询跳过的记录数。
                userId, size, offset);
        // 初始化装配明细附件和事件后的售后单集合，用于按顺序收集本次数据。
        List<AfterSaleRecord> full = new ArrayList<>(results.size());
        // 逐项处理查询结果集合，每次取出一个售后单数据。
        for (AfterSaleRecord record : results) {
            // 向装配明细附件和事件后的售后单集合收集为售后主记录补齐商品明细附件和状态事件所得结果。
            full.add(populateRelations(record));
        }
        // 返回装配明细附件和事件后的售后单集合。
        return full;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按状态分页查询管理端售后单。
    public List<AfterSaleRecord> findAdminList(AfterSaleStatus status, int page, int size) {
        // 准备分页查询跳过的记录数：取当前数值与允许下限的较大者以避免负页码或零条数。
        int offset = Math.max(0, page) * Math.max(1, size);
        // 准备参数化 SQL 语句：当前状态等于空值。
        String sql = status == null
                // 按当前表达式继续组合固定文本“SELECT * FROM mall_after_sale ORDER BY id DESC LIMIT ? OFFSET ?”。
                ? "SELECT * FROM mall_after_sale ORDER BY id DESC LIMIT ? OFFSET ?"
                // 按当前表达式继续组合固定文本“SELECT * FROM mall_after_sale WHERE status = ? ORDER BY id DESC LIMIT ? OFFSET ?”。
                : "SELECT * FROM mall_after_sale WHERE status = ? ORDER BY id DESC LIMIT ? OFFSET ?";
        // 准备查询结果集合：当前状态等于空值。
        List<AfterSaleRecord> results = status == null
                // 按当前表达式继续组合执行参数化查询并将每行映射为领域对象所得结果。
                ? jdbcTemplate.query(sql, (rs, rowNum) -> mapRow(rs), size, offset)
                // 按当前表达式继续组合执行参数化查询并将每行映射为领域对象所得结果。
                : jdbcTemplate.query(sql, (rs, rowNum) -> mapRow(rs), status.name(), size, offset);
        // 初始化装配明细附件和事件后的售后单集合，用于按顺序收集本次数据。
        List<AfterSaleRecord> full = new ArrayList<>(results.size());
        // 逐项处理查询结果集合，每次取出一个售后单数据。
        for (AfterSaleRecord record : results) {
            // 向装配明细附件和事件后的售后单集合收集为售后主记录补齐商品明细附件和状态事件所得结果。
            full.add(populateRelations(record));
        }
        // 返回装配明细附件和事件后的售后单集合。
        return full;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 统计管理端售后筛选结果总数。
    public long countAdminList(AfterSaleStatus status) {
        // 准备参数化 SQL 语句：当前状态等于空值。
        String sql = status == null
                // 按当前表达式继续组合固定文本“SELECT COUNT(*) FROM mall_after_sale”。
                ? "SELECT COUNT(*) FROM mall_after_sale"
                // 按当前表达式继续组合固定文本“SELECT COUNT(*) FROM mall_after_sale WHERE status = ?”。
                : "SELECT COUNT(*) FROM mall_after_sale WHERE status = ?";
        // 准备统计得到的记录数：当前状态等于空值。
        Long count = status == null
                // 按当前表达式继续组合参数化 SQL 返回的单值查询结果。
                ? jdbcTemplate.queryForObject(sql, Long.class)
                // 按当前表达式继续组合参数化 SQL 返回的单值查询结果。
                : jdbcTemplate.queryForObject(sql, Long.class, status.name());
        // 数据库计数为空时按零处理，否则使用实际统计总数。
        return count == null ? 0 : count;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 读取订单明细及已申请售后数量。
    public List<OrderItemDetail> findOrderItems(long orderId) {
        // 执行参数化数据库操作，并将记录或影响行数转换为方法约定的结果。
        // SQL 查询：订单商品明细表；问号参数由调用处按顺序绑定。
        // 按声明的时间编号或仓库规格顺序保持结果与加锁次序稳定。
        return jdbcTemplate.query("""
                SELECT id, order_id, product_id, sku_id, title_snapshot, unit_price, quantity, after_sale_qty, line_amount
                FROM mall_order_item
                WHERE order_id = ?
                ORDER BY id ASC
                """,
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (rs, rowNum) -> new OrderItemDetail(
                        // 读取数据库 id 列的记录编号并填入当前业务对象。
                        rs.getLong("id"),
                        // 读取数据库 order_id 列的订单编号并填入当前业务对象。
                        rs.getLong("order_id"),
                        // 读取数据库 product_id 列的商品编号并填入当前业务对象。
                        rs.getLong("product_id"),
                        // 读取数据库 sku_id 列的规格商品编号并填入当前业务对象。
                        rs.getLong("sku_id"),
                        // 读取数据库 title_snapshot 列的下单时商品标题快照并填入当前业务对象。
                        rs.getString("title_snapshot"),
                        // 读取数据库 unit_price 列的下单单价并填入当前业务对象。
                        rs.getBigDecimal("unit_price"),
                        // 读取数据库 quantity 列的本行商品数量并填入当前业务对象。
                        rs.getInt("quantity"),
                        // 读取数据库 after_sale_qty 列的变更后的saleQty并填入当前业务对象。
                        rs.getInt("after_sale_qty"),
                        // 读取数据库 line_amount 列的明细金额并填入当前业务对象。
                        rs.getBigDecimal("line_amount")
                ),
                // 在当前参数位置传入订单编号。
                orderId);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 创建售后单主记录。
    public void insertAfterSale(
            // 声明记录编号。
            long id,
            // 声明售后业务号。
            String afterSaleNo,
            // 声明订单编号。
            long orderId,
            // 声明用户编号。
            long userId,
            // 声明售后处理类型。
            AfterSaleType type,
            // 声明当前状态。
            AfterSaleStatus status,
            // 声明本次操作原因。
            String reason,
            // 声明业务补充说明。
            String description,
            // 声明申请退款金额。
            BigDecimal requestedAmount,
            // 声明数据版本号。
            int version) {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：售后主表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_after_sale
                  (id, after_sale_no, order_id, user_id, type, status, reason, description, requested_amount, version)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                // 按调用顺序传入记录编号、售后业务号、订单编号、用户编号、售后处理类型中的名称的文本值、当前状态中的名称的文本值、本次操作原因、业务补充说明、申请退款金额、数据版本号。
                id, afterSaleNo, orderId, userId, type.name(), status.name(), reason, description, requestedAmount, version);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 保存本次售后涉及的订单明细数量与金额。
    public void insertItem(long afterSaleId, long orderItemId, int quantity, BigDecimal amount) {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：售后商品明细表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_after_sale_item
                  (after_sale_id, order_item_id, quantity, amount)
                VALUES (?, ?, ?, ?)
                """,
                // 按调用顺序传入售后单编号、订单明细编号、本行商品数量、金额。
                afterSaleId, orderItemId, quantity, amount);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 保存售后附件关联及显示顺序。
    public void insertAttachment(long id, long afterSaleId, long fileId, int sortOrder) {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：售后附件关联表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_after_sale_attachment
                  (id, after_sale_id, file_id, sort_order)
                VALUES (?, ?, ?, ?)
                """,
                // 按调用顺序传入记录编号、售后单编号、附件文件编号、附件排序序号。
                id, afterSaleId, fileId, sortOrder);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 保存售后状态变更事件。
    public void insertEvent(
            // 声明记录编号。
            long id,
            // 声明售后单编号。
            long afterSaleId,
            // 声明迁移前状态。
            AfterSaleStatus fromStatus,
            // 声明迁移后状态。
            AfterSaleStatus toStatus,
            // 声明操作账号编号。
            Long actorUserId,
            // 声明操作记录说明。
            String note,
            // 声明本次操作的链路追踪编号。
            String traceId) {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：售后事件表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_after_sale_event
                  (id, after_sale_id, from_status, to_status, actor_user_id, note, trace_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                // 在当前参数位置传入记录编号。
                id,
                // 在当前参数位置传入售后单编号。
                afterSaleId,
                // 首次售后事件没有迁移前状态，其余事件保存前一状态编码。
                fromStatus == null ? null : fromStatus.name(),
                // 在当前参数位置传入迁移后状态中的名称的文本值。
                toStatus.name(),
                // 在当前参数位置传入操作账号编号。
                actorUserId,
                // 在当前参数位置传入操作记录说明。
                note,
                // 在当前参数位置传入本次操作的链路追踪编号。
                traceId);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 累加订单明细已申请售后的数量。
    public void updateOrderItemAfterSaleQty(long orderItemId, int additionalQty) {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 更新：订单商品明细表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                UPDATE mall_order_item
                SET after_sale_qty = after_sale_qty + ?
                WHERE id = ?
                """,
                // 按调用顺序传入本次新增的售后占用数量、订单明细编号。
                additionalQty, orderItemId);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 审核拒绝后释放订单明细占用的售后数量。
    public void revertOrderItemAfterSaleQty(long orderItemId, int quantityToRevert) {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 更新：订单商品明细表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                UPDATE mall_order_item
                SET after_sale_qty = GREATEST(0, CAST(after_sale_qty AS SIGNED) - ?)
                WHERE id = ?
                """,
                // 按调用顺序传入审核拒绝后应释放的售后数量、订单明细编号。
                quantityToRevert, orderItemId);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 更新售后关联订单的状态。
    public void updateOrderStatus(long orderId, OrderStatus status) {
        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 更新：订单主表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                UPDATE mall_order
                SET status = ?
                WHERE id = ?
                """,
                // 按调用顺序传入当前状态中的名称的文本值、订单编号。
                status.name(), orderId);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按预期版本保存售后审核状态金额及审核人。
    public boolean updateReview(
            // 声明售后单编号。
            long afterSaleId,
            // 声明当前状态。
            AfterSaleStatus status,
            // 声明审核同意退款金额。
            BigDecimal approvedAmount,
            // 声明审核人员编号。
            long reviewerId,
            // 声明售后审核说明。
            String resultText,
            // 声明调用方期望的数据版本号。
            int expectedVersion) {
        // 执行下方参数化更新并保存实际影响行数，后续据此判断条件更新是否命中。
        // SQL 更新：售后主表；问号参数由调用处按顺序绑定。
        // 用预期版本条件拒绝过期并发写入。
        int updated = jdbcTemplate.update("""
                UPDATE mall_after_sale
                SET status = ?, approved_amount = ?, reviewed_by = ?, reviewed_at = CURRENT_TIMESTAMP(3),
                    result_text = ?, version = version + 1
                WHERE id = ? AND version = ?
                """,
                // 按调用顺序传入当前状态中的名称的文本值、审核同意退款金额、审核人员编号、售后审核说明、售后单编号、调用方期望的数据版本号。
                status.name(), approvedAmount, reviewerId, resultText, afterSaleId, expectedVersion);
        // 仅在 SQL 影响行数满足要求时返回成功，未命中通常表示状态或版本冲突。
        return updated > 0;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按预期版本推进售后单状态。
    public boolean updateStatus(long afterSaleId, AfterSaleStatus status, int expectedVersion) {
        // 执行下方参数化更新并保存实际影响行数，后续据此判断条件更新是否命中。
        // SQL 更新：售后主表；问号参数由调用处按顺序绑定。
        // 用预期版本条件拒绝过期并发写入。
        int updated = jdbcTemplate.update("""
                UPDATE mall_after_sale
                SET status = ?, version = version + 1
                WHERE id = ? AND version = ?
                """,
                // 按调用顺序传入当前状态中的名称的文本值、售后单编号、调用方期望的数据版本号。
                status.name(), afterSaleId, expectedVersion);
        // 仅在 SQL 影响行数满足要求时返回成功，未命中通常表示状态或版本冲突。
        return updated > 0;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 将收到的退货补入仓库现存量并记录退货入库流水。
    public void replenishInventory(
            // 声明库存流水编号。
            long logId,
            // 声明仓库编号。
            long warehouseId,
            // 声明规格商品编号。
            long skuId,
            // 声明本行商品数量。
            int quantity,
            // 声明售后单编号。
            long afterSaleId,
            // 声明订单明细编号。
            long orderItemId,
            // 声明订单编号。
            long orderId,
            // 声明操作账号编号。
            long actorId,
            // 声明售后业务号。
            String afterSaleNo,
            // 声明本次操作的链路追踪编号。
            String traceId) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        // SQL 查询：库存余额表；问号参数由调用处按顺序绑定。
        // 对命中记录加行锁，在事务结束前协调并发写入。
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT id, on_hand_qty, reserved_qty
                FROM mall_inventory
                WHERE warehouse_id = ? AND sku_id = ?
                FOR UPDATE
                """, warehouseId, skuId);

        // 准备变更前现存量：0 这一固定数值。
        int beforeOnHand = 0;
        // 准备变更前预占量：0 这一固定数值。
        int beforeReserved = 0;
        // 当不满足“当前集合或可选结果为空的判断”时处理此分支。
        if (!rows.isEmpty()) {
            // 准备当前数据库记录：查询结果的第一条匹配记录。
            Map<String, Object> row = rows.getFirst();
            // 准备已有库存余额编号：从当前数据库记录按当前明细或编号读取的值的数值转换结果。
            long invId = ((Number) row.get("id")).longValue();
            // 准备变更前现存量：从当前数据库记录按当前明细或编号读取的值的数值转换结果。
            beforeOnHand = ((Number) row.get("on_hand_qty")).intValue();
            // 准备变更前预占量：从当前数据库记录按当前明细或编号读取的值的数值转换结果。
            beforeReserved = ((Number) row.get("reserved_qty")).intValue();

            // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
            // SQL 更新：库存余额表；问号参数由调用处按顺序绑定。
            jdbcTemplate.update("""
                    UPDATE mall_inventory
                    SET on_hand_qty = on_hand_qty + ?, version = version + 1
                    WHERE id = ?
                    """, quantity, invId);
        // 前一条件未满足时处理对应的另一种业务情况。
        } else {
            // 该实现以流水编号加固定偏移生成退货首次入库所需的新库存余额编号。
            long newInvId = logId + 1000;
            // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
            // SQL 写入：库存余额表；问号参数由调用处按顺序绑定。
            jdbcTemplate.update("""
                    INSERT INTO mall_inventory
                      (id, warehouse_id, sku_id, on_hand_qty, reserved_qty, version)
                    VALUES (?, ?, ?, ?, 0, 0)
                    """, newInvId, warehouseId, skuId, quantity);
        }

        // 准备调整后现存量：变更前现存量加本行商品数量。
        int afterOnHand = beforeOnHand + quantity;
        // 用售后单和订单明细组成退货入库幂等键，关联本次补库流水。
        String idempotencyKey = "RETURN_IN:" + afterSaleId + ":" + orderItemId;
        // 准备本次操作原因：固定文本“After-sale return receipt: ”加售后业务号。
        String reason = "After-sale return receipt: " + afterSaleNo;

        // 按声明的 SQL 与绑定参数访问数据库，结果按此处映射器转换。
        // SQL 写入：库存变更流水表；问号参数由调用处按顺序绑定。
        jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, order_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id)
                VALUES (?, ?, ?, ?, 'RETURN_IN', ?, ?, 0, ?, ?, ?, ?, ?, ?, ?)
                """,
                // 按调用顺序传入库存流水编号、仓库编号、规格商品编号、订单编号、防止重复处理的幂等键。
                logId, warehouseId, skuId, orderId, idempotencyKey,
                // 按调用顺序传入本行商品数量、变更前现存量、调整后现存量、变更前预占量、变更前预占量。
                quantity, beforeOnHand, afterOnHand, beforeReserved, beforeReserved,
                // 按调用顺序传入本次操作原因、操作账号编号、本次操作的链路追踪编号。
                reason, actorId, traceId);
    }

    // 将数据库售后主记录转换为领域对象。
    private AfterSaleRecord mapRow(ResultSet rs) throws SQLException {
        // 读取数据库 id 列的记录编号并填入当前业务对象。
        long id = rs.getLong("id");
        // 读取数据库 after_sale_no 列的售后业务号并填入当前业务对象。
        String afterSaleNo = rs.getString("after_sale_no");
        // 读取数据库 order_id 列的订单编号并填入当前业务对象。
        long orderId = rs.getLong("order_id");
        // 读取数据库 user_id 列的用户编号并填入当前业务对象。
        long userId = rs.getLong("user_id");
        // 读取把已规范化的状态文本或数值转换为对应业务类型所得结果并填入当前业务对象。
        AfterSaleType type = AfterSaleType.valueOf(rs.getString("type"));
        // 读取把已规范化的状态文本或数值转换为对应业务类型所得结果并填入当前业务对象。
        AfterSaleStatus status = AfterSaleStatus.valueOf(rs.getString("status"));
        // 读取数据库 reason 列的本次操作原因并填入当前业务对象。
        String reason = rs.getString("reason");
        // 读取数据库 description 列的业务补充说明并填入当前业务对象。
        String description = rs.getString("description");
        // 读取数据库 requested_amount 列的申请退款金额并填入当前业务对象。
        BigDecimal requestedAmount = rs.getBigDecimal("requested_amount");
        // 读取数据库 approved_amount 列的审核同意退款金额并填入当前业务对象。
        BigDecimal approvedAmount = rs.getBigDecimal("approved_amount");
        // 读取数据库 reviewed_by 列的售后审核人员编号并填入当前业务对象。
        long reviewedByLong = rs.getLong("reviewed_by");
        // 检查上一次 JDBC 数值读取是否为 SQL NULL，避免将空编号误当成零。
        Long reviewedBy = rs.wasNull() ? null : reviewedByLong;
        // 读取数据库 reviewed_at 列转换后的业务时间并填入当前业务对象。
        Timestamp reviewedAtTs = rs.getTimestamp("reviewed_at");
        // 准备售后审核时间：按“JDBC 读取的审核时间戳等于空值”选择空值或由JDBC 读取的审核时间戳组成的当前调用数据。
        Instant reviewedAt = reviewedAtTs == null ? null : reviewedAtTs.toInstant();
        // 读取数据库 result_text 列的售后审核说明并填入当前业务对象。
        String resultText = rs.getString("result_text");
        // 读取数据库 version 列的数据版本号并填入当前业务对象。
        int version = rs.getInt("version");
        // 读取数据库 created_at 列转换后的业务时间并填入当前业务对象。
        Instant createdAt = rs.getTimestamp("created_at").toInstant();
        // 读取数据库 updated_at 列转换后的业务时间并填入当前业务对象。
        Instant updatedAt = rs.getTimestamp("updated_at").toInstant();

        // 组装并返回售后主信息退款金额商品附件与操作事件的聚合记录。
        return new AfterSaleRecord(
                // 在当前参数位置传入记录编号。
                id,
                // 在当前参数位置传入售后业务号。
                afterSaleNo,
                // 在当前参数位置传入订单编号。
                orderId,
                // 在当前参数位置传入用户编号。
                userId,
                // 在当前参数位置传入售后处理类型。
                type,
                // 在当前参数位置传入当前状态。
                status,
                // 在当前参数位置传入本次操作原因。
                reason,
                // 在当前参数位置传入业务补充说明。
                description,
                // 在当前参数位置传入申请退款金额。
                requestedAmount,
                // 在当前参数位置传入审核同意退款金额。
                approvedAmount,
                // 在当前参数位置传入售后审核人员编号。
                reviewedBy,
                // 在当前参数位置传入售后审核时间。
                reviewedAt,
                // 在当前参数位置传入售后审核说明。
                resultText,
                // 在当前参数位置传入数据版本号。
                version,
                // 在当前参数位置传入记录创建时间。
                createdAt,
                // 在当前参数位置传入最近更新时间。
                updatedAt,
                // 为此样本传入空明细附件或事件列表，保持该测试关注的业务边界。
                List.of(),
                // 为此样本传入空明细附件或事件列表，保持该测试关注的业务边界。
                List.of(),
                // 为此样本传入空明细附件或事件列表，保持该测试关注的业务边界。
                List.of()
        );
    }

    // 为售后主记录补齐商品明细附件和状态事件。
    private AfterSaleRecord populateRelations(AfterSaleRecord record) {
        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        List<AfterSaleItemRecord> items = jdbcTemplate.query(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT * FROM mall_after_sale_item WHERE after_sale_id = ?",
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (rs, rowNum) -> new AfterSaleItemRecord(
                        // 读取数据库 after_sale_id 列的售后单编号并填入当前业务对象。
                        rs.getLong("after_sale_id"),
                        // 读取数据库 order_item_id 列的订单明细编号并填入当前业务对象。
                        rs.getLong("order_item_id"),
                        // 读取数据库 quantity 列的本行商品数量并填入当前业务对象。
                        rs.getInt("quantity"),
                        // 读取数据库 amount 列的金额并填入当前业务对象。
                        rs.getBigDecimal("amount")
                ),
                // 在当前参数位置传入售后单数据中的记录编号。
                record.id());

        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        List<Long> attachments = jdbcTemplate.query(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT file_id FROM mall_after_sale_attachment WHERE after_sale_id = ? ORDER BY sort_order ASC",
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (rs, rowNum) -> rs.getLong("file_id"),
                // 在当前参数位置传入售后单数据中的记录编号。
                record.id());

        // 执行下方参数化 SQL，并由逐行映射回调组装当前业务结果列表。
        List<AfterSaleEventRecord> events = jdbcTemplate.query(
                // 提供参数化 SQL 的当前语句片段，外部值通过绑定参数传入。
                "SELECT * FROM mall_after_sale_event WHERE after_sale_id = ? ORDER BY created_at ASC, id ASC",
                // 声明逐行读取或批量写入回调，把当前行字段映射到业务对象或 SQL 参数。
                (rs, rowNum) -> {
                    // 读取数据库 from_status 列的迁移前状态并填入当前业务对象。
                    String fromStatusStr = rs.getString("from_status");
                    // 准备迁移前状态：按“数据库保存的迁移前状态文本等于空值”选择空值或把已规范化的状态文本或数值转换为对应业务类型所得结果。
                    AfterSaleStatus fromStatus = fromStatusStr == null ? null : AfterSaleStatus.valueOf(fromStatusStr);
                    // 读取把已规范化的状态文本或数值转换为对应业务类型所得结果并填入当前业务对象。
                    AfterSaleStatus toStatus = AfterSaleStatus.valueOf(rs.getString("to_status"));
                    // 读取数据库 actor_user_id 列的操作账号编号并填入当前业务对象。
                    long actorIdLong = rs.getLong("actor_user_id");
                    // 检查上一次 JDBC 数值读取是否为 SQL NULL，避免将空编号误当成零。
                    Long actorUserId = rs.wasNull() ? null : actorIdLong;
                    // 组装并返回售后状态变迁和操作者说明时间。
                    return new AfterSaleEventRecord(
                            // 读取数据库 id 列的记录编号并填入当前业务对象。
                            rs.getLong("id"),
                            // 读取数据库 after_sale_id 列的售后单编号并填入当前业务对象。
                            rs.getLong("after_sale_id"),
                            // 在当前参数位置传入迁移前状态。
                            fromStatus,
                            // 在当前参数位置传入迁移后状态。
                            toStatus,
                            // 在当前参数位置传入操作账号编号。
                            actorUserId,
                            // 读取数据库 note 列的操作记录说明并填入当前业务对象。
                            rs.getString("note"),
                            // 读取数据库 trace_id 列的本次操作的链路追踪编号并填入当前业务对象。
                            rs.getString("trace_id"),
                            // 在此参数位置读取数据库 created_at 列转换后的业务时间。
                            rs.getTimestamp("created_at").toInstant()
                    );
                },
                // 在当前参数位置传入售后单数据中的记录编号。
                record.id());

        // 组装并返回售后主信息退款金额商品附件与操作事件的聚合记录。
        return new AfterSaleRecord(
                // 在当前参数位置传入售后单数据中的记录编号。
                record.id(),
                // 在当前参数位置传入售后单数据中的售后业务号。
                record.afterSaleNo(),
                // 在当前参数位置传入售后单数据中的订单编号。
                record.orderId(),
                // 在当前参数位置传入售后单数据中的用户编号。
                record.userId(),
                // 在当前参数位置传入售后单数据中的售后处理类型。
                record.type(),
                // 在当前参数位置传入售后单数据中的当前状态。
                record.status(),
                // 在当前参数位置传入售后单数据中的本次操作原因。
                record.reason(),
                // 在当前参数位置传入售后单数据中的业务补充说明。
                record.description(),
                // 在当前参数位置传入售后单数据中的申请退款金额。
                record.requestedAmount(),
                // 在当前参数位置传入售后单数据中的审核同意退款金额。
                record.approvedAmount(),
                // 在当前参数位置传入售后单数据中的售后审核人员编号。
                record.reviewedBy(),
                // 在当前参数位置传入售后单数据中的售后审核时间。
                record.reviewedAt(),
                // 在当前参数位置传入售后单数据中的售后审核说明。
                record.resultText(),
                // 在当前参数位置传入售后单数据中的数据版本号。
                record.version(),
                // 在当前参数位置传入售后单数据中的记录创建时间。
                record.createdAt(),
                // 在当前参数位置传入售后单数据中的最近更新时间。
                record.updatedAt(),
                // 在当前参数位置传入商品明细集合。
                items,
                // 在当前参数位置传入售后附件文件编号集合。
                attachments,
                // 在当前参数位置传入事件明细集合。
                events
        );
    }
}
