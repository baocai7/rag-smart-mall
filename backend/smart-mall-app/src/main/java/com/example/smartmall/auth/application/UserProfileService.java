// 声明用户个人资料所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 MobileProtector：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.MobileProtector;
// 引入 UserProfileRepository：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserProfileRepository;
// 引入 StoredUserProfile：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserProfileRepository.StoredUserProfile;
// 引入 ApiException：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider：共享接口、错误或安全约定提供的类型或工具。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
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
// 个人资料服务：实时核对当前用户权限，按资料版本更新昵称；手机号只以脱敏文本进入返回视图。
public class UserProfileService {

    // 约定 NOT_FOUND_MESSAGE：对外返回的统一错误提示，避免暴露底层细节。
    private static final String NOT_FOUND_MESSAGE = "User profile was not found.";
    // 约定 CONFLICT_MESSAGE：对外返回的统一错误提示，避免暴露底层细节。
    private static final String CONFLICT_MESSAGE = "User profile was changed by another request.";

    // 声明用户个人资料数据仓储依赖，由构造器注入后供业务使用。
    private final UserProfileRepository repository;
    // 声明手机号加解密组件依赖，由构造器注入后供业务使用。
    private final MobileProtector mobileProtector;
    // 声明当前请求身份提供器依赖，由构造器注入后供业务使用。
    private final CurrentPrincipalProvider principals;

    // 通过构造器接收用户个人资料所需依赖，并保存供后续业务调用。
    public UserProfileService(
            // 接收用户个人资料数据仓储，供本方法或记录组件使用。
            UserProfileRepository repository,
            // 接收手机号加解密组件，供本方法或记录组件使用。
            MobileProtector mobileProtector,
            // 接收当前请求身份提供器，供本方法或记录组件使用。
            CurrentPrincipalProvider principals) {
        // 保存用户个人资料数据仓储依赖或配置，供实例方法复用。
        this.repository = repository;
        // 保存手机号加解密组件依赖或配置，供实例方法复用。
        this.mobileProtector = mobileProtector;
        // 保存当前请求身份提供器依赖或配置，供实例方法复用。
        this.principals = principals;
    }

