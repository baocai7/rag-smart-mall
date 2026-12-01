// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Collection;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.Map;

/** Reads stable source/version labels for citation snapshots without exposing search storage types. */
// 解析已启用知识来源和数据库分块身份，为引用保存稳定的标题、版本和定位信息。
public interface RagKnowledgeSourceMetadataPort {

    // 按知识版本批量查询当前有效的来源标题和来源版本。
    Map<String, SourceMetadata> findActiveByVersionIds(Collection<String> versionIds);

    /** ES document IDs are opaque; resolve registered database chunk IDs before constructing citations. */
    // 把索引不透明文档 ID 解析为登记过的数据库分块，默认实现不声明任何映射。
    default Map<String, ChunkMetadata> findActiveChunksByDocumentIds(Collection<String> documentIds) {
        // 返回明确的空结果；此默认实现不声明额外数据。
        return Map.of();
    }

    // 把索引文档 ID 对应到数据库分块及其内容哈希、页码。
    record ChunkMetadata(long chunkId, String documentId, String sourceId, String versionId,
            String contentHash, Integer pageFrom, Integer pageTo) {
        // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
        public ChunkMetadata {
            // 分块须有正数主键、受限文档身份、来源与版本，并携带合法内容哈希。
            if (chunkId <= 0 || documentId == null || documentId.isBlank() || documentId.length() > 128
                    || sourceId == null || sourceId.isBlank() || versionId == null || versionId.isBlank()
                    || contentHash == null || !contentHash.matches("[0-9a-f]{64}")) {
                // 片段数据库 ID、ES 文档标识、来源与版本都需有效，并携带小写 SHA-256 摘要。
                throw new IllegalArgumentException("Knowledge chunk metadata is invalid.");
            }
        }
    }

    // 保存引用需要的稳定来源标题、版本及可选商品关联。
    record SourceMetadata(String sourceId, String versionId, String sourceTitle, int sourceVersion, String productId) {
        // 未提供商品关联时，以空商品 ID 复用完整来源快照构造器。
        public SourceMetadata(String sourceId,String versionId,String sourceTitle,int sourceVersion) {
            // 补齐本重载缺省的依赖或可选字段，复用完整构造器。
            this(sourceId,versionId,sourceTitle,sourceVersion,null);
        }
        // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
        public SourceMetadata {
            // 来源与版本身份、标题不可空，标题有界且版本号必须为正数。
            if (sourceId == null || sourceId.isBlank() || versionId == null || versionId.isBlank()
                    || sourceTitle == null || sourceTitle.isBlank() || sourceTitle.length() > 255
                    || sourceVersion < 1) {
                // 来源和版本标识、受限标题及正版本序号都必须齐全，保证引用来源可展示。
                throw new IllegalArgumentException("Knowledge source metadata is invalid.");
            }
        }
    }
}
