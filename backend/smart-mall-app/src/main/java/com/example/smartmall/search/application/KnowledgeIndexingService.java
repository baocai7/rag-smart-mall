// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入KnowledgeIndexDocument，用于知识分块的不可变ES载荷，校验来源、版本、页码、正文哈希和非零有限向量，文档ID由版本与分块序号构成。
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
// 引入KnowledgeIndexSnapshot，用于代表一个完整知识版本的不可变快照，要求分块来自同一来源和版本，序号连续且唯一。
import com.example.smartmall.search.domain.KnowledgeIndexSnapshot;
// 引入KnowledgeIndexStore，用于知识物理索引的完整版本写入与读回验证端口。
import com.example.smartmall.search.domain.KnowledgeIndexStore;
// 引入KnowledgeSearchIndexProvisioner，用于创建并核验知识索引mapping，安全建立或切换知识读别名。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;

/** Internal indexing boundary. Verification is mandatory; publishing is a separate workflow. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 写入完整知识版本快照并读回核验分块；此阶段只确认物理索引内容，不负责发布读别名。
public class KnowledgeIndexingService {

    // 保存物理索引和读别名管理服务，由当前对象后续步骤读取。
    private final KnowledgeSearchIndexProvisioner provisioner;
    // 保存当前索引读写端口，由当前对象后续步骤读取。
    private final KnowledgeIndexStore store;

    // 注入KnowledgeIndexingService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public KnowledgeIndexingService(KnowledgeSearchIndexProvisioner provisioner, KnowledgeIndexStore store) {
        // 保存物理索引和读别名管理服务，供该对象后续业务步骤使用。
        this.provisioner = provisioner;
        // 保存当前索引读写端口，供该对象后续业务步骤使用。
        this.store = store;
    }

    // 将完整知识版本写入物理索引并读回核验，不在此阶段切换读别名。
    public VerifiedWrite writeAndVerify(List<KnowledgeIndexDocument> documents) {
        // 将代表一个完整知识版本的不可变快照对象作为已验证目录或知识快照。
        var snapshot = new KnowledgeIndexSnapshot(documents);
        // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
        var configured = provisioner.configuredContract();
        // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
        if (snapshot.documents().stream().anyMatch(document ->
                // 传递查询或文档向量、每页条数、索引向量维度，用于当前结果组装或下一步核验。
                document.embedding().size() != configured.embeddingDimensions())) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge snapshot vector dimension differs from the index contract.");
        }
        // 取得索引契约：确保物理索引存在且mapping符合当前契约；已有字段不兼容时拒绝原地变更。
        var contract = provisioner.provision();
        // 把完整知识快照写入明确物理索引，写入成功后仍须进行独立读回核验。
        store.write(contract, snapshot);
        // 独立读回核验完整知识版本的数量、哈希、出处和向量，不能仅依赖批量写入返回。
        store.verify(contract, snapshot);
        // 返回VerifiedWrite对象。
        return new VerifiedWrite(contract.physicalIndexName(), snapshot.versionId(), documents.size());
    }

    // 已经写入并核验的索引版本或商品版本确认信息。
    public record VerifiedWrite(String physicalIndex, String versionId, int chunkCount) { }
}