    // 声明只读事务，开启独立事务。
    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW,
            // 更新isolation为当前表达式确定的业务值。
            isolation = Isolation.READ_COMMITTED, timeout = 5)
    // 读取用户个人资料。
    public UserProfileView get() {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorize();
            // 取得按 ID 查询仍有效的用户资料的结果，保存为用户资料记录供后续使用。
            StoredUserProfile profile = repository.findActiveById(actor).orElse(null);
            // 若用户资料记录为空，进入此分支处理。
            if (profile == null) {
                // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
                recheck(actor);
                // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 返回将仓储记录转换为对外视图，并按实现处理敏感字段的结果。
            return toView(profile);
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 构造依赖暂不可用的 API 异常。
            throw unavailable();
        }
    }

    // 声明事务边界，开启独立事务，使用读已提交隔离，限制事务执行时长。
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    // 更新用户个人资料记录。
    public UserProfileView update(UpdateUserProfileCommand command) {
        // 取得去除昵称首尾空格，并限制为 1 到 64 个字符的结果，保存为昵称供后续使用。
        String nickname = normalizeNickname(command.nickname());
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得从当前请求取得身份，并向数据库核实仍具备本业务权限的结果，保存为通过授权的操作者 ID供后续使用。
            long actor = authorize();
            // 若身份与最初授权的操作者不一致，进入此分支处理。
            if (actor != command.userId()) {
                // 构造当前业务权限不足的 API 异常。
                throw denied();
            }
            // 取得按 ID 查询仍有效的用户资料的结果，保存为仓储用户资料供后续使用。
            StoredUserProfile current = repository.findActiveById(actor).orElse(null);
            // 若仓储用户资料为空，进入此分支处理。
            if (current == null) {
                // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
                recheck(actor);
                // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            // 若实际版本不匹配调用方预期，或条件更新已被其他请求抢先完成，进入此分支处理。
            if (current.version() != command.expectedVersion()) {
                // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
                recheck(actor);
                // 构造状态或版本冲突错误，要求调用方刷新后重试。
                throw conflict();
            }
            // 若实际版本不匹配调用方预期，或条件更新已被其他请求抢先完成，进入此分支处理。
            if (!repository.updateNickname(actor, nickname, command.expectedVersion())) {
                // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
                recheck(actor);
                // 构造状态或版本冲突错误，要求调用方刷新后重试。
                throw conflict();
            }
            // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
            recheck(actor);
            // 取得按 ID 查询仍有效的用户资料的结果，保存为updated供后续使用。
            StoredUserProfile updated = repository.findActiveById(actor).orElse(null);
            // 若updated为空，进入此分支处理。
            if (updated == null) {
                // 再次核对身份和数据库权限，阻止操作期间撤权或切换身份后返回成功。
                recheck(actor);
                // 以资源不存在错误终止当前操作，由统一错误处理生成响应。
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, NOT_FOUND_MESSAGE);
            }
            // 返回将仓储记录转换为对外视图，并按实现处理敏感字段的结果。
            return toView(updated);
        // 捕获数据库或事务故障，转换为当前业务的依赖不可用错误。
        } catch (DataAccessException | TransactionException exception) {
            // 将数据库或事务写入失败转换为依赖不可用错误。
            throw writeUnavailable();
        }
    }

    // 将仓储记录转换为对外视图，并按实现处理敏感字段。
    private UserProfileView toView(StoredUserProfile profile) {
        // 取得当前数据与业务边界比较所得的判定，保存为手机号数据供后续使用。
        String mobile = profile.mobileCipher() == null
                // 条件成立时采用空值。
                ? null
                // 条件不成立时采用通过用途与认证标签校验后的解密值。
                : mobileProtector.reveal(profile.mobileCipher());
        // 构造并返回用户个人资料对象，字段按下方实参组织。
        return new UserProfileView(
                // 传入用户资料记录中的记录 ID，对应上方调用或结果构造中的参数。
                profile.id(),
                // 传入用户资料记录中的规范化用户名，对应上方调用或结果构造中的参数。
                profile.username(),
                // 传入用户资料记录中的昵称，对应上方调用或结果构造中的参数。
                profile.nickname(),
                // 传入仅为有效十一位手机号生成前三后四的脱敏文本的结果，对应上方调用或结果构造中的参数。
                maskMobile(mobile),
                // 传入用户资料记录中的状态编码，对应上方调用或结果构造中的参数。
                profile.status(),
                // 传入用户资料记录中的版本号，对应上方调用或结果构造中的参数。
                profile.version());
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
            if (!repository.canAccessOwnProfile(actor)) {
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
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current customer profile permission is required.");
    }

    // 构造依赖暂不可用的 API 异常。
    private ApiException unavailable() {
        // 返回依赖不可用错误对应的异常对象。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Profile is currently unavailable.");
    }

    // 将数据库或事务写入失败转换为依赖不可用错误。
    private ApiException writeUnavailable() {
        // 返回依赖不可用错误对应的异常对象。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Profile write is currently unavailable.");
    }

    // 去除昵称首尾空格，并限制为 1 到 64 个字符。
    private String normalizeNickname(String value) {
        // 取得去除首尾空白后的文本，保存为昵称供后续使用。
        String nickname = value == null ? "" : value.trim();
        // 若昵称中没有记录，进入此分支处理。
        if (nickname.isEmpty() || nickname.length() > 64) {
            // 以参数校验失败错误终止当前操作，由统一错误处理生成响应。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "Nickname must contain 1 to 64 characters.");
        }
        // 返回昵称。
        return nickname;
    }

    // 仅为有效十一位手机号生成前三后四的脱敏文本。
    private String maskMobile(String mobile) {
        // 若手机号数据为空，进入此分支处理。
        if (mobile == null || mobile.length() != 11) {
            // 返回空值。
            return null;
        }
        // 返回按当前业务参数计算或拼接得到的值。
        return mobile.substring(0, 3) + "****" + mobile.substring(7);
    }

    // 构造状态或版本冲突错误，要求调用方刷新后重试。
    private ApiException conflict() {
        // 返回状态或版本冲突错误对应的异常对象。
        return new ApiException(ErrorCode.STATE_CONFLICT, CONFLICT_MESSAGE);
    }
}
