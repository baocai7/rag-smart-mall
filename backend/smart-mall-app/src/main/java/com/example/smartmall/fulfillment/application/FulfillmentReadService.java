// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 引入 FulfillmentReadRepository，用于定义授权仓库列表、库存余额和库存流水分页查询的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentReadRepository;
// 引入 InventoryBalancePage，用于封装库存余额列表及分页总数。
import com.example.smartmall.fulfillment.domain.InventoryBalancePage;
// 引入 InventoryLedgerPage，用于封装指定库存余额的流水列表及分页总数。
import com.example.smartmall.fulfillment.domain.InventoryLedgerPage;
// 引入 InventorySearchQuery，用于封装库存列表使用的仓库规格关键字与分页条件。
import com.example.smartmall.fulfillment.domain.InventorySearchQuery;
// 引入 WarehouseAccessScope，用于表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
// 引入 WarehouseSummary，用于封装仓库编码名称区域及启用状态。
import com.example.smartmall.fulfillment.domain.WarehouseSummary;
// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Function 传递查询鉴权或错误构造回调。
import java.util.function.Function;
// 使用 DataAccessException 识别数据库故障或唯一键竞争。
import org.springframework.dao.DataAccessException;
// 引入 Service，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Service;
// 使用 TransactionException 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionException;
// 使用 Isolation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Isolation;
// 使用 Propagation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Propagation;
// 使用 Transactional 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Transactional;

// 将业务编排服务交给 Spring 容器管理。
@Service
// 按当前仓库范围查询仓库库存余额和流水，在返回前复验授权。
public class FulfillmentReadService {

    // 准备未传页码时采用的起始页：1 这一固定数值。
    private static final int DEFAULT_PAGE = 1;
    // 准备未传每页条数时的默认值：20 这一固定数值。
    private static final int DEFAULT_SIZE = 20;
    // 准备允许请求的最大页码：10_000 这一固定数值。
    private static final int MAX_PAGE = 10_000;
    // 准备允许请求的最大每页条数：100 这一固定数值。
    private static final int MAX_SIZE = 100;

    // 保存本模块持久化访问接口依赖或数据，供本类方法复用。
    private final FulfillmentReadRepository repository;
    // 保存当前权限与仓库范围复验服务依赖或数据，供本类方法复用。
    private final InventoryManagementAuthorization authorization;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public FulfillmentReadService(
            // 声明本模块持久化访问接口。
            FulfillmentReadRepository repository,
            // 声明当前权限与仓库范围复验服务。
            InventoryManagementAuthorization authorization) {
        // 保存构造注入的本模块持久化访问接口，供后续业务步骤复用。
        this.repository = repository;
        // 保存构造注入的当前权限与仓库范围复验服务，供后续业务步骤复用。
        this.authorization = authorization;
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 通过实时库存管理授权列出当前可访问的仓库。
    public List<WarehouseSummary> listWarehouses() {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 返回按声明方法逐项转换authorizedRead(repository数据。
            return authorizedRead(repository::findWarehouses);
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (TransactionException exception) {
            // 以“从当前登录主体和数据库取得库存管理权限与仓库范围，并提供最终复验中的预设的依赖不可用异常”终止当前流程，保留对应业务错误语义。
            throw InventoryManagementAuthorization.unavailable();
        }
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 解析库存筛选分页参数并按实时仓库范围读取余额列表。
    public InventoryBalancePage listInventory(InventoryListCriteria criteria) {
        // 创建已解析的仓储查询条件：封装库存列表使用的仓库规格关键字与分页条件。
        InventorySearchQuery query = new InventorySearchQuery(
                // 把可选编号转为正整数，未提供时不添加该筛选。
                parseNullableId(criteria.warehouseId(), "warehouseId"),
                // 把可选编号转为正整数，未提供时不添加该筛选。
                parseNullableId(criteria.skuId(), "skuId"),
                // 规范化搜索关键字并限制最大长度。
                normalizeKeyword(criteria.q()),
                // 解析分页整数并校验允许的边界。
                parseBoundedInteger(criteria.page(), "page", DEFAULT_PAGE, MAX_PAGE),
                // 解析分页整数并校验允许的边界。
                parseBoundedInteger(criteria.size(), "size", DEFAULT_SIZE, MAX_SIZE));
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 返回按本操作的实时数据库权限确认当前操作者。
            return authorizedRead(scope -> repository.findInventory(scope, query));
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (TransactionException exception) {
            // 以“从当前登录主体和数据库取得库存管理权限与仓库范围，并提供最终复验中的预设的依赖不可用异常”终止当前流程，保留对应业务错误语义。
            throw InventoryManagementAuthorization.unavailable();
        }
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 校验库存可访问性，按当前仓库范围读取流水并在读取后再次检查。
    public InventoryLedgerPage listInventoryLedger(
            // 按调用顺序传入库存余额编号、接口传入的查询条件。
            String inventoryId, InventoryLedgerCriteria criteria) {
        // 准备解析后的库存编号：把必填编号解析为正整数所得结果。
        long parsedInventoryId = parseRequiredId(inventoryId, "inventoryId");
        // 准备请求页码：解析分页整数并校验允许的边界所得结果。
        int page = parseBoundedInteger(criteria.page(), "page", DEFAULT_PAGE, MAX_PAGE);
        // 准备每页条数：解析分页整数并校验允许的边界所得结果。
        int size = parseBoundedInteger(criteria.size(), "size", DEFAULT_SIZE, MAX_SIZE);
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 返回按本操作的实时数据库权限确认当前操作者。
            return authorizedRead(scope -> {
                // 目标库存不属于当前授权仓库范围时，不返回库存流水。
                if (!repository.canReadInventory(scope, parsedInventoryId)) {
                    // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                    authorization.recheck(scope);
                    // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                    throw new ApiException(
                            // 按调用顺序传入授权范围内未找到资源、固定文本“Inventory balance was not found.”。
                            ErrorCode.RESOURCE_NOT_FOUND, "Inventory balance was not found.");
                }
                // 准备本次处理结果：按仓库范围分页读取指定库存的变更流水所得结果。
                InventoryLedgerPage result = repository.findInventoryLedger(
                        // 按调用顺序传入本次鉴权得到的仓库访问范围、解析后的库存编号、请求页码、每页条数。
                        scope, parsedInventoryId, page, size);
                // 目标库存不属于当前授权仓库范围时，不返回库存流水。
                if (!repository.canReadInventory(scope, parsedInventoryId)) {
                    // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                    authorization.recheck(scope);
                    // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                    throw new ApiException(
                            // 按调用顺序传入授权范围内未找到资源、固定文本“Inventory balance was not found.”。
                            ErrorCode.RESOURCE_NOT_FOUND, "Inventory balance was not found.");
                }
                // 返回本次处理结果。
                return result;
            });
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (TransactionException exception) {
            // 以“从当前登录主体和数据库取得库存管理权限与仓库范围，并提供最终复验中的预设的依赖不可用异常”终止当前流程，保留对应业务错误语义。
            throw InventoryManagementAuthorization.unavailable();
        }
    }

    // 按本次业务操作所需的数据库权限确认当前操作者。
    private <T> T authorizedRead(Function<WarehouseAccessScope, T> query) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备本次鉴权得到的仓库访问范围：读取当前数据库授权，取得可访问的仓库范围所得结果。
            WarehouseAccessScope scope = authorization.requireCurrentScope();
            // 准备本次处理结果：校验售后资格数量和金额，事务内保存申请明细附件及事件所得结果。
            T result = query.apply(scope);
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            authorization.recheck(scope);
            // 返回本次处理结果。
            return result;
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException exception) {
            // 以“从当前登录主体和数据库取得库存管理权限与仓库范围，并提供最终复验中的预设的依赖不可用异常”终止当前流程，保留对应业务错误语义。
            throw InventoryManagementAuthorization.unavailable();
        }
    }

