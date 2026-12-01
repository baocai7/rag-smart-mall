// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ElasticsearchClient，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入ElasticsearchException，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
// 引入Refresh，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.Refresh;
// 引入VersionType，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.VersionType;
// 引入ResponseException，识别ES底层响应状态。
import org.elasticsearch.client.ResponseException;
// 引入ProductIndexDocument，用于公开商品搜索的不可变读模型，包含有效上架商品、SKU/类目摘要、聚合价格、库存提示与向量。
import com.example.smartmall.search.domain.ProductIndexDocument;
// 引入ProductIndexStore，用于支持版本防护的商品索引写入端口，区分实际应用、同版本重放和已被更新版本覆盖。
import com.example.smartmall.search.domain.ProductIndexStore;
// 引入ProductSearchIndexContract，用于商品索引的命名、代际和向量维度契约。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入IOException，识别ES客户端传输失败。
import java.io.IOException;
// 引入键值映射，用于按标识定位投影或生成结构化字段。
import java.util.Map;
// 引入JsonNode，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入ObjectMapper，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

/** Strict external versions plus durable tombstones prevent stale event resurrection. */
// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 使用严格external版本写商品文档，并读回确认；下架写持久墓碑而非物理删文档，防止迟到的旧上架事件复活。
public class ElasticsearchProductIndexStore implements ProductIndexStore {

    // 保存Elasticsearch客户端，由当前对象后续步骤读取。
    private final ElasticsearchClient client;
    // 将ObjectMapper对象作为JSON序列化与树形比较工具。
    private final ObjectMapper mapper = new ObjectMapper();

    // 注入ElasticsearchProductIndexStore所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ElasticsearchProductIndexStore(ElasticsearchClient client) {
        // 保存Elasticsearch客户端，供该对象后续业务步骤使用。
        this.client = client;
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 声明或传递contract（索引契约）、document（待写入或读回的搜索文档），保持调用参数与当前业务范围一致。
    public WriteOutcome upsert(ProductSearchIndexContract contract, ProductIndexDocument document) {
        // 在创建或访问正式商品索引前要求向量维度已经锁定。
        contract.requireProvisionable();
        // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
        if (document.embedding().size() != contract.embeddingDimensions()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Product vector dimension differs from the index contract.");
        }
        // 传递商品标识、商品或索引版本，用于当前结果组装或下一步核验。
        return write(contract, document.productId(), document.version(), ProductIndexPayload.payload(document));
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 声明或传递contract（索引契约）、productId（商品标识）、targetVersion（事件目标业务版本），保持调用参数与当前业务范围一致。
    public WriteOutcome delete(ProductSearchIndexContract contract, String productId, long targetVersion) {
        // 按服务端固定格式校验输入，禁止非规范标识或无效值进入后续查询。
        if (productId == null || !productId.matches("[1-9][0-9]*") || targetVersion < 0
                || targetVersion == Long.MAX_VALUE) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalArgumentException("Product delete identity or version is invalid.");
        }
        // 在创建或访问正式商品索引前要求向量维度已经锁定。
        contract.requireProvisionable();
        // ES physically deleted versions expire after gc_deletes. Retain an OFF_SALE
        // tombstone so any old upsert remains stale even long after a delete event.
        // 写入当前业务版本的OFF_SALE墓碑，保留版本防护，防止很久之后的旧上架事件复活商品。
        return write(contract, productId, targetVersion, Map.of(
                "productId", productId, "version", targetVersion, "status", "OFF_SALE"));
    }

    // 严格按external版本写入物理商品索引；遇409后读回区分同版本重放、已更新版本和内容冲突。
    private WriteOutcome write(ProductSearchIndexContract contract, String productId,
            // 声明或传递targetVersion（事件目标业务版本），保持调用参数与当前业务范围一致。
            long targetVersion, Map<String, Object> payload) {
        // 初始化applied为false，后续仅在对应步骤得到确认后更新。
        boolean applied = false;
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // MySQL's initial version is zero; ES external version must be >= 1.
            // 对明确物理代际写入商品载荷，后续使用external版本和读回内容确认实际结果。
            client.index(request -> request.index(contract.physicalIndexName()).id(productId)
                    // 将业务版本加1映射成ES external版本，用严格版本写入阻止旧事件覆盖新数据。
                    .version(targetVersion + 1).versionType(VersionType.External).refresh(Refresh.WaitFor)
                    // 将已构建并校验的标准载荷作为索引文档写入。
                    .document(payload));
            // 初始化applied为true，后续仅在对应步骤得到确认后更新。
            applied = true;
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        } catch (ElasticsearchException exception) {
            // 仅409允许进入版本冲突读回判定，其他响应状态立即视为写入故障。
            if (exception.status() != 409) {
                // 将当前不满足的执行前提映射为固定失败码，禁止确认成功。
                throw failure();
            }
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        } catch (IOException exception) {
            // 只有底层明确HTTP409才继续版本冲突读回；其他传输异常不能猜测写入成功。
            if (!isConflict(exception)) {
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalStateException("Product index transport failed.");
            }
        }
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 实时读取明确物理代际中的单个文档，随后按版本和载荷检查结果，索引级404仍按依赖错误处理。
            var current = client.get(request -> request.index(contract.physicalIndexName()).id(productId),
                    JsonNode.class);
            // 根据实时GET明确区分文档不存在与已有文档；不能把网络或索引级故障当作文档缺失。
            if (!current.found() || current.source() == null) {
                // 将当前不满足的执行前提映射为固定失败码，禁止确认成功。
                throw failure();
            }
            // 核验商品或索引版本、事件目标业务版本之间的约束，条件不满足时按当前分支拒绝或处理。
            if (current.version() > targetVersion + 1) {
                // ES已存在更高外部版本，本次旧写入视为过时，不覆盖最新投影也不伪造其确切确认版本。
                return WriteOutcome.STALE;
            }
            // 核验商品或索引版本、事件目标业务版本、JSON序列化与树形比较工具、来源文档或索引之间的约束，条件不满足时按当前分支拒绝或处理。
            if (current.version() == targetVersion + 1 && ProductIndexPayload.equivalent(mapper.valueToTree(payload), current.source(), false)) {
                // 版本和内容已读回一致；本次实际写入则APPLIED，否则是同版本同内容的安全重放REPLAYED。
                return applied ? WriteOutcome.APPLIED : WriteOutcome.REPLAYED;
            }
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Product index has different content at the same version.");
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        } catch (IOException | ElasticsearchException exception) {
            // 将当前不满足的执行前提映射为固定失败码，禁止确认成功。
            throw failure();
        }
    }

    // 把内部失败原因转换为可跨模块传播的固定异常或错误枚举。
    private IllegalStateException failure() {
        // Do not propagate ES request/response bodies into job errors or logs.
        // 返回IllegalStateException对象。
        return new IllegalStateException("Product index write or read-back failed.");
    }

    // 识别HTTP409版本冲突，让写入端进入读回判定而不是直接认定失败。
    private boolean isConflict(IOException exception) {
        // 返回本步骤结果：识别HTTP409版本冲突，让写入端进入读回判定而不是直接认定失败。
        return exception instanceof ResponseException response
                && response.getResponse().getStatusLine().getStatusCode() == 409;
    }
}
