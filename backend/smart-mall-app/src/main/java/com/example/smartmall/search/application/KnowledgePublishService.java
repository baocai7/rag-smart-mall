// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入KnowledgeIndexSnapshot，用于代表一个完整知识版本的不可变快照，要求分块来自同一来源和版本，序号连续且唯一。
import com.example.smartmall.search.domain.KnowledgeIndexSnapshot;
// 引入KnowledgeIndexStore，用于知识物理索引的完整版本写入与读回验证端口。
import com.example.smartmall.search.domain.KnowledgeIndexStore;
// 引入KnowledgeSearchIndexContract，用于约束知识索引命名空间、版本、向量维度与分词器，派生物理索引名和统一读别名。
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
// 引入KnowledgeSearchIndexProvisioner，用于创建并核验知识索引mapping，安全建立或切换知识读别名。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;

/** Publish gate: read-back verification must pass immediately before alias switching. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 再次核验完整知识快照后切换知识读别名，返回实际发布的索引、版本与分块数量。
public class KnowledgePublishService {

    // 保存物理索引和读别名管理服务，由当前对象后续步骤读取。
    private final KnowledgeSearchIndexProvisioner provisioner;
    // 保存当前索引读写端口，由当前对象后续步骤读取。
    private final KnowledgeIndexStore store;

    // 注入KnowledgePublishService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public KnowledgePublishService(KnowledgeSearchIndexProvisioner provisioner, KnowledgeIndexStore store) {
        // 保存物理索引和读别名管理服务，供该对象后续业务步骤使用。
        this.provisioner = provisioner;
        // 保存当前索引读写端口，供该对象后续业务步骤使用。
        this.store = store;
    }

    // 在再次读回验证完整快照后发布知识索引别名。
    public PublishedKnowledge publishVerified(KnowledgeSearchIndexContract contract,
            // 声明或传递snapshot（已验证目录或知识快照），保持调用参数与当前业务范围一致。
            KnowledgeIndexSnapshot snapshot, String previousPhysicalIndex) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (contract == null || snapshot == null) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge publish contract and snapshot are required.");
        }
        // 核验索引契约、物理索引和读别名管理服务之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!contract.equals(provisioner.configuredContract())) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge publish contract is not the configured contract.");
        }
        // 独立读回核验完整知识版本的数量、哈希、出处和向量，不能仅依赖批量写入返回。
        store.verify(contract, snapshot);
        // 取得switched：在同一次别名更新中移除旧索引并加入新索引，调用前必须完成内容验证。
        var switched = provisioner.switchReadAlias(previousPhysicalIndex);
        // 返回PublishedKnowledge对象。
        return new PublishedKnowledge(switched.readAlias(), switched.physicalIndexName(), snapshot.versionId(),
                // 传递完整知识版本分块列表、每页条数，用于当前结果组装或下一步核验。
                snapshot.documents().size());
    }

    // 已完成知识读别名发布的索引、版本和分块数量。
    public record PublishedKnowledge(String readAlias, String physicalIndex, String versionId, int chunkCount) { }
}
