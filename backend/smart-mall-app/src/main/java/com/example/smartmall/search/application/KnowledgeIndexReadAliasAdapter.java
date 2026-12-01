// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入KnowledgeSearchIndexProvisioner，用于创建并核验知识索引mapping，安全建立或切换知识读别名。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
// 引入KnowledgeIndexReadAliasPort，通过跨模块端口传递知识写入/验证结果及来源信息。
import com.example.smartmall.shared.indexing.KnowledgeIndexReadAliasPort;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;

// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 把知识模块的可读性请求适配到搜索模块，确保已经验证的物理索引可从知识读别名访问。
public class KnowledgeIndexReadAliasAdapter implements KnowledgeIndexReadAliasPort {
    // 保存物理索引和读别名管理服务，由当前对象后续步骤读取。
    private final KnowledgeSearchIndexProvisioner provisioner;

    // 注入KnowledgeIndexReadAliasAdapter所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public KnowledgeIndexReadAliasAdapter(KnowledgeSearchIndexProvisioner provisioner) {
        // 保存物理索引和读别名管理服务，供该对象后续业务步骤使用。
        this.provisioner = provisioner;
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 核验知识物理索引属于当前契约，再确保已验证索引通过读别名可见。
    public int ensureReadable(String verifiedPhysicalIndex) {
        // 返回本步骤结果：核验知识物理索引属于当前契约，再确保已验证索引通过读别名可见。
        return provisioner.ensureReadAlias(verifiedPhysicalIndex).version();
    }
}
