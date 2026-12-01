// 声明用户收货地址所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 AccountNormalizer：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AccountNormalizer;
// 引入 SensitiveTextProtector：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveTextProtector;
// 引入 SensitiveTextPurpose：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveTextPurpose;
// 引入 SensitiveValueHasher：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveValueHasher;
// 引入 UserAddressIdGenerator：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserAddressIdGenerator;
// 引入 UserAddressRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserAddressRepository;
// 引入 StoredUserAddress：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserAddressRepository.StoredUserAddress;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 DataAccessException：识别数据库访问失败与约束冲突。
import org.springframework.dao.DataAccessException;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;
// 引入 TransactionException：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.TransactionException;
// 引入 Isolation：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：控制事务边界、隔离级别或提交后同步。
import org.springframework.transaction.annotation.Transactional;

// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 收货地址服务：以当前身份和数据库授权限定所属用户；写入前锁用户以维护唯一默认地址，持久化密文，对外返回脱敏视图。
public class UserAddressService {

    // 约定 NOT_FOUND_MESSAGE：对外返回的统一错误提示，避免暴露底层细节。
    private static final String NOT_FOUND_MESSAGE = "Address was not found.";

    // 声明用户收货地址数据仓储依赖，由构造器注入后供业务使用。
    private final UserAddressRepository repository;
    // 声明业务主键生成器依赖，由构造器注入后供业务使用。
    private final UserAddressIdGenerator idGenerator;
    // 声明按字段用途加解密的文本保护组件依赖，由构造器注入后供业务使用。
    private final SensitiveTextProtector textProtector;
    // 声明敏感值摘要组件依赖，由构造器注入后供业务使用。
    private final SensitiveValueHasher valueHasher;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;

    // 通过构造器接收用户收货地址所需依赖，并保存供后续业务调用。
    public UserAddressService(
            // 接收用户收货地址数据仓储，供本方法或记录组件使用。
            UserAddressRepository repository,
            // 接收业务主键生成器，供本方法或记录组件使用。
            UserAddressIdGenerator idGenerator,
            // 接收按字段用途加解密的文本保护组件，供本方法或记录组件使用。
            SensitiveTextProtector textProtector,
            // 接收敏感值摘要组件，供本方法或记录组件使用。
            SensitiveValueHasher valueHasher,
            // 接收当前请求身份提供器，供本方法或记录组件使用。
            CurrentPrincipalProvider principals) {
        // 保存用户收货地址数据仓储依赖或配置，供实例方法复用。
        this.repository = repository;
        // 保存业务主键生成器依赖或配置，供实例方法复用。
        this.idGenerator = idGenerator;
        // 保存按字段用途加解密的文本保护组件依赖或配置，供实例方法复用。
        this.textProtector = textProtector;
        // 保存敏感值摘要组件依赖或配置，供实例方法复用。
        this.valueHasher = valueHasher;
        // 保存当前请求身份提供器依赖或配置，供实例方法复用。
        this.principals = principals;
    }

