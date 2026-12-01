// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.ProductCleanupExecutor;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.ProductPublicationExecutor;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.application.ProductRebuildExecutor;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexInventory;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.ElasticsearchProductIndexRemoval;
// 引入商品索引、任务租约与发布维护相关类型，供当前集成场景装配与验证。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
// 引入模型调用预算与状态相关类型，供当前集成场景装配与验证。
import com.example.smartmall.shared.model.ModelCallBudgetStatusPort;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.HttpResponse;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.Map;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.atomic.AtomicInteger;
// 引入 Java 测试集合、标识与参数组织工具。
import java.util.function.BooleanSupplier;
// 引入 Spring 测试或基础设施类型，装配本场景的应用依赖。
import org.springframework.context.ApplicationContext;
// 引入 Spring 数据库 SQL 操作支持。
import org.springframework.jdbc.core.JdbcTemplate;

// 定义单商品修复 HTTP 测试及其最终授权复查变体共用的宿主能力。
/** Shared surface for repair workflow HTTP IT and its actor-final-authority twin. */
// 为单商品索引修复场景共享依赖接口定义可复用的宿主能力，避免共享场景依赖某个具体测试类。
interface ProductRepairWorkflowHost {
    // 提供场景共用的 JSON 编解码器。
    ObjectMapper mapper();
    // 提供向量调用计数器或合成向量客户端。
    AtomicInteger embeddings();
    // 返回本场景专用的资源命名空间。
    String ns();
    // 返回重建或修复业务接口基础路径。
    String basePath();
    // 返回索引清理业务接口路径。
    String cleanupPath();
    // 提供核对数据库事实的 JDBC 模板。
    JdbcTemplate jdbc();
    // 提供真实测试 Elasticsearch 客户端。
    ElasticsearchClient es();
    // 提供模型预算状态查询端口。
    ModelCallBudgetStatusPort budget();
    // 提供运行场景的 Spring 应用上下文。
    ApplicationContext context();
    // 提供商品索引初始化与契约管理器。
    ProductSearchIndexProvisioner productIndexes();
    // 提供索引实时元数据读取器。
    ElasticsearchProductIndexInventory indexInventory();
    // 提供清理任务执行器。
    ProductCleanupExecutor cleanupExecutor();
    // 提供远程物理索引删除端口。
    ElasticsearchProductIndexRemoval cleanupRemoval();
    // 提供重建任务执行器。
    ProductRebuildExecutor rebuildExecutor();
    // 提供索引发布执行器。
    ProductPublicationExecutor publicationExecutor();
    // 核对读别名确实指向指定物理代际。
    // 参数 generation：待观察或操作的索引代际。
    void aliasIs(int generation) throws Exception;
    // 在有限等待时间内等待指定条件或并发屏障，超时使测试失败。
    // 参数 name：验收步骤名称；condition：有界轮询所等待的业务条件。
    void await(String name, BooleanSupplier condition) throws Exception;
    // 按给定名称、身份和预期状态发送请求，并检查响应，保留可核对的验收结果。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；cookie：游客会话 Cookie，空值表示不携带游客凭证；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    HttpResponse<String> call(String name, String method, String path, String token, String cookie, Object body, int status) throws Exception;
    // 原样发送 JSON 文本，以覆盖格式错误、额外字段等输入边界。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    HttpResponse<String> raw(String name, String method, String path, String token, String body, int status) throws Exception;
    // 发送业务请求并解析统一响应中的 JSON 数据。
    // 参数 name：验收步骤名称；method：本次 HTTP 方法；path：相对于 API 前缀的资源路径；token：当前身份的 Bearer 令牌，空值表示匿名；cookie：游客会话 Cookie，空值表示不携带游客凭证；body：业务请求体或待解析响应正文；status：预期 HTTP 状态码。
    JsonNode json(String name, String method, String path, String token, String cookie, Object body, int status) throws Exception;
    // 解析统一响应包并返回 data 业务节点。
    // 参数 response：实际 HTTP 响应。
    JsonNode data(HttpResponse<String> response) throws Exception;
    // 读取或断言业务状态，验证操作的实际流转。
    // 参数 id：当前操作的业务主键。
    String status(String id);
    // 构造发布请求，绑定任务预览中的代际与契约信息。
    // 参数 job：索引任务标识或任务记录。
    Map<String, Object> publication(JsonNode job);
    // 向指定测试代际写入特定版本内容，模拟索引漂移。
    // 参数 generation：待观察或操作的索引代际；id：当前操作的业务主键；version：预期业务版本或配置版本；payload：待写入的商品索引字段映射。
    void overwrite(int generation, String id, long version, Map<String, Object> payload) throws Exception;
    // 提供当前测试部署的索引命名空间。
    String deploymentNamespace();
    // 提供本场景管理员数据库主键。
    long adminUserId();
    // 提供本场景运营人员数据库主键。
    long operatorUserId();
    // 撤销操作者当前的索引维护权限。
    void revokeMaintenance();
    // 恢复操作者的索引维护权限，供人工重新授权场景使用。
    void restoreMaintenance();
}
