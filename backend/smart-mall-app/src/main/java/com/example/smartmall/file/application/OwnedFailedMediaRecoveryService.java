// 文件管理模块：用例编排与事务边界。
package com.example.smartmall.file.application;

// 引入 FailedProductMediaRepository：失败商品媒体的所有权、引用及状态检查端口。
import com.example.smartmall.file.domain.FailedProductMediaRepository;
// 引入 MinioProperties：绑定对象存储配置，给连接、写入和读取设置有限超时，并在启用时检查必需字段。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipalProvider：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 TransactionException：Spring 事务边界与隔离控制。
import org.springframework.transaction.TransactionException;
// 引入 Isolation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

// 注册由 Spring 注入的业务服务。
@Service
// 从登录身份和数据库对象路径限定恢复范围，要求显式确认并在处理后复核权限。
public class OwnedFailedMediaRecoveryService {
    // 声明或接收 principals：当前登录身份提供器。
    private final CurrentPrincipalProvider principals;
    // 声明或接收 repository：失败商品媒体所有权、引用及授权仓储。
    private final FailedProductMediaRepository repository;
    // 声明 recovery，承载当前方法或结果结构的对应业务数据。
    private final FailedProductMediaRecoveryService recovery;
    // 声明或接收 properties：模块运行配置。
    private final MinioProperties properties;
    // 构造OwnedFailedMediaRecoveryService，保存依赖或校验数据快照，供后续业务处理使用。
    public OwnedFailedMediaRecoveryService(CurrentPrincipalProvider principals,FailedProductMediaRepository repository,
            // 声明 recovery，承载当前方法或结果结构的对应业务数据。
            FailedProductMediaRecoveryService recovery,MinioProperties properties){
        // 保存构造依赖：当前登录身份提供器。
        this.principals=principals;
        // 保存构造依赖：失败商品媒体所有权、引用及授权仓储。
        this.repository=repository;
        // 保存构造依赖：recovery。
        this.recovery=recovery;
        // 保存构造依赖：模块运行配置。
        this.properties=properties;
    }
    // 使用独立短事务，READ_COMMITTED 可在复核时观察已提交的权限变化，并限制数据库操作时长。
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=10)
    // 核对当前所有者、显式确认及失败文件状态后恢复清理。
    public FailedProductMediaRecoveryService.Result recover(long fileId,boolean confirmed){
        // 根据显式确认标记判断是否进入本分支（fileId<=0||!confirmed）；条件触发则参数格式或边界不符合接口约定。
        if(fileId<=0||!confirmed)throw new ApiException(ErrorCode.VALIDATION_FAILED,"Positive fileId and explicit confirmation are required.");
        // 计算并保存 actor（当前操作身份）：actor()（当前操作身份）。
        long actor=actor();
        // 计算并保存 key（桶内对象路径）：只返回指定创建者在配置桶内的商品媒体对象路径。
        String key=repository.findOwnedKey(fileId,actor,properties.bucket()).orElse(null);
        // 根据桶内对象路径判断是否进入本分支（key==null)）。
        if(key==null){
            // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
            recheck(actor);
            // 授权范围内未找到目标。
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"File was not found.");
        }
        // 计算并保存 result（本次处理结果）：核对当前所有者、显式确认及失败文件状态后恢复清理。
        var result=recovery.recover(fileId,actor,key);
        // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        recheck(actor);
        // 返回本次处理结果。
        return result;
    }
    // 重新读取当前登录用户及数据库有效权限。
    private long actor(){
        // 建立 actor（当前操作身份）：当前登录身份提供器中的本次读取的当前状态。
        long actor=principals.current().filter(p->p.userId()>0).orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 数据库中的当前商品管理权限必须仍然有效；条件触发则当前数据库有效权限不足。
            if(!repository.canManageCatalog(actor))throw new ApiException(ErrorCode.ACCESS_DENIED,"Catalog permission is required.");
            // 返回当前操作身份。
            return actor;
        }
        // 捕获数据库或事务故障，对外转换为固定依赖不可用错误。
        catch (TransactionException exception) {
            // 依赖故障，返回固定消息避免暴露内部细节。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Catalog authorization is temporarily unavailable.");
        }
    }
    // 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
    private void recheck(long actor){
        // 重新取得的当前身份必须等于本次原始操作身份；条件触发则当前数据库有效权限不足。
        if(actor()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Catalog permission is required.");
    }
}
