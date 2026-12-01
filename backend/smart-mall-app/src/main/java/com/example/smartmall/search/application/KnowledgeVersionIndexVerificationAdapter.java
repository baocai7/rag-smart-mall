// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入ElasticsearchClient，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入ElasticsearchException，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
// 引入KnowledgeIndexDocument，用于知识分块的不可变ES载荷，校验来源、版本、页码、正文哈希和非零有限向量，文档ID由版本与分块序号构成。
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
// 引入KnowledgeSearchIndexProvisioner，用于创建并核验知识索引mapping，安全建立或切换知识读别名。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
// 引入KnowledgeChunkProvenance，通过跨模块端口传递知识写入/验证结果及来源信息。
import com.example.smartmall.shared.indexing.KnowledgeChunkProvenance;
// 引入KnowledgeVersionIndexVerificationPort，通过跨模块端口传递知识写入/验证结果及来源信息。
import com.example.smartmall.shared.indexing.KnowledgeVersionIndexVerificationPort;
// 引入JsonNode，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入IOException，识别ES客户端传输失败。
import java.io.IOException;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入集合，用于唯一性检查或固定值白名单。
import java.util.Set;
// 引入ResourceNotFoundException，访问物理索引、mapping和别名管理能力。
import org.springframework.data.elasticsearch.ResourceNotFoundException;
// 引入ElasticsearchOperations，访问物理索引、mapping和别名管理能力。
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
// 引入IndexCoordinates，访问物理索引、mapping和别名管理能力。
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;

// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 在知识激活前核验读别名、版本分块数量、正文哈希、来源页码和向量有效性，避免仅凭写入成功就认定可检索。
public class KnowledgeVersionIndexVerificationAdapter implements KnowledgeVersionIndexVerificationPort {
    // 保存Elasticsearch客户端，由当前对象后续步骤读取。
    private final ElasticsearchClient client;
    // 保存Spring Data索引管理接口，由当前对象后续步骤读取。
    private final ElasticsearchOperations operations;
    // 保存物理索引和读别名管理服务，由当前对象后续步骤读取。
    private final KnowledgeSearchIndexProvisioner provisioner;

