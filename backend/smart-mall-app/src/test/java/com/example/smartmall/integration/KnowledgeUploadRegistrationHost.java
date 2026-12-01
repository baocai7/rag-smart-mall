package com.example.smartmall.integration;

// 引入 JdbcKnowledgeUploadCleanupRepository，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.file.infrastructure.JdbcKnowledgeUploadCleanupRepository;
// 引入 MinioObjectStorage，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.file.infrastructure.storage.MinioObjectStorage;
// 引入 MinioPrivateObjectPresence，使用真实基础设施实现或在其边界注入故障。
import com.example.smartmall.file.infrastructure.storage.MinioPrivateObjectPresence;
// 引入模型调用预算状态端口，供本集成场景调用或断言。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
// 编解码请求、响应、事件载荷和测试报告 JSON。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 MinioClient，为本场景提供所需的运行或测试能力。
import io.minio.MinioClient;
// 构造指向随机端口的本地 HTTP 地址。
import java.net.URI;
// 通过真实 HTTP 连接调用被测应用或模拟服务商。
import java.net.http.HttpClient;
// 读取 HTTP 状态、响应头和正文。
import java.net.http.HttpResponse;
// 直接准备数据库夹具并读取实际落库结果。
import org.springframework.jdbc.core.JdbcTemplate;
// 控制真实事务，验证提交、回滚和提交确认异常。
import org.springframework.transaction.PlatformTransactionManager;

/** Shared surface for knowledge upload registration HTTP IT and its actor-final-authority twin. */
// 声明测试辅助契约，复用宿主的依赖、参与者身份与数据库观测能力。
interface KnowledgeUploadRegistrationHost {
    // 提供宿主测试的 JSON 编解码器，供共享场景复用。
    ObjectMapper mapper();
    // 提供本场景的合成存储桶名称，供对象读写和计数。
    String bucket();
    // 提供测试对象存储的占位访问标识。
    String access();
    // 提供测试对象存储的占位密钥。
    String secret();
    // 提供合成测试账号的固定密码。
    String password();
    // 提供登记边界的故障注入标识。
    String registrationGate();
    // 提供清理边界的故障注入标识。
    String cleanupGate();
    // 提供宿主的数据库访问器，供共享场景核对数据库事实。
    JdbcTemplate jdbc();
    // 提供宿主的 HTTP 客户端，供共享场景发送真实接口请求。
    HttpClient http();
    // 把相对接口路径拼接到应用随机端口和 API 前缀，生成请求地址。 参数依次提供业务接口路径。
    URI uri(String path);
    // 提供连接测试 MinIO 的客户端，供对象存在性和内容检查。
    MinioClient minio();
    // 提供模型预算状态端口，供场景验证本链路未消耗模型预算。
    ModelCallBudgetStatusPort budget();
    // 提供可推进的测试时钟，无需实际等待即可验证清理期限。
    KnowledgeUploadTestClock cleanupClock();
    // 提供知识上传清理仓储，供共享场景验证清理状态。
    JdbcKnowledgeUploadCleanupRepository cleanups();
    // 提供私有对象存储适配器，供上传与读取测试使用。
    MinioObjectStorage objects();
    // 提供私有对象存在性检查能力，供不确定上传结果对账。
    MinioPrivateObjectPresence presence();
    // 提供宿主事务管理器，供共享场景控制真实提交与回滚。
    PlatformTransactionManager transactions();
    // 提供运营用户的测试身份，供知识管理请求使用。
    String operator();
    // 提供管理员测试身份，供管理端请求使用。
    String admin();
    // 提供客服测试身份，供授权差异检查使用。
    String service();
    // 返回当前场景的知识源标识，将上传版本绑定到同一知识源。
    long source();
    // 提供运营用户数据库主键，供权限撤销和审计断言使用。
    long operatorUserId();
    // 提供宿主应用的随机 HTTP 端口。
    int port();
    // 在数据库中撤销被测参与者的授权，用于确认旧 JWT 不能保留已失效权限。
    void revoke();
    // 恢复本场景撤销的数据库授权，让后续恢复路径可以继续验证。
    void restore();
    // 统计测试存储桶中的对象，核对已登记对象保留和孤儿清理结果。
    int objectCount() throws Exception;
    // 统计知识版本登记记录，核对对象上传后的数据库提交结果。
    int registrations();
    // 统计知识版本接收审计，验证文件登记和审计提交的一致性。
    int receiptAudits();
}
