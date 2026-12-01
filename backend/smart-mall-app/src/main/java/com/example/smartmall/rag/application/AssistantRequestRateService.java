// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import com.example.smartmall.auth.application.AssistantRequestFingerprintService;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.AssistantRequestRateStore;
// 引入统一业务错误，区分校验、权限、状态冲突和依赖失败。
import com.example.smartmall.shared.error.*;
// 引入统一策略配置，在检索、引用或限流边界复用参数校验。
import com.example.smartmall.shared.model.*;
// 引入主体或安全摘要能力，校验会话归属并避免保存明文凭据。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Locale;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Propagation;
// 引入事务配置，限定数据库锁、提交边界与外部调用之间的关系。
import org.springframework.transaction.annotation.Transactional;

// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 按当前登录用户或游客来源指纹扣减请求额度；限流依赖异常时拒绝放行。
public class AssistantRequestRateService implements AssistantRequestRateGate {
    // 保存现行入口请求配额提供器。
    private final AssistantRequestRateLimitsProvider limits;
    // 保存本服务使用的状态或配额存储。
    private final AssistantRequestRateStore store;
    // 保存当前登录主体提供器。
    private final CurrentPrincipalProvider principals;
    // 保存用户或游客来源的脱敏指纹生成器。
    private final AssistantRequestFingerprintService fingerprints;
    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public AssistantRequestRateService(AssistantRequestRateLimitsProvider limits, AssistantRequestRateStore store,
            CurrentPrincipalProvider principals, AssistantRequestFingerprintService fingerprints) {
        // 装配现行入口请求配额提供器、本服务使用的状态或配额存储、当前登录主体提供器、用户或游客来源的脱敏指纹生成器。
        this.limits=limits;this.store=store;this.principals=principals;this.fingerprints=fingerprints;
    }
    @Override
    // 禁止在已有数据库事务中执行本方法，避免模型或搜索调用占用事务锁。
    @Transactional(propagation=Propagation.NEVER)
    // 按当前身份指纹原子扣减入口请求额度，依赖失效时拒绝请求。
    public void check(String peerAddress) {
        try {
            // 读取当前生效的入口请求配额，作为本轮后续校验和返回的依据。
            var configured=limits.current();
            // 从当前认证上下文取得登录主体，不接受请求中自报的用户 ID。
            var actor=principals.current();
            // 为本次请求选择脱敏主体指纹及对应每小时额度。
            String fingerprint;int maximum;
            // 登录用户按有效用户 ID 计算指纹，并使用用户配额。
            if(actor.isPresent()) {
                // 将当前校验、权限或依赖失败转换为统一接口错误。
                if(actor.get().userId()<=0)throw new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.");
                // 读取不含明文身份的目录或入口指纹；当前分支已确认目标存在。
                fingerprint=fingerprints.forUser(actor.get().userId());maximum=configured.userRequestsPerHour();
            // 游客按经格式检查的来源地址计算指纹，并使用游客配额。
            } else {
                // 来源地址缺失或含不允许字符时拒绝限流检查，不使用无效共享身份。
                if(peerAddress==null || !peerAddress.matches("[A-Za-z0-9:.%_-]{1,128}"))throw unavailable();
                // 读取不含明文身份的目录或入口指纹，作为本轮后续校验和返回的依据。
                fingerprint=fingerprints.forGuestPeer(peerAddress.toLowerCase(Locale.ROOT));maximum=configured.guestRequestsPerHour();
            }
            // 指纹必须是六十四位小写十六进制摘要，否则按限流依赖不可用处理。
            if(fingerprint==null || !fingerprint.matches("[0-9a-f]{64}"))throw unavailable();
            // 原子扣减当前身份指纹的请求额度，超限由存储端明确拒绝。
            store.consume(fingerprint,maximum);
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        }catch(ApiException failure){throw failure;}
        // 收敛当前依赖或事务异常，由本分支提供明确失败或降级结果。
        catch(RuntimeException failure){throw unavailable();}
    }
    // 构建明确的依赖不可用错误或缺少资料状态，由调用方呈现降级原因。
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Assistant request rate control is temporarily unavailable.");}
}
