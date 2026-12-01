// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ElasticsearchClient，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入BulkRequest，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch.core.BulkRequest;
// 引入ElasticsearchException，构造ES类型化请求并读取响应。
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
// 引入KnowledgeIndexDocument，用于知识分块的不可变ES载荷，校验来源、版本、页码、正文哈希和非零有限向量，文档ID由版本与分块序号构成。
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
// 引入KnowledgeIndexSnapshot，用于代表一个完整知识版本的不可变快照，要求分块来自同一来源和版本，序号连续且唯一。
import com.example.smartmall.search.domain.KnowledgeIndexSnapshot;
// 引入KnowledgeIndexStore，用于知识物理索引的完整版本写入与读回验证端口。
import com.example.smartmall.search.domain.KnowledgeIndexStore;
// 引入KnowledgeSearchIndexContract，用于约束知识索引命名空间、版本、向量维度与分词器，派生物理索引名和统一读别名。
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
// 引入JsonNode，解析、序列化或逐字段核验JSON数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入IOException，识别ES客户端传输失败。
import java.io.IOException;
// 引入保留插入顺序的映射，构建稳定JSON载荷。
import java.util.LinkedHashMap;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入键值映射，用于按标识定位投影或生成结构化字段。
import java.util.Map;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

/** Create-only writes make retries safe; conflicts are accepted only after read-back verification. */
// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 分批以create语义写知识分块，仅允许新建成功或版本重放冲突；完成后按数量、正文、哈希、出处和向量逐条读回核验。
public class ElasticsearchKnowledgeIndexStore implements KnowledgeIndexStore {

    // 每次批量写入或核验最多100个知识分块。
    private static final int BATCH_SIZE = 100;
    // 保存Elasticsearch客户端，由当前对象后续步骤读取。
    private final ElasticsearchClient client;

