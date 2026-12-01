// 本文件属于交易模块的业务用例编排包。
package com.example.smartmall.trade.application;

// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider，用于提供当前线程登录主体的接口。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 OrderPage，用于封装顾客订单分页，含当前页商品摘要总数及总页数。
import com.example.smartmall.trade.domain.OrderPage;
// 引入 OrderRepository，用于定义本人订单读写、下单地址商品复验、库存预占及订单事务消息的数据访问契约。
import com.example.smartmall.trade.domain.OrderRepository;
// 引入 OrderStatus，用于列出订单状态并将外部状态文本规范化，ALL 表示不筛选状态。
import com.example.smartmall.trade.domain.OrderStatus;
// 引入 PlacedOrder，用于汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
import com.example.smartmall.trade.domain.PlacedOrder;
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
// 按本人归属分页和读取订单，在返回前复验当前顾客读取权限。
public class OrderReadService {

    // 准备未传页码时采用的起始页：0 这一固定数值。
    private static final int DEFAULT_PAGE = 0;
    // 准备未传每页条数时的默认值：20 这一固定数值。
    private static final int DEFAULT_SIZE = 20;
    // 准备允许请求的最大页码：10_000 这一固定数值。
    private static final int MAX_PAGE = 10_000;
    // 准备允许请求的最大每页条数：200 这一固定数值。
    private static final int MAX_SIZE = 200;

    // 保存订单数据访问接口依赖或数据，供本类方法复用。
    private final OrderRepository orderRepository;
    // 保存当前登录主体提供器依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider principals;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public OrderReadService(OrderRepository orderRepository, CurrentPrincipalProvider principals) {
        // 保存构造注入的订单数据访问接口，供后续业务步骤复用。
        this.orderRepository = orderRepository;
        // 保存构造注入的当前登录主体提供器，供后续业务步骤复用。
        this.principals = principals;
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 在当前权限下分页读取本人业务记录。
    public OrderPage listOwned(long userId, String status, String page, String size) {
        // 准备解析后的订单筛选状态：解析受支持的状态筛选，允许缺省或全部状态所得结果。
        OrderStatus parsedStatus = parseStatus(status);
        // 准备解析后的页码：解析分页整数并校验允许的边界所得结果。
        int pageNumber = parseBoundedInteger(page, "page", DEFAULT_PAGE, 0, MAX_PAGE);
        // 准备解析后的每页条数：解析分页整数并校验允许的边界所得结果。
        int pageSize = parseBoundedInteger(size, "size", DEFAULT_SIZE, 1, MAX_SIZE);
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备本次通过鉴权的操作者：按本操作的实时数据库权限确认当前操作者。
            long actor = authorize();
            // 传入的目标用户与当前认证操作者不一致时拒绝，阻止跨用户访问。
            if (actor != userId) {
                // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
                throw denied();
            }
            // 准备本次处理结果：分页查询当前用户自己的订单所得结果。
            OrderPage result = orderRepository.findOwnedPage(actor, parsedStatus, pageNumber, pageSize);
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            recheck(actor);
            // 返回本次处理结果。
            return result;
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw unavailable();
        }
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 校验归属与当前权限后读取本人业务记录。
    public PlacedOrder getOwned(long userId, long orderId) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备本次通过鉴权的操作者：按本操作的实时数据库权限确认当前操作者。
            long actor = authorize();
            // 传入的目标用户与当前认证操作者不一致时拒绝，阻止跨用户访问。
            if (actor != userId) {
                // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
                throw denied();
            }
            // 准备订单数据：按编号读取当前用户拥有的业务记录所得结果。
            PlacedOrder order = orderRepository.findOwnedById(actor, orderId).orElse(null);
            // 订单数据未找到或未提供时进入错误或缺省处理。
            if (order == null) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Order was not found.");
            }
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            recheck(actor);
            // 返回订单数据。
            return order;
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw detailUnavailable();
        }
    }

    // 解析受支持的状态筛选，允许缺省或全部状态。
    private OrderStatus parseStatus(String value) {
        // 当待处理的输入值等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (value == null || value.isBlank()) {
            // 该输入或查询没有可返回的有效值，返回空值。
            return null;
        }
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 返回清理外部状态编码并解析为受支持的枚举所得结果。
            return OrderStatus.fromCode(value);
        // 捕获 IllegalArgumentException exception，按该业务入口的失败语义处理。
        } catch (IllegalArgumentException exception) {
            // 参数不符合声明的格式或范围，抛出校验错误。
            throw validation("status must be ALL or a supported order status.");
        }
    }

    // 解析分页整数并校验允许的边界。
    private int parseBoundedInteger(
            // 声明待处理的输入值。
            String value,
            // 声明待校验字段名。
            String field,
            // 声明参数缺省值。
            int defaultValue,
            // 声明允许的下限。
            int minimum,
            // 声明允许的上限。
            int maximum) {
        // 当待处理的输入值等于空值，或输入文本没有非空白内容的判断时处理此分支。
        if (value == null || value.isBlank()) {
            // 返回参数缺省值。
            return defaultValue;
        }
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备解析后的整数：输入文本清除首尾空白后的值。
            int number = Integer.parseInt(value.trim());
            // 当解析后的整数小于允许的下限，或解析后的整数大于允许的上限时处理此分支。
            if (number < minimum || number > maximum) {
                // 把零值负值或超界值转入统一的参数格式错误处理。
                throw new NumberFormatException();
            }
            // 返回解析后的整数。
            return number;
        // 捕获无法解析或越界的编号分页输入，统一转为参数校验失败。
        } catch (NumberFormatException exception) {
            // 参数不符合声明的格式或范围，抛出校验错误。
            throw validation(field + " must be an integer between " + minimum + " and " + maximum + ".");
        }
    }

    // 按本次业务操作所需的数据库权限确认当前操作者。
    private long authorize() {
        // 从当前认证主体读取有效的正数用户 ID；缺少有效身份时由后续分支拒绝请求。
        long actor = principals.current().filter(principal -> principal.userId() > 0)
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 从已确认存在且用户编号有效的认证主体提取用户 ID。
                .userId();
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 当前数据库授权检查未通过时拒绝操作，不能仅依赖令牌中的旧权限声明。
            if (!orderRepository.canReadOwnOrder(actor)) {
                // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
                throw denied();
            }
            // 返回本次通过鉴权的操作者。
            return actor;
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw unavailable();
        }
    }

    // 在本次操作边界重新校验当前身份和对应权限，身份变化或撤权时抛错。
    private void recheck(long actor) {
        // 最终复验身份与入口操作者不一致时拒绝，避免处理中切换账号。
        if (authorize() != actor) {
            // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
            throw denied();
        }
    }

    // 构造固定业务说明的拒绝访问异常，避免继续处理未获授权的操作。
    private ApiException denied() {
        // 返回拒绝访问异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer order read permission is required.");
    }

    // 将依赖或事务故障表示为依赖不可用错误，保留该接口的固定错误说明。
    private ApiException unavailable() {
        // 返回依赖不可用异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Order list is currently unavailable.");
    }

    // 将依赖或事务故障表示为依赖不可用错误，保留该接口的固定错误说明。
    private ApiException detailUnavailable() {
        // 返回依赖不可用异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Order detail is currently unavailable.");
    }

    // 构造请求参数不满足格式或边界要求的校验错误。
    private ApiException validation(String message) {
        // 返回请求校验失败异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