    // 注入KnowledgeVersionIndexVerificationAdapter所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public KnowledgeVersionIndexVerificationAdapter(ElasticsearchClient client,
            // 声明或传递operations（Spring Data索引管理接口）、provisioner（物理索引和读别名管理服务），保持调用参数与当前业务范围一致。
            ElasticsearchOperations operations, KnowledgeSearchIndexProvisioner provisioner) {
        // 保存Elasticsearch客户端，供该对象后续业务步骤使用。
        this.client = client;
        // 保存Spring Data索引管理接口，供该对象后续业务步骤使用。
        this.operations = operations;
        // 保存物理索引和读别名管理服务，供该对象后续业务步骤使用。
        this.provisioner = provisioner;
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 知识激活前检查读别名、版本分块数量与登记出处，逐条核验正文哈希、页码和向量有效性。
    public boolean verify(String sourceId, String versionId, int indexVersion, List<KnowledgeChunkProvenance> chunks) {
        // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
        var contract = provisioner.configuredContract();
        // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
        if (contract.version() != indexVersion || chunks.isEmpty() || chunks.size() > 10_000) return false;
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 取得本次明确物理索引的管理句柄，用于核验存在性、mapping或读别名。
            var aliases = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()))
                    // 读取当前读别名的真实绑定，检查唯一指向及发布状态。
                    .getAliases(contract.readAlias());
            // 先区分缺失值与已提供值，仅对已提供的可选条件执行后续处理。
            if (aliases == null || !aliases.keySet().equals(Set.of(contract.physicalIndexName()))) return false;
            // 按明确知识版本统计分块总数，校验是否与完整版本快照一致。
            var count = client.count(request -> request.index(contract.readAlias()).query(query -> query
                    .term(term -> term.field("versionId").value(versionId))));
            // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
            if (count.count() != chunks.size()) return false;
            // 按固定批大小分段处理完整知识快照，控制一次ES请求的文档数量。
            for (int from = 0; from < chunks.size(); from += 100) {
                // 计算并保存本次有界批次，供当前步骤的后续校验或结果组装使用。
                var batch = chunks.subList(from, Math.min(from + 100, chunks.size()));
                // 按当前有界批次文档ID批量实时读回，逐项核验返回位置、标识及内容。
                var response = client.mget(request -> request.index(contract.readAlias())
                        // 把当前集合逐项转换为当前步骤所需的结果投影，保持输入顺序。
                        .ids(batch.stream().map(KnowledgeChunkProvenance::documentId).toList()), JsonNode.class);
                // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
                if (response.docs().size() != batch.size()) return false;
                // 按原有顺序逐项处理，保留批次对应关系或从1开始的排名。
                for (int i = 0; i < batch.size(); i++) {
                    // 根据当前标识或批次位置取得item，供资格或一致性核验。
                    var item = response.docs().get(i);
                    // 根据当前标识或批次位置取得预期字段值或文档，供资格或一致性核验。
                    var expected = batch.get(i);
                    // 根据实时GET明确区分文档不存在与已有文档；不能把网络或索引级故障当作文档缺失。
                    if (!item.isResult() || !item.result().found()
                            || !expected.documentId().equals(item.result().id())
                            || !matches(item.result().source(), expected, sourceId, versionId,
                                    // 传递索引向量维度，用于当前结果组装或下一步核验。
                                    contract.embeddingDimensions())) return false;
                }
            }
            // 返回肯定结果。
            return true;
        // 索引或别名缺失时按当前步骤的缺失规则处理，不误当作已经发布。
        } catch (ResourceNotFoundException exception) {
            // 返回否定结果。
            return false;
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        } catch (ElasticsearchException exception) {
            // 仅404表示目标不存在；其他ES错误仍是依赖故障。
            if (exception.status() == 404) return false;
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw unavailable();
        // 数据库访问或事务失败时停止确认，向上层返回固定依赖不可用错误。
        } catch (IOException | org.springframework.dao.DataAccessException exception) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw unavailable();
        }
    }

    // 校验实际分块内容、来源、哈希、页码及向量与预期数据一致。
    private boolean matches(JsonNode actual, KnowledgeChunkProvenance expected,
            // 声明或传递sourceId（知识来源标识）、versionId（知识版本标识）、dimensions（向量维度），保持调用参数与当前业务范围一致。
            String sourceId, String versionId, int dimensions) {
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if (actual == null || !actual.isObject()
                || !expected.documentId().equals(actual.path("chunkId").asText())
                || !sourceId.equals(actual.path("sourceId").asText())
                || !versionId.equals(actual.path("versionId").asText())
                || !expected.contentHash().equals(actual.path("contentHash").asText())
                || !actual.path("content").isTextual()
                || !expected.contentHash().equals(KnowledgeIndexDocument.sha256(actual.path("content").textValue()))
                || !page(expected.pageFrom(), actual.get("pageFrom"))
                || !page(expected.pageTo(), actual.get("pageTo"))) return false;
        // 计算并保存查询或文档向量，供当前步骤的后续校验或结果组装使用。
        var vector = actual.path("embedding");
        // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
        if (!vector.isArray() || vector.size() != dimensions) return false;
        // 初始化nonZero为false，后续仅在对应步骤得到确认后更新。
        boolean nonZero = false;
        // 遍历向量元素，逐项处理并保持当前批次的业务约束。
        for (var value : vector) {
            // 拒绝NaN、无穷大及超出float32表示范围的分数或向量数值。
            if (!value.isNumber() || !Double.isFinite(value.doubleValue())
                    || !Float.isFinite(value.floatValue())) return false;
            // 累计是否至少存在一个float32精度下非零元素，保证余弦向量可用。
            nonZero |= value.floatValue() != 0;
        }
        // 返回nonZero。
        return nonZero;
    }

    // 比较可选页码，允许双方同时为空，其余情况必须是相同整数。
    private boolean page(Integer expected, JsonNode actual) {
        // 返回本步骤结果：比较可选页码，允许双方同时为空，其余情况必须是相同整数。
        return expected == null ? actual == null || actual.isNull()
                : actual != null && actual.isIntegralNumber() && actual.canConvertToInt()
                    && actual.intValue() == expected;
    }

    // 构造当前依赖不可用的固定异常，避免透传内部存储或网络信息。
    private IllegalStateException unavailable() {
        // 返回IllegalStateException对象。
        return new IllegalStateException("Knowledge publication index verification is temporarily unavailable.");
    }
}
