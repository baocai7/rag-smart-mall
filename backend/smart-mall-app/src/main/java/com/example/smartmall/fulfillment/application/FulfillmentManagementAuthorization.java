// 本文件属于履约模块的业务用例编排包。
package com.example.smartmall.fulfillment.application;

// 引入 FulfillmentManagementAccess，用于分别读取普通履约和模拟物流当前授权的端口。
import com.example.smartmall.fulfillment.domain.FulfillmentManagementAccess;
// 引入 WarehouseAccessScope，用于表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider，用于提供当前线程登录主体的接口。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 使用 DataAccessException 识别数据库故障或唯一键竞争。
import org.springframework.dao.DataAccessException;
// 引入 Service，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Service;

// 将业务编排服务交给 Spring 容器管理。
@Service
// 为普通履约和模拟物流入口分别读取数据库授权与仓库范围，拒绝处理中身份或范围变化。
public class FulfillmentManagementAuthorization {
    // 保存从数据库读取当前权限的访问接口依赖或数据，供本类方法复用。
    private final FulfillmentManagementAccess access;
    // 保存当前登录主体提供器依赖或数据，供本类方法复用。
    private final CurrentPrincipalProvider principals;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public FulfillmentManagementAuthorization(
            // 按调用顺序传入从数据库读取当前权限的访问接口、当前登录主体提供器。
            FulfillmentManagementAccess access, CurrentPrincipalProvider principals) {
        // 保存构造注入的从数据库读取当前权限的访问接口，供后续业务步骤复用。
        this.access=access;
        // 保存构造注入的当前登录主体提供器，供后续业务步骤复用。
        this.principals=principals;
    }

    // 读取当前数据库授权，取得可访问的仓库范围。
    public WarehouseAccessScope requireCurrentScope() {
        // 返回按普通履约或模拟物流模式读取实时授权所得结果。
        return requireScope(false);
    }

    // 按模拟物流入口要求取得当前仓库访问范围。
    public WarehouseAccessScope requireMockLogisticsScope() {
        // 返回按普通履约或模拟物流模式读取实时授权所得结果。
        return requireScope(true);
    }

    // 按普通履约或模拟物流模式读取实时授权。
    private WarehouseAccessScope requireScope(boolean mockLogistics) {
        // 从当前认证主体读取有效的正数用户 ID；缺少有效身份时由后续分支拒绝请求。
        long actor=principals.current().filter(p -> p.userId()>0)
                // 缺少所需数据时抛出对应业务异常，停止继续处理。
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED,
                        // 传入本分支使用的固定文本说明或测试载荷片段。
                        "Authentication is required.")).userId();
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 返回依据模拟物流专用权限计算当前仓库访问范围所得结果。
            return (mockLogistics ? access.findMockLogisticsScope(actor)
                    // 按当前表达式继续组合拒绝访问异常构造回调字段的逐项提取。
                    : access.findCurrentScope(actor)).orElseThrow(this::denied);
        // 将数据库或事务基础设施异常转换为本业务入口约定的依赖不可用错误。
        } catch (DataAccessException failure) {
            // 抛出业务异常，停止当前操作并让事务按异常规则回滚。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "Fulfillment authorization is temporarily unavailable.");
        }
    }

    // 在本次操作边界重新校验当前身份和对应权限，身份变化或撤权时抛错。
    public WarehouseAccessScope recheck(WarehouseAccessScope admitted) {
        // 返回在返回或写入边界重新确认身份与实时授权。
        return recheck(admitted,false);
    }

    // 在本次操作边界重新校验当前身份和对应权限，身份变化或撤权时抛错。
    public WarehouseAccessScope recheckMockLogistics(WarehouseAccessScope admitted) {
        // 返回在返回或写入边界重新确认身份与实时授权。
        return recheck(admitted,true);
    }

    // 在本次操作边界重新校验当前身份和对应权限，身份变化或撤权时抛错。
    private WarehouseAccessScope recheck(WarehouseAccessScope admitted,boolean mockLogistics) {
        // 准备当前读取或复验得到的值：按普通履约或模拟物流模式读取实时授权所得结果。
        WarehouseAccessScope current=requireScope(mockLogistics);
        // 复验后的操作者或全仓标记与入口范围不同则拒绝，防止用旧范围返回数据。
        if (!current.equals(admitted)) throw denied();
        // 返回当前读取或复验得到的值。
        return current;
    }

    // 构造固定业务说明的拒绝访问异常，避免继续处理未获授权的操作。
    private ApiException denied() {
        // 返回拒绝访问异常对象，交由调用方抛出。
        return new ApiException(ErrorCode.ACCESS_DENIED,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Current fulfillment management permission is required.");
    }
}
