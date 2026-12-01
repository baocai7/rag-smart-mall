// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入KnowledgeIndexDocument，用于知识分块的不可变ES载荷，校验来源、版本、页码、正文哈希和非零有限向量，文档ID由版本与分块序号构成。
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
// 引入KnowledgeIndexWritePort，通过跨模块端口传递知识写入/验证结果及来源信息。
import com.example.smartmall.shared.indexing.KnowledgeIndexWritePort;
// 引入KnowledgeIndexWriteRequest，通过跨模块端口传递知识写入/验证结果及来源信息。
import com.example.smartmall.shared.indexing.KnowledgeIndexWriteRequest;
// 引入KnowledgeIndexWriteResult，通过跨模块端口传递知识写入/验证结果及来源信息。
import com.example.smartmall.shared.indexing.KnowledgeIndexWriteResult;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;

/** Adapts the neutral worker port to the search module's ES document contract. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 把跨模块的知识分块写入请求转换成不可变搜索文档，返回批量写入和读回验证后的版本信息。
public class KnowledgeIndexWriteAdapter implements KnowledgeIndexWritePort {

    // 保存indexingService，由当前对象后续步骤读取。
    private final KnowledgeIndexingService indexingService;

    // 注入KnowledgeIndexWriteAdapter所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public KnowledgeIndexWriteAdapter(KnowledgeIndexingService indexingService) {
        // 保存indexingService，供该对象后续业务步骤使用。
        this.indexingService = indexingService;
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 将跨模块分块请求转换为搜索文档，写入并核验后返回实际索引信息。
    public KnowledgeIndexWriteResult writeAndVerifyKnowledge(List<KnowledgeIndexWriteRequest> requests) {
        // 计算完整知识版本分块列表：按当前业务规则转换并收集候选，保持排名和窗口边界。
        List<KnowledgeIndexDocument> documents = requests.stream()
                // 从当前候选提取知识来源标识、知识版本标识并转换为下一步需要的模型。
                .map(request -> new KnowledgeIndexDocument(request.sourceId(), request.versionId(),
                        // 传递商品标识、知识分块序号、来源起始页码、来源终止页码，用于当前结果组装或下一步核验。
                        request.productId(), request.chunkNo(), request.pageFrom(), request.pageTo(),
                        // 传递正文SHA-256哈希、知识正文、查询或文档向量，用于当前结果组装或下一步核验。
                        request.contentHash(), request.content(), request.embedding()))
                // 收集当前有序转换结果为列表，交给后续校验或响应组装。
                .toList();
        // 取得当前业务处理结果：将完整知识版本写入物理索引并读回核验，不在此阶段切换读别名。
        KnowledgeIndexingService.VerifiedWrite result = indexingService.writeAndVerify(documents);
        // 返回KnowledgeIndexWriteResult对象。
        return new KnowledgeIndexWriteResult(result.physicalIndex(), result.versionId(), result.chunkCount());
    }
}
