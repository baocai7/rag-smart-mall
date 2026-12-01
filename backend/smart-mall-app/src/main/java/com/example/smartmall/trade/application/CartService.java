// 本文件属于交易模块的业务用例编排包。
package com.example.smartmall.trade.application;

// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider，用于提供当前线程登录主体的接口。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 CartRepository，用于定义有效购物车和条目写入、实时商品库存查询以及顾客权限校验的数据访问契约。
import com.example.smartmall.trade.domain.CartRepository;
// 引入 CartSkuAvailability，用于封装购物车写入前检查的商品规格可售状态与当前可用数量。
import com.example.smartmall.trade.domain.CartSkuAvailability;
// 引入 CartSnapshot，用于保存购物车商品行及重新汇总后的数量金额和勾选状态。
import com.example.smartmall.trade.domain.CartSnapshot;
// 引入 TradeIdGenerator，用于为交易持久化记录提供全局编号的端口。
import com.example.smartmall.trade.domain.TradeIdGenerator;
// 使用 OptionalInt 保存集合可选结果或处理编码。
import java.util.OptionalInt;
// 使用 OptionalLong 保存集合可选结果或处理编码。
import java.util.OptionalLong;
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
// 协调本人购物车读写，复验实时顾客权限与商品库存，返回重新计算的购物车。
public class CartService {

    // 准备单个购物车商品最多购买的数量：99 这一固定数值。
    private static final int MAX_QUANTITY = 99;