    // 注入ElasticsearchKnowledgeIndexStore所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ElasticsearchKnowledgeIndexStore(ElasticsearchClient client) { this.client = client; }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 按每批100条使用create写入知识分块，仅接受201成功或409重放；之后仍需完整读回验证。
    public void write(KnowledgeSearchIndexContract contract, KnowledgeIndexSnapshot snapshot) {
        // 检查当前快照每个分块的向量长度与索引契约一致。
        validateDimensions(contract, snapshot);
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 按固定批大小分段处理完整知识快照，控制一次ES请求的文档数量。
            for (int from = 0; from < snapshot.documents().size(); from += BATCH_SIZE) {
                // 计算并保存本次有界批次，供当前步骤的后续校验或结果组装使用。
                List<KnowledgeIndexDocument> batch = snapshot.documents().subList(from,
                        // 传递完整知识版本分块列表、每页条数，用于当前结果组装或下一步核验。
                        Math.min(from + BATCH_SIZE, snapshot.documents().size()));
                // 将Builder对象作为request。
                var request = new BulkRequest.Builder().index(contract.physicalIndexName());
                // 遍历本批任务或文档，逐项处理并保持当前批次的业务约束。
                for (var document : batch) {
                    // 使用create操作和稳定分块文档ID，重复写入不得覆盖已经存在的知识内容。
                    request.operations(operation -> operation.create(create -> create
                            // 将已构建并校验的标准载荷作为索引文档写入。
                            .id(document.documentId()).document(payload(document))));
                }
                // 发送当前有界知识批次，并随后核对每个返回条目的ID、数量和状态。
                var response = client.bulk(request.build());
                // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
                if (response.items().size() != batch.size()) { throw failure("bulk item count"); }
                // 按原有顺序逐项处理，保留批次对应关系或从1开始的排名。
                for (int i = 0; i < batch.size(); i++) {
                    // 根据当前标识或批次位置取得item，供资格或一致性核验。
                    var item = response.items().get(i);
                    // 仅409允许进入版本冲突读回判定，其他响应状态立即视为写入故障。
                    if (!batch.get(i).documentId().equals(item.id())
                            || (item.status() != 201 && item.status() != 409)) {
                        // 将当前不满足的执行前提映射为固定失败码，禁止确认成功。
                        throw failure("bulk item rejected");
                    }
                }
            }
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        } catch (IOException | ElasticsearchException exception) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw failure("transport unavailable");
        }
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 刷新后按知识版本核对分块总量，再批量读回每块的正文、哈希、出处和向量。
    public void verify(KnowledgeSearchIndexContract contract, KnowledgeIndexSnapshot snapshot) {
        // 检查当前快照每个分块的向量长度与索引契约一致。
        validateDimensions(contract, snapshot);
        // 取得目标索引契约：按部署前缀和版本号推导物理索引名称。
        String index = contract.physicalIndexName();
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 先刷新目标索引，使随后按知识版本统计的分块数能够反映已经写入的完整快照。
            client.indices().refresh(request -> request.index(index));
            // 按明确知识版本统计分块总数，校验是否与完整版本快照一致。
            var count = client.count(request -> request.index(index).query(query -> query
                    .term(term -> term.field("versionId").value(snapshot.versionId()))));
            // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
            if (count.count() != snapshot.documents().size()) { throw failure("version chunk count"); }
            // 按固定批大小分段处理完整知识快照，控制一次ES请求的文档数量。
            for (int from = 0; from < snapshot.documents().size(); from += BATCH_SIZE) {
                // 计算并保存本次有界批次，供当前步骤的后续校验或结果组装使用。
                var batch = snapshot.documents().subList(from,
                        // 传递完整知识版本分块列表、每页条数，用于当前结果组装或下一步核验。
                        Math.min(from + BATCH_SIZE, snapshot.documents().size()));
                // 按当前有界批次文档ID批量实时读回，逐项核验返回位置、标识及内容。
                var response = client.mget(request -> request.index(index).ids(batch.stream()
                        // 把当前集合逐项转换为当前步骤所需的结果投影，保持输入顺序。
                        .map(KnowledgeIndexDocument::documentId).toList()), JsonNode.class);
                // 核对数量、唯一性和集合边界，避免部分结果、重复命中或计数不一致被当作完整结果。
                if (response.docs().size() != batch.size()) { throw failure("read-back item count"); }
                // 按原有顺序逐项处理，保留批次对应关系或从1开始的排名。
                for (int i = 0; i < batch.size(); i++) {
                    // 根据当前标识或批次位置取得item，供资格或一致性核验。
                    var item = response.docs().get(i);
                    // 根据当前标识或批次位置取得预期字段值或文档，供资格或一致性核验。
                    var expected = batch.get(i);
                    // 根据实时GET明确区分文档不存在与已有文档；不能把网络或索引级故障当作文档缺失。
                    if (!item.isResult() || !item.result().found()
                            || !expected.documentId().equals(item.result().id())
                            || !matches(expected, item.result().source())) {
                        // 将当前不满足的执行前提映射为固定失败码，禁止确认成功。
                        throw failure("read-back hash, provenance or vector");
                    }
                }
            }
        // 捕获ES传输或服务端错误，以固定错误边界隔离底层请求和响应内容。
        } catch (IOException | ElasticsearchException exception) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw failure("transport unavailable");
        }
    }

    // 校验实际分块内容、来源、哈希、页码及向量与预期数据一致。
    private boolean matches(KnowledgeIndexDocument expected, JsonNode actual) {
        // 先区分缺失值与已提供值，仅对已提供的可选条件执行后续处理。
        if (actual == null || !actual.isObject()) { return false; }
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if (!expected.documentId().equals(actual.path("chunkId").asText())
                || !expected.sourceId().equals(actual.path("sourceId").asText())
                || !expected.versionId().equals(actual.path("versionId").asText())
                || !optionalText(expected.productId(), actual.get("productId"))
                || !optionalInteger(expected.pageFrom(), actual.get("pageFrom"))
                || !optionalInteger(expected.pageTo(), actual.get("pageTo"))
                || !expected.content().equals(actual.path("content").asText())
                || !expected.contentHash().equals(actual.path("contentHash").asText())
                || !expected.contentHash().equals(KnowledgeIndexDocument.sha256(actual.path("content").asText()))) {
            // 返回否定结果。
            return false;
        }
        // 计算并保存查询或文档向量，供当前步骤的后续校验或结果组装使用。
        JsonNode vector = actual.path("embedding");
        // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
        if (!vector.isArray() || vector.size() != expected.embedding().size()) { return false; }
        // 按原有顺序逐项处理，保留批次对应关系或从1开始的排名。
        for (int i = 0; i < vector.size(); i++) {
            // 检查向量元素有限、可表示为float32且不全为零，保证余弦检索输入有效。
            if (!vector.get(i).isNumber() || !Double.isFinite(vector.get(i).doubleValue())
                    || Double.compare(vector.get(i).doubleValue(), expected.embedding().get(i)) != 0) {
                // 返回否定结果。
                return false;
            }
        }
        // 返回肯定结果。
        return true;
    }

    // 按可选文本规则处理JSON缺失值和空值。
    private boolean optionalText(String expected, JsonNode actual) {
        // 返回本步骤结果：按可选文本规则处理JSON缺失值和空值。
        return expected == null ? actual == null || actual.isNull()
                : actual != null && actual.isTextual() && expected.equals(actual.textValue());
    }

    // 读取或比较可空页码，严格区分缺失值和整数值。
    private boolean optionalInteger(Integer expected, JsonNode actual) {
        // 返回本步骤结果：读取或比较可空页码，严格区分缺失值和整数值。
        return expected == null ? actual == null || actual.isNull()
                : actual != null && actual.isIntegralNumber() && actual.canConvertToInt()
                    && expected == actual.intValue();
    }

    // 声明或传递document（待写入或读回的搜索文档），保持调用参数与当前业务范围一致。
    private Map<String, Object> payload(KnowledgeIndexDocument document) {
        // 建立当前业务处理结果，按业务标识或字段名归并后续数据。
        Map<String, Object> result = new LinkedHashMap<>();
        // 将知识分块文档标识写入当前业务处理结果的chunkId字段，保持输出结构与既定契约一致。
        result.put("chunkId", document.documentId());
        // 将知识来源标识写入当前业务处理结果的sourceId字段，保持输出结构与既定契约一致。
        result.put("sourceId", document.sourceId());
        // 将知识版本标识写入当前业务处理结果的versionId字段，保持输出结构与既定契约一致。
        result.put("versionId", document.versionId());
        // 已提供商品标识时才执行该可选分支，不把缺省值当作有效条件。
        if (document.productId() != null) { result.put("productId", document.productId()); }
        // 已提供来源起始页码时才执行该可选分支，不把缺省值当作有效条件。
        if (document.pageFrom() != null) {
            // 将来源起始页码写入当前业务处理结果的pageFrom字段，保持输出结构与既定契约一致。
            result.put("pageFrom", document.pageFrom());
            // 将来源终止页码写入当前业务处理结果的pageTo字段，保持输出结构与既定契约一致。
            result.put("pageTo", document.pageTo());
        }
        // 将正文SHA-256哈希写入当前业务处理结果的contentHash字段，保持输出结构与既定契约一致。
        result.put("contentHash", document.contentHash());
        // 将知识正文写入当前业务处理结果的content字段，保持输出结构与既定契约一致。
        result.put("content", document.content());
        // 将查询或文档向量写入当前业务处理结果的embedding字段，保持输出结构与既定契约一致。
        result.put("embedding", document.embedding());
        // 返回当前业务处理结果。
        return result;
    }

    // 检查当前快照每个分块的向量长度与索引契约一致。
    private void validateDimensions(KnowledgeSearchIndexContract contract, KnowledgeIndexSnapshot snapshot) {
        // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
        if (snapshot.documents().stream().anyMatch(document ->
                // 传递查询或文档向量、每页条数、索引向量维度，用于当前结果组装或下一步核验。
                document.embedding().size() != contract.embeddingDimensions())) {
            // 将当前不满足的执行前提映射为固定失败码，禁止确认成功。
            throw failure("vector dimension");
        }
    }

    // 把内部失败原因转换为可跨模块传播的固定异常或错误枚举。
    private IllegalStateException failure(String reason) {
        // 返回IllegalStateException对象。
        return new IllegalStateException("Knowledge index verification/write failed: " + reason + ".");
    }
}