    // 声明只读事务，开启独立事务。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            // 更新isolation为当前表达式确定的业务值。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取用户收货地址列表。
    public List<UserAddressView> list() {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorize();
            // 取得读取指定用户的未删除地址的结果，保存为查询结果集合供后续使用。
            var rows = repository.findActiveByOwner(actor);
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 返回按映射、过滤或排序规则处理后的集合。
            return rows.stream().map(this::toView).toList();
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 构造依赖暂不可用的 API 异常。
            throw unavailable();
        }
    }

    // 声明事务边界，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 创建用户收货地址记录。
    public UserAddressView create(CreateUserAddressCommand command) {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorize();
            // 若身份与最初授权的操作者不一致，进入此分支处理。
            if (actor != command.userId()) {
                // 构造当前业务权限不足的 API 异常。
                throw denied();
            }
            // 若锁定有效用户行，以串行化同一用户的地址写入的结果，进入此分支处理。
            if (!repository.lockActiveUser(actor)) {
                // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
                recheck(actor);
                // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            // 用户明确要求默认地址，或此前没有任何有效地址时，将新地址设为默认。
            boolean makeDefault = command.defaultAddress() || !repository.hasActiveAddress(actor);
            // 若本次新增地址需要成为默认地址，进入此分支处理。
            if (makeDefault) {
                // 清除该用户现有地址的默认标记。
                repository.clearDefault(actor);
            }
            // 取得规范化地址字段，对姓名、电话和详细地址分别加密并生成电话摘要的结果，保存为收货地址记录供后续使用。
            StoredUserAddress address = protectedAddress(
                    // 传入业务主键生成器中的nextId、通过授权的操作者 ID、应用层操作命令中的收件人姓名、应用层操作命令中的手机号，按上方方法或记录构造器的参数顺序绑定。
                    idGenerator.nextId(), actor, command.receiver(), command.phone(),
                    // 传入应用层操作命令中的省级行政区编码、应用层操作命令中的市级行政区编码、应用层操作命令中的区县行政区编码，按上方方法或记录构造器的参数顺序绑定。
                    command.provinceCode(), command.cityCode(), command.districtCode(),
                    // 传入应用层操作命令中的详细地址、应用层操作命令中的地址标签、本次是否应设为默认地址，按上方方法或记录构造器的参数顺序绑定。
                    command.detail(), command.addressLabel(), makeDefault);
            // 创建用户收货地址记录。
            repository.create(address);
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 返回将仓储记录转换为对外视图，并按实现处理敏感字段的结果。
            return toView(address);
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 将数据库或事务写入失败转换为依赖不可用错误。
            throw writeUnavailable();
        }
    }

    // 声明事务边界，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 更新用户收货地址记录。
    public UserAddressView update(UpdateUserAddressCommand command) {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorize();
            // 若身份与最初授权的操作者不一致，进入此分支处理。
            if (actor != command.userId()) {
                // 构造当前业务权限不足的 API 异常。
                throw denied();
            }
            // 若锁定有效用户行，以串行化同一用户的地址写入的结果，进入此分支处理。
            if (!repository.lockActiveUser(actor)) {
                // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
                recheck(actor);
                // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            // 取得同时限定所属用户和地址 ID，并锁定未删除地址的结果，保存为当前已存在的记录供后续使用。
            StoredUserAddress existing = repository.lockActiveByOwner(actor, command.addressId()).orElse(null);
            // 若当前已存在的记录为空，进入此分支处理。
            if (existing == null) {
                // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
                recheck(actor);
                // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            // 取得规范化地址字段，对姓名、电话和详细地址分别加密并生成电话摘要的结果，保存为更新后的地址数据供后续使用。
            StoredUserAddress replacement = protectedAddress(
                    // 传入当前已存在的记录中的记录 ID、通过授权的操作者 ID、应用层操作命令中的收件人姓名、应用层操作命令中的手机号，按上方方法或记录构造器的参数顺序绑定。
                    existing.id(), actor, command.receiver(), command.phone(),
                    // 传入应用层操作命令中的省级行政区编码、应用层操作命令中的市级行政区编码、应用层操作命令中的区县行政区编码，按上方方法或记录构造器的参数顺序绑定。
                    command.provinceCode(), command.cityCode(), command.districtCode(),
                    // 传入应用层操作命令中的详细地址、应用层操作命令中的地址标签、当前已存在的记录中的是否默认地址，按上方方法或记录构造器的参数顺序绑定。
                    command.detail(), command.addressLabel(), existing.defaultAddress());
            // 更新用户收货地址记录。
            repository.update(
                    // 传入通过授权的操作者 ID、应用层操作命令中的地址 ID、更新后的地址数据中的收件人姓名密文，按上方方法或记录构造器的参数顺序绑定。
                    actor, command.addressId(), replacement.receiverCipher(),
                    // 传入更新后的地址数据中的联系电话密文、更新后的地址数据中的联系电话查询摘要、更新后的地址数据中的省级行政区编码，按上方方法或记录构造器的参数顺序绑定。
                    replacement.phoneCipher(), replacement.phoneHash(), replacement.provinceCode(),
                    // 传入更新后的地址数据中的市级行政区编码、更新后的地址数据中的区县行政区编码、更新后的地址数据中的详细地址密文，按上方方法或记录构造器的参数顺序绑定。
                    replacement.cityCode(), replacement.districtCode(), replacement.detailCipher(),
                    // 传入更新后的地址数据中的地址标签，对应上方调用或结果构造中的参数。
                    replacement.addressLabel());
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 返回将仓储记录转换为对外视图，并按实现处理敏感字段的结果。
            return toView(replacement);
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 将数据库或事务写入失败转换为依赖不可用错误。
            throw writeUnavailable();
        }
    }

    // 声明事务边界，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 将指定地址设为默认地址。
    public UserAddressView setDefault(long userId, long addressId) {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorize();
            // 若身份与最初授权的操作者不一致，进入此分支处理。
            if (actor != userId) {
                // 构造当前业务权限不足的 API 异常。
                throw denied();
            }
            // 若锁定有效用户行，以串行化同一用户的地址写入的结果，进入此分支处理。
            if (!repository.lockActiveUser(actor)) {
                // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
                recheck(actor);
                // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            // 取得同时限定所属用户和地址 ID，并锁定未删除地址的结果，保存为收货地址记录供后续使用。
            StoredUserAddress address = repository.lockActiveByOwner(actor, addressId).orElse(null);
            // 若收货地址记录为空，进入此分支处理。
            if (address == null) {
                // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
                recheck(actor);
                // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            // 目标地址尚非默认时才清除其他默认标记并设置本地址，重复设置保持幂等。
            if (!address.defaultAddress()) {
                // 清除该用户现有地址的默认标记。
                repository.clearDefault(actor);
                // 将指定用户所属地址设为默认地址。
                repository.makeDefault(actor, addressId);
                // 更新收货地址记录为复用原地址字段并构造默认地址标记为真的记录的结果。
                address = copyWithDefault(address);
            }
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 返回将仓储记录转换为对外视图，并按实现处理敏感字段的结果。
            return toView(address);
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 将数据库或事务写入失败转换为依赖不可用错误。
            throw writeUnavailable();
        }
    }

    // 声明事务边界，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 删除用户收货地址记录。
    public void delete(long userId, long addressId) {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorize();
            // 若身份与最初授权的操作者不一致，进入此分支处理。
            if (actor != userId) {
                // 构造当前业务权限不足的 API 异常。
                throw denied();
            }
            // 若锁定有效用户行，以串行化同一用户的地址写入的结果，进入此分支处理。
            if (!repository.lockActiveUser(actor)) {
                // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
                recheck(actor);
                // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            // 取得同时限定所属用户和地址 ID，并锁定未删除地址的结果，保存为收货地址记录供后续使用。
            StoredUserAddress address = repository.lockActiveByOwner(actor, addressId).orElse(null);
            // 若收货地址记录为空，进入此分支处理。
            if (address == null) {
                // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
                recheck(actor);
                // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            // 只软删除该用户所属地址，保留历史记录并取消其默认标记。
            repository.softDelete(actor, addressId);
            // 删除的是默认地址时，从剩余有效地址中选择替补默认地址。
            if (address.defaultAddress()) {
                // 选择另一条未删除地址作为默认地址候选。
                repository.findReplacementDefault(actor, addressId)
                        // 将指定用户所属地址设为默认地址。
                        .ifPresent(replacementId -> repository.makeDefault(actor, replacementId));
            }
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 将数据库或事务写入失败转换为依赖不可用错误。
            throw writeUnavailable();
        }
    }

    /**
     * Reveals immutable order-address cipher columns for API responses.
     */
    // 解密订单保存的不可变地址快照并组合行政区信息。
    public OwnedAddressPlaintext revealAddressSnapshot(
            // 接收收件人姓名密文，供本方法或记录组件使用。
            byte[] receiverCipher,
            // 接收联系电话密文，供本方法或记录组件使用。
            byte[] phoneCipher,
            // 接收详细地址密文，供本方法或记录组件使用。
            byte[] detailCipher,
            // 接收省级行政区编码，供本方法或记录组件使用。
            String provinceCode,
            // 接收市级行政区编码，供本方法或记录组件使用。
            String cityCode,
            // 接收区县行政区编码，供本方法或记录组件使用。
            String districtCode) {
        // 构造并返回OwnedAddressPlaintext对象，字段按下方实参组织。
        return new OwnedAddressPlaintext(
                // 传入通过用途与认证标签校验后的解密值，对应上方调用或结果构造中的参数。
                textProtector.reveal(SensitiveTextPurpose.ADDRESS_RECEIVER, receiverCipher),
                // 传入通过用途与认证标签校验后的解密值，对应上方调用或结果构造中的参数。
                textProtector.reveal(SensitiveTextPurpose.ADDRESS_PHONE, phoneCipher),
                // 传入省级行政区编码，对应上方调用或结果构造中的参数。
                provinceCode,
                // 传入市级行政区编码，对应上方调用或结果构造中的参数。
                cityCode,
                // 传入区县行政区编码，对应上方调用或结果构造中的参数。
                districtCode,
                // 传入通过用途与认证标签校验后的解密值，对应上方调用或结果构造中的参数。
                textProtector.reveal(SensitiveTextPurpose.ADDRESS_DETAIL, detailCipher));
    }

    /**
     * Reveals only the masked subset required by fulfillment queue screens.
     */
    // 解密订单地址快照后按履约页面需要脱敏。
    public OwnedAddressPlaintext revealMaskedAddressSnapshot(
            // 接收收件人姓名密文，供本方法或记录组件使用。
            byte[] receiverCipher,
            // 接收联系电话密文，供本方法或记录组件使用。
            byte[] phoneCipher,
            // 接收详细地址密文，供本方法或记录组件使用。
            byte[] detailCipher,
            // 接收省级行政区编码，供本方法或记录组件使用。
            String provinceCode,
            // 接收市级行政区编码，供本方法或记录组件使用。
            String cityCode,
            // 接收区县行政区编码，供本方法或记录组件使用。
            String districtCode) {
        // 取得解密订单保存的不可变地址快照并组合行政区信息的结果，保存为敏感字段明文供后续使用。
        OwnedAddressPlaintext plaintext = revealAddressSnapshot(
                // 传入收件人姓名密文、联系电话密文、详细地址密文，按上方方法或记录构造器的参数顺序绑定。
                receiverCipher, phoneCipher, detailCipher,
                // 传入省级行政区编码、市级行政区编码、区县行政区编码，按上方方法或记录构造器的参数顺序绑定。
                provinceCode, cityCode, districtCode);
        // 构造并返回OwnedAddressPlaintext对象，字段按下方实参组织。
        return new OwnedAddressPlaintext(
                // 传入按 Unicode 码点保留姓氏，其他字符替换为星号的结果，对应上方调用或结果构造中的参数。
                maskReceiver(plaintext.receiver()),
                // 传入仅保留十一位手机号的前三位和后四位的结果，对应上方调用或结果构造中的参数。
                maskPhone(plaintext.phone()),
                // 传入敏感字段明文中的省份，对应上方调用或结果构造中的参数。
                plaintext.province(),
                // 传入敏感字段明文中的城市，对应上方调用或结果构造中的参数。
                plaintext.city(),
                // 传入敏感字段明文中的区县，对应上方调用或结果构造中的参数。
                plaintext.district(),
                // 传入最多保留详细地址的前三个 Unicode 码点，其后附加星号的结果，对应上方调用或结果构造中的参数。
                maskDetail(plaintext.detail()));
    }

    /**
     * Protects immutable order-address values for application-layer fixtures and order creation.
     */
    // 将订单地址姓名、电话和详情按各自用途加密，供订单快照持久化。
    public ProtectedAddressSnapshot protectAddressSnapshot(
            // 接收收件人姓名、手机号、详细地址，供本方法或记录组件使用。
            String receiver, String phone, String detail) {
        // 取得去除首尾空格的手机号，保存为去除首尾空格的手机号供后续使用。
        String normalizedPhone = AccountNormalizer.phone(phone);
        // 构造并返回ProtectedAddressSnapshot对象，字段按下方实参组织。
        return new ProtectedAddressSnapshot(
                // 传入按用途加密后的敏感数据，对应上方调用或结果构造中的参数。
                textProtector.protect(
                        // 传入当前表达式确定的业务值、收件人姓名中的trim，按上方方法或记录构造器的参数顺序绑定。
                        SensitiveTextPurpose.ADDRESS_RECEIVER, receiver.trim()),
                // 传入按用途加密后的敏感数据，对应上方调用或结果构造中的参数。
                textProtector.protect(
                        // 传入当前表达式确定的业务值、去除首尾空格的手机号，按上方方法或记录构造器的参数顺序绑定。
                        SensitiveTextPurpose.ADDRESS_PHONE, normalizedPhone),
                // 传入按用途加密后的敏感数据，对应上方调用或结果构造中的参数。
                textProtector.protect(
                        // 传入当前表达式确定的业务值、详细地址中的trim，按上方方法或记录构造器的参数顺序绑定。
                        SensitiveTextPurpose.ADDRESS_DETAIL, detail.trim()));
    }

    // 以不可变记录承载用户收货地址的 OwnedAddressPlaintext，供层间传递或形成快照。
    public record OwnedAddressPlaintext(
            // 接收收件人姓名，供本方法或记录组件使用。
            String receiver,
            // 接收手机号，供本方法或记录组件使用。
            String phone,
            // 接收省份，供本方法或记录组件使用。
            String province,
            // 接收城市，供本方法或记录组件使用。
            String city,
            // 接收区县，供本方法或记录组件使用。
            String district,
            // 接收详细地址，供本方法或记录组件使用。
            String detail) {
    }

    // 以不可变记录承载用户收货地址的 ProtectedAddressSnapshot，供层间传递或形成快照。
    public record ProtectedAddressSnapshot(
            // 接收收件人姓名密文，供本方法或记录组件使用。
            byte[] receiverCipher,
            // 接收联系电话密文，供本方法或记录组件使用。
            byte[] phoneCipher,
            // 接收详细地址密文，供本方法或记录组件使用。
            byte[] detailCipher) {

        // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
        public ProtectedAddressSnapshot {
            // 更新收件人姓名密文为字节数组副本，隔离调用方对内部敏感数据的修改。
            receiverCipher = receiverCipher.clone();
            // 更新联系电话密文为字节数组副本，隔离调用方对内部敏感数据的修改。
            phoneCipher = phoneCipher.clone();
            // 更新详细地址密文为字节数组副本，隔离调用方对内部敏感数据的修改。
            detailCipher = detailCipher.clone();
        }

        // 实现接口或父类约定的方法，保持调用方使用统一契约。
        @Override
        // receiverCipher。
        public byte[] receiverCipher() {
            // 返回字节数组副本，避免调用方改写内部敏感数据。
            return receiverCipher.clone();
        }

        // 实现接口或父类约定的方法，保持调用方使用统一契约。
        @Override
        // phoneCipher。
        public byte[] phoneCipher() {
            // 返回字节数组副本，避免调用方改写内部敏感数据。
            return phoneCipher.clone();
        }

        // 实现接口或父类约定的方法，保持调用方使用统一契约。
        @Override
        // detailCipher。
        public byte[] detailCipher() {
            // 返回字节数组副本，避免调用方改写内部敏感数据。
            return detailCipher.clone();
        }
    }

    // 规范化地址字段，对姓名、电话和详细地址分别加密并生成电话摘要。
    private StoredUserAddress protectedAddress(
            // 接收地址 ID，供本方法或记录组件使用。
            long addressId,
            // 接收用户 ID，供本方法或记录组件使用。
            long userId,
            // 接收收件人姓名，供本方法或记录组件使用。
            String receiver,
            // 接收手机号，供本方法或记录组件使用。
            String phone,
            // 接收省级行政区编码，供本方法或记录组件使用。
            String provinceCode,
            // 接收市级行政区编码，供本方法或记录组件使用。
            String cityCode,
            // 接收区县行政区编码，供本方法或记录组件使用。
            String districtCode,
            // 接收详细地址，供本方法或记录组件使用。
            String detail,
            // 接收地址标签，供本方法或记录组件使用。
            String addressLabel,
            // 接收是否默认地址，供本方法或记录组件使用。
            boolean defaultAddress) {
        // 取得去除首尾空格的手机号，保存为去除首尾空格的手机号供后续使用。
        String normalizedPhone = AccountNormalizer.phone(phone);
        // 构造并返回StoredUserAddress对象，字段按下方实参组织。
        return new StoredUserAddress(
                // 传入地址 ID，对应上方调用或结果构造中的参数。
                addressId,
                // 传入用户 ID，对应上方调用或结果构造中的参数。
                userId,
                // 传入按用途加密后的敏感数据，对应上方调用或结果构造中的参数。
                textProtector.protect(SensitiveTextPurpose.ADDRESS_RECEIVER, receiver.trim()),
                // 传入按用途加密后的敏感数据，对应上方调用或结果构造中的参数。
                textProtector.protect(SensitiveTextPurpose.ADDRESS_PHONE, normalizedPhone),
                // 传入带用途隔离的敏感值摘要，对应上方调用或结果构造中的参数。
                valueHasher.hash(normalizedPhone),
                // 传入省级行政区编码中的trim，对应上方调用或结果构造中的参数。
                provinceCode.trim(),
                // 传入市级行政区编码中的trim，对应上方调用或结果构造中的参数。
                cityCode.trim(),
                // 传入区县行政区编码中的trim，对应上方调用或结果构造中的参数。
                districtCode.trim(),
                // 传入按用途加密后的敏感数据，对应上方调用或结果构造中的参数。
                textProtector.protect(SensitiveTextPurpose.ADDRESS_DETAIL, detail.trim()),
                // 传入把空白标签转换为空值，否则去掉首尾空格的结果，对应上方调用或结果构造中的参数。
                normalizeLabel(addressLabel),
                // 传入是否默认地址，对应上方调用或结果构造中的参数。
                defaultAddress);
    }

    // 将仓储记录转换为对外视图，并按实现处理敏感字段。
    private UserAddressView toView(StoredUserAddress address) {
        // 取得通过用途与认证标签校验后的解密值，保存为收件人姓名供后续使用。
        String receiver = textProtector.reveal(
                // 传入当前表达式确定的业务值、收货地址记录中的收件人姓名密文，按上方方法或记录构造器的参数顺序绑定。
                SensitiveTextPurpose.ADDRESS_RECEIVER, address.receiverCipher());
        // 取得通过用途与认证标签校验后的解密值，保存为手机号供后续使用。
        String phone = textProtector.reveal(
                // 传入当前表达式确定的业务值、收货地址记录中的联系电话密文，按上方方法或记录构造器的参数顺序绑定。
                SensitiveTextPurpose.ADDRESS_PHONE, address.phoneCipher());
        // 取得通过用途与认证标签校验后的解密值，保存为详细地址供后续使用。
        String detail = textProtector.reveal(
                // 传入当前表达式确定的业务值、收货地址记录中的详细地址密文，按上方方法或记录构造器的参数顺序绑定。
                SensitiveTextPurpose.ADDRESS_DETAIL, address.detailCipher());
        // 构造并返回用户收货地址对象，字段按下方实参组织。
        return new UserAddressView(
                // 传入收货地址记录中的记录 ID，对应上方调用或结果构造中的参数。
                address.id(),
                // 传入按 Unicode 码点保留姓氏，其他字符替换为星号的结果，对应上方调用或结果构造中的参数。
                maskReceiver(receiver),
                // 传入仅保留十一位手机号的前三位和后四位的结果，对应上方调用或结果构造中的参数。
                maskPhone(phone),
                // 传入收货地址记录中的省级行政区编码，对应上方调用或结果构造中的参数。
                address.provinceCode(),
                // 传入收货地址记录中的市级行政区编码，对应上方调用或结果构造中的参数。
                address.cityCode(),
                // 传入收货地址记录中的区县行政区编码，对应上方调用或结果构造中的参数。
                address.districtCode(),
                // 传入最多保留详细地址的前三个 Unicode 码点，其后附加星号的结果，对应上方调用或结果构造中的参数。
                maskDetail(detail),
                // 传入收货地址记录中的地址标签，对应上方调用或结果构造中的参数。
                address.addressLabel(),
                // 传入收货地址记录中的是否默认地址，对应上方调用或结果构造中的参数。
                address.defaultAddress());
    }

    // 从当前请求取得身份，并向数据库核实仍具备本业务权限。
    private long authorize() {
        // 取得当前请求的有效认证主体，保存为通过授权的操作者 ID供后续使用。
        long actor = principals.current().filter(p -> p.userId() > 0)
                // 缺少所需记录时抛出约定异常。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                // 从已确认有效的认证主体取得用户 ID。
                .userId();
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 若数据库实时授权检查未通过，进入此分支处理。
            if (!repository.canAccessOwnAddresses(actor)) {
                // 构造当前业务权限不足的 API 异常。
                throw denied();
            }
            // 返回通过授权的操作者 ID。
            return actor;
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException exception) {
            // 构造依赖暂不可用的 API 异常。
            throw unavailable();
        }
    }

    // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
    private void recheck(long actor) {
        // 若身份与最初授权的操作者不一致，进入此分支处理。
        if (authorize() != actor) {
            // 构造当前业务权限不足的 API 异常。
            throw denied();
        }
    }

    // 构造当前业务权限不足的 API 异常。
    private ApiException denied() {
        // 返回权限不足错误对应的异常对象。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer address permission is required.");
    }

    // 构造依赖暂不可用的 API 异常。
    private ApiException unavailable() {
        // 返回依赖不可用错误对应的异常对象。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Address list is currently unavailable.");
    }

    // 将数据库或事务写入失败转换为依赖不可用错误。
    private ApiException writeUnavailable() {
        // 返回依赖不可用错误对应的异常对象。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Address write is currently unavailable.");
    }

    // 复用原地址字段并构造默认地址标记为真的记录。
    private StoredUserAddress copyWithDefault(StoredUserAddress address) {
        // 构造并返回StoredUserAddress对象，字段按下方实参组织。
        return new StoredUserAddress(
                // 传入收货地址记录中的记录 ID、收货地址记录中的用户 ID、收货地址记录中的收件人姓名密文、收货地址记录中的联系电话密文，按上方方法或记录构造器的参数顺序绑定。
                address.id(), address.userId(), address.receiverCipher(), address.phoneCipher(),
                // 传入收货地址记录中的联系电话查询摘要、收货地址记录中的省级行政区编码、收货地址记录中的市级行政区编码，按上方方法或记录构造器的参数顺序绑定。
                address.phoneHash(), address.provinceCode(), address.cityCode(),
                // 传入收货地址记录中的区县行政区编码、收货地址记录中的详细地址密文、收货地址记录中的地址标签、真，按上方方法或记录构造器的参数顺序绑定。
                address.districtCode(), address.detailCipher(), address.addressLabel(), true);
    }

    // 把空白标签转换为空值，否则去掉首尾空格。
    private String normalizeLabel(String label) {
        // 若标签为空或文本空白，进入此分支处理。
        if (label == null || label.isBlank()) {
            // 返回空值。
            return null;
        }
        // 返回标签中的trim。
        return label.trim();
    }

    // 按 Unicode 码点保留姓氏，其他字符替换为星号。
    private String maskReceiver(String receiver) {
        // 按 Unicode 码点拆分收件人姓名，避免把补充平面字符拆成两个半字符。
        int[] codePoints = receiver.codePoints().toArray();
        // 若数据长度、数量或结构不符合当前约束，进入此分支处理。
        if (codePoints.length <= 1) {
            // 返回约定的文本或状态常量。
            return "*";
        }
        // 构造并返回按指定字符集或码点范围构造的字符串，字段按下方实参组织。
        return new String(codePoints, 0, 1) + "*".repeat(codePoints.length - 1);
    }

    // 仅保留十一位手机号的前三位和后四位。
    private String maskPhone(String phone) {
        // 若数据长度、数量或结构不符合当前约束，进入此分支处理。
        if (phone.length() != 11) {
            // 返回约定的文本或状态常量。
            return "***********";
        }
        // 返回按当前业务参数计算或拼接得到的值。
        return phone.substring(0, 3) + "****" + phone.substring(7);
    }

    // 最多保留详细地址的前三个 Unicode 码点，其后附加星号。
    private String maskDetail(String detail) {
        // 取得集合转换得到的参数数组，保存为按 Unicode 码点拆分的字符数组供后续使用。
        int[] codePoints = detail.codePoints().toArray();
        // 详细地址最多展示前三个 Unicode 码点，短文本只保留实际长度。
        int visible = Math.min(3, codePoints.length);
        // 构造并返回按指定字符集或码点范围构造的字符串，字段按下方实参组织。
        return new String(codePoints, 0, visible) + "***";
    }
}