    // 把可选编号转为正整数，未提供时不添加该筛选。
    private Long parseNullableId(String value, String field) {
        // 当待处理的输入值等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (value == null || value.isBlank()) {
            // 该输入或查询没有可返回的有效值，返回空值。
            return null;
        }
        // 返回把必填编号解析为正整数所得结果。
        return parseRequiredId(value, field);
    }

    // 把必填编号解析为正整数。
    private long parseRequiredId(String value, String field) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备记录编号：输入文本清除首尾空白后的值。
            long id = Long.parseLong(value.trim());
            // 当记录编号不超过0 这一固定数值时处理此分支。
            if (id <= 0) {
                // 把零值负值或超界值转入统一的参数格式错误处理。
                throw new NumberFormatException();
            }
            // 返回记录编号。
            return id;
        // 捕获 RuntimeException exception，按该业务入口的失败语义处理。
        } catch (RuntimeException exception) {
            // 参数不符合声明的格式或范围，抛出校验错误。
            throw validation(field + " must be a positive integer.");
        }
    }

    // 规范化搜索关键字并限制最大长度。
    private String normalizeKeyword(String value) {
        // 当待处理的输入值等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (value == null || value.isBlank()) {
            // 该输入或查询没有可返回的有效值，返回空值。
            return null;
        }
        // 准备清理空白后的搜索关键字：输入文本清除首尾空白后的值。
        String keyword = value.trim();
        // 当当前文本或字节数组的长度大于200 这一固定数值时处理此分支。
        if (keyword.length() > 200) {
            // 参数不符合声明的格式或范围，抛出校验错误。
            throw validation("q must contain at most 200 characters.");
        }
        // 返回清理空白后的搜索关键字。
        return keyword;
    }

    // 解析分页整数并校验允许的边界。
    private int parseBoundedInteger(String value, String field, int defaultValue, int maximum) {
        // 当待处理的输入值等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (value == null || value.isBlank()) {
            // 返回参数缺省值。
            return defaultValue;
        }
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备解析后的整数：输入文本清除首尾空白后的值。
            int number = Integer.parseInt(value.trim());
            // 当解析后的整数小于1 这一固定数值，或解析后的整数大于允许的上限时处理此分支。
            if (number < 1 || number > maximum) {
                // 把零值负值或超界值转入统一的参数格式错误处理。
                throw new NumberFormatException();
            }
            // 返回解析后的整数。
            return number;
        // 捕获无法解析或越界的编号分页输入，统一转为参数校验失败。
        } catch (NumberFormatException exception) {
            // 参数不符合声明的格式或范围，抛出校验错误。
            throw validation(field + " must be an integer between 1 and " + maximum + ".");
        }
    }

    // 构造请求参数不满足格式或边界要求的校验错误。
    private ApiException validation(String message) {
        // 返回请求校验失败异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