    // 保存本模块持久化访问接口依赖或数据，供本类方法复用。
    private final CartRepository repository;
    // 保存业务记录编号生成器依赖或数据，供本类方法复用。
    private final TradeIdGenerator idGenerator;
    // 保存当前登录主体提供器依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider principals;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public CartService(
            // 声明本模块持久化访问接口。
            CartRepository repository,
            // 声明业务记录编号生成器。
            TradeIdGenerator idGenerator,
            // 声明当前登录主体提供器。
            CurrentPrincipalProvider principals) {
        // 保存构造注入的本模块持久化访问接口，供后续业务步骤复用。
        this.repository = repository;
        // 保存构造注入的业务记录编号生成器，供后续业务步骤复用。
        this.idGenerator = idGenerator;
        // 保存构造注入的当前登录主体提供器，供后续业务步骤复用。
        this.principals = principals;
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 实时鉴权后读取本人购物车，并在返回前再次复验权限。
    public CartSnapshot get() {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备本次通过鉴权的操作者：按本操作的实时数据库权限确认当前操作者。
            long actor = authorize();
            // 准备结算预览快照：读取有效购物车并重新计算商品有效性和金额所得结果。
            CartSnapshot snapshot = repository.findActiveCart(actor);
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            recheck(actor);
            // 返回结算预览快照。
            return snapshot;
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw unavailable();
        }
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 锁定用户与商品条目，校验当前可售库存后新增或累加购物车数量。
    public CartAddResult add(long userId, long skuId, int quantity) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备本次通过鉴权的操作者：按本操作的实时数据库权限确认当前操作者。
            long actor = authorize();
            // 传入的目标用户与当前认证操作者不一致时拒绝，阻止跨用户访问。
            if (actor != userId) {
                // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
                throw denied();
            }
            // 锁定用户时发现账号无效或不存在，先复验权限再按接口规则处理。
            if (!repository.lockActiveUser(actor)) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User account was not found.");
            }

            // 准备规格当前可售和库存信息：读取规格当前可售状态与启用仓库中的可用库存所得结果。
            CartSkuAvailability availability = repository.findSkuAvailability(skuId).orElse(null);
            // 规格当前可售和库存信息未找到或未提供时进入错误或缺省处理。
            if (availability == null) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "SKU was not found.");
            }
            // 当判断商品与规格是否都处于可售状态所得结果时处理此分支。
            if (!availability.sellable()) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("SKU is not currently sellable.");
            }

            // 准备已存在的有效购物车编号：查找该用户当前有效购物车的编号所得结果。
            OptionalLong existingCartId = repository.findActiveCartId(actor);
            // 声明有效购物车编号。
            long cartId;
            // 当当前可选结果已存在的判断时处理此分支。
            if (existingCartId.isPresent()) {
                // 准备有效购物车编号：当前可选数值中已经确认存在的值。
                cartId = existingCartId.getAsLong();
            // 前一条件未满足时处理对应的另一种业务情况。
            } else {
                // 准备有效购物车编号：生成新的业务记录编号所得结果。
                cartId = idGenerator.nextId();
                // 为用户创建有效购物车主记录。
                repository.createActiveCart(cartId, actor);
            }

            // 准备已存在购物车条目的数量：锁定购物车商品条目并读取当前数量所得结果。
            OptionalInt existingQuantity = repository.lockItemQuantity(cartId, skuId);
            // 准备累加或修改后的购买数量：由已存在购物车条目的数量组成的当前调用数据加本行商品数量。
            int updatedQuantity = existingQuantity.orElse(0) + quantity;
            // 当累加或修改后的购买数量大于单个购物车商品最多购买的数量时处理此分支。
            if (updatedQuantity > MAX_QUANTITY) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(
                        // 在当前参数位置传入违反数量库存或时序业务约束。
                        ErrorCode.BUSINESS_RULE_VIOLATION,
                        // 传入本分支使用的固定文本说明或测试载荷片段。
                        "Cart item quantity must not exceed 99.");
            }
            // 当规格当前可售和库存信息中的可用库存数量小于累加或修改后的购买数量时处理此分支。
            if (availability.availableQuantity() < updatedQuantity) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                throw conflict("Requested quantity exceeds currently available stock.");
            }

            // 当当前可选结果已存在的判断时处理此分支。
            if (existingQuantity.isPresent()) {
                // 修改购物车商品数量。
                repository.updateItemQuantity(cartId, skuId, updatedQuantity);
            // 前一条件未满足时处理对应的另一种业务情况。
            } else {
                // 新建购物车商品条目。
                repository.createItem(idGenerator.nextId(), cartId, skuId, quantity);
            }
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            recheck(actor);
            // 组装并返回加入购物车后的完整快照及是否创建新条目的标记。
            return new CartAddResult(repository.findActiveCart(actor), existingQuantity.isEmpty());
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw writeUnavailable();
        }
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 锁定本人条目，按需校验可售库存并更新数量与勾选状态。
    public CartSnapshot update(
            // 声明用户编号。
            long userId,
            // 声明规格商品编号。
            long skuId,
            // 声明本行商品数量。
            Integer quantity,
            // 声明是否勾选结算。
            Boolean selected) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备本次通过鉴权的操作者：按本操作的实时数据库权限确认当前操作者。
            long actor = authorize();
            // 传入的目标用户与当前认证操作者不一致时拒绝，阻止跨用户访问。
            if (actor != userId) {
                // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
                throw denied();
            }
            // 锁定用户时发现账号无效或不存在，先复验权限再按接口规则处理。
            if (!repository.lockActiveUser(actor)) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User account was not found.");
            }
            // 准备已存在的有效购物车编号：查找该用户当前有效购物车的编号所得结果。
            OptionalLong existingCartId = repository.findActiveCartId(actor);
            // 当当前集合或可选结果为空的判断时处理此分支。
            if (existingCartId.isEmpty()) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 本人购物车中不存在该商品条目。
                throw cartItemNotFound();
            }
            // 准备有效购物车编号：当前可选数值中已经确认存在的值。
            long cartId = existingCartId.getAsLong();
            // 准备锁定后读取的条目数量：锁定购物车商品条目并读取当前数量所得结果。
            OptionalInt lockedQuantity = repository.lockItemQuantity(cartId, skuId);
            // 当当前集合或可选结果为空的判断时处理此分支。
            if (lockedQuantity.isEmpty()) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 本人购物车中不存在该商品条目。
                throw cartItemNotFound();
            }
            // 准备本行当前购买数量：当前可选数值中已经确认存在的值。
            int currentQuantity = lockedQuantity.getAsInt();
            // 当比较记录各业务字段，字节数组按内容比较所得结果时处理此分支。
            if (quantity != null || Boolean.TRUE.equals(selected)) {
                // 准备规格当前可售和库存信息：读取规格当前可售状态与启用仓库中的可用库存所得结果。
                CartSkuAvailability availability = repository.findSkuAvailability(skuId).orElse(null);
                // 规格当前可售和库存信息未找到或未提供时进入错误或缺省处理。
                if (availability == null) {
                    // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                    recheck(actor);
                    // 本人购物车中不存在该商品条目。
                    throw cartItemNotFound();
                }
                // 当判断商品与规格是否都处于可售状态所得结果时处理此分支。
                if (!availability.sellable()) {
                    // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                    recheck(actor);
                    // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                    throw conflict("SKU is not currently sellable.");
                }
                // 未提交新数量时沿用当前数量，否则使用用户指定数量进行库存校验。
                int requested = quantity == null ? currentQuantity : quantity;
                // 当规格当前可售和库存信息中的可用库存数量小于本次要校验的购买数量时处理此分支。
                if (availability.availableQuantity() < requested) {
                    // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                    recheck(actor);
                    // 状态版本或幂等内容不符合当前要求，抛出状态冲突。
                    throw conflict("Requested quantity exceeds currently available stock.");
                }
            }
            // 当本行商品数量不等于空值，且本行商品数量不等于本行当前购买数量时处理此分支。
            if (quantity != null && quantity != currentQuantity) {
                // 修改购物车商品数量。
                repository.updateItemQuantity(cartId, skuId, quantity);
            }
            // 是否勾选结算已提供时才应用该可选值。
            if (selected != null) {
                // 修改购物车商品是否勾选。
                repository.updateItemSelection(cartId, skuId, selected);
            }
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            recheck(actor);
            // 返回读取有效购物车并重新计算商品有效性和金额所得结果。
            return repository.findActiveCart(actor);
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw writeUnavailable();
        }
    }

    // 规定下方方法的事务传播隔离级别只读属性或超时边界。
    @Transactional(propagation = Propagation.REQUIRES_NEW,
            // 事务采用读已提交隔离级别，并按此处秒数限制执行时长。
            isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 按凭证删除已消费的结算预览快照。
    public CartSnapshot delete(long userId, long skuId) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备本次通过鉴权的操作者：按本操作的实时数据库权限确认当前操作者。
            long actor = authorize();
            // 传入的目标用户与当前认证操作者不一致时拒绝，阻止跨用户访问。
            if (actor != userId) {
                // 当前身份或权限不满足要求，拒绝访问并中止本次处理。
                throw denied();
            }
            // 锁定用户时发现账号无效或不存在，先复验权限再按接口规则处理。
            if (!repository.lockActiveUser(actor)) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "User account was not found.");
            }
            // 准备已存在的有效购物车编号：查找该用户当前有效购物车的编号所得结果。
            OptionalLong existingCartId = repository.findActiveCartId(actor);
            // 当当前集合或可选结果为空的判断时处理此分支。
            if (existingCartId.isEmpty()) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 本人购物车中不存在该商品条目。
                throw cartItemNotFound();
            }
            // 准备有效购物车编号：当前可选数值中已经确认存在的值。
            long cartId = existingCartId.getAsLong();
            // 当锁定购物车商品条目并读取当前数量所得结果时处理此分支。
            if (repository.lockItemQuantity(cartId, skuId).isEmpty()) {
                // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
                recheck(actor);
                // 本人购物车中不存在该商品条目。
                throw cartItemNotFound();
            }
            // 删除指定购物车商品条目。
            repository.deleteItem(cartId, skuId);
            // 重新读取当前身份和权限，阻止权限撤销后返回先前结果。
            recheck(actor);
            // 返回读取有效购物车并重新计算商品有效性和金额所得结果。
            return repository.findActiveCart(actor);
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw writeUnavailable();
        }
    }

    // 构造本人购物车商品条目未找到错误。
    private ApiException cartItemNotFound() {
        // 返回资源未找到异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "Cart item was not found.");
    }

    // 按本次业务操作所需的数据库权限确认当前操作者。
    private long authorize() {
        // 从当前认证主体读取有效的正数用户 ID；缺少有效身份时由后续分支拒绝请求。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 从已确认存在且用户编号有效的认证主体提取用户 ID。
                .userId();
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 当前数据库授权检查未通过时拒绝操作，不能仅依赖令牌中的旧权限声明。
            if (!repository.canAccessOwnCart(actor)) {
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
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer cart permission is required.");
    }

    // 将依赖或事务故障表示为依赖不可用错误，保留该接口的固定错误说明。
    private ApiException unavailable() {
        // 返回依赖不可用异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Cart is currently unavailable.");
    }

    // 将依赖或事务故障表示为依赖不可用错误，保留该接口的固定错误说明。
    private ApiException writeUnavailable() {
        // 返回依赖不可用异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Cart write is currently unavailable.");
    }

    // 构造状态版本或幂等请求不一致的业务冲突错误。
    private ApiException conflict(String message) {
        // 返回业务状态冲突异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.STATE_CONFLICT, message);
    }
}
