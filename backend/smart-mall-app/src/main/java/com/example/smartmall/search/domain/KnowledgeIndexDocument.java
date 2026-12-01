// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入BigInteger，精确表示金额或检查无符号ID范围。
import java.math.BigInteger;
// 引入StandardCharsets，指定摘要输入使用UTF-8编码。
import java.nio.charset.StandardCharsets;
// 引入MessageDigest，计算稳定摘要或识别摘要算法不可用。
import java.security.MessageDigest;
// 引入NoSuchAlgorithmException，计算稳定摘要或识别摘要算法不可用。
import java.security.NoSuchAlgorithmException;
// 引入HexFormat，提供集合、白名单、标识或基础数据工具。
import java.util.HexFormat;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

/** Immutable ES payload. IDs and provenance remain separate from vector storage. */
// 知识分块的不可变ES载荷，校验来源、版本、页码、正文哈希和非零有限向量，文档ID由版本与分块序号构成。
public record KnowledgeIndexDocument(String sourceId, String versionId, String productId,
        // 声明或传递chunkNo（知识分块序号）、pageFrom（来源起始页码）、pageTo（来源终止页码）、contentHash（正文SHA-256哈希），保持调用参数与当前业务范围一致。
        int chunkNo, Integer pageFrom, Integer pageTo, String contentHash,
        // 声明或传递content（知识正文）、embedding（查询或文档向量），保持调用参数与当前业务范围一致。
        String content, List<Double> embedding) {

    // 知识标识允许的无符号BIGINT最大值。
    private static final BigInteger MAX_ID = new BigInteger("18446744073709551615");

    // 构造知识分块时同步校验出处、连续序号依据、页码、正文哈希及向量数值。
    public KnowledgeIndexDocument {
        // 校验知识元数据标识为有效的无符号十进制ID。
        requireId(sourceId);
        // 校验知识元数据标识为有效的无符号十进制ID。
        requireId(versionId);
        // 商品绑定可选；一旦提供就必须遵守与来源、版本相同的无符号ID规则。
        if (productId != null) { requireId(productId); }
        // 分块序号从1开始；页码要么同时缺失，要么均为正数且终页不早于起页。
        if (chunkNo < 1 || (pageFrom != null && pageFrom < 1) || (pageTo != null && pageTo < 1)
                // 不允许只提供起页或只提供终页，否则引用位置无法可靠解释。
                || (pageFrom == null) != (pageTo == null)
                // 已知页码范围中，终止页不能小于起始页。
                || (pageFrom != null && pageTo < pageFrom)) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalArgumentException("Knowledge chunk number or page range is invalid.");
        }
        // 正文必须非空、最长32000字符，并与提供的SHA-256哈希完全一致。
        if (content == null || content.isBlank() || content.length() > 32_000
                // 重新计算正文哈希，拒绝内容被更改而仍沿用旧出处哈希的文档。
                || !sha256(content).equals(contentHash)) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalArgumentException("Knowledge chunk content or hash is invalid.");
        }
        // 向量必须存在且非空，每项为有限float32可表示数值，同时禁止全零向量。
        if (embedding == null || embedding.isEmpty() || embedding.stream()
                // 逐项排除null与double非有限值，避免NaN或无穷大写入索引。
                .anyMatch(value -> value == null || !Double.isFinite(value)
                        // 同时排除转成float32后溢出的值，保持与ES实际存储类型一致。
                        || !Float.isFinite(value.floatValue()))
                || embedding.stream().allMatch(value -> value == 0.0)) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge vector must contain finite non-zero values.");
        }
        // 将查询或文档向量保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        embedding = List.copyOf(embedding);
    }

    // 用知识版本ID和分块序号构成稳定文档ID。
    public String documentId() { return versionId + ":" + chunkNo; }

    // 对UTF-8正文计算SHA-256并输出十六进制哈希，供完整性核验。
    public static String sha256(String content) {
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 返回本步骤结果：对UTF-8正文计算SHA-256并输出十六进制哈希，供完整性核验。
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    // 固定使用UTF-8字节进行摘要计算，再将结果编码成十六进制。
                    .digest(content.getBytes(StandardCharsets.UTF_8)));
        // 运行时若缺少SHA-256算法则停止处理，不以其他摘要替代既定契约。
        } catch (NoSuchAlgorithmException exception) {
            // 返回固定依赖不可用错误，调用方应识别为失败而不是无结果。
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    // 校验知识元数据标识为有效的无符号十进制ID。
    private static void requireId(String value) {
        // 知识元数据ID必须是规范正十进制，最长20位且不超无符号BIGINT上限。
        if (value == null || !value.matches("[1-9][0-9]{0,19}")
                // 用BigInteger比较数值上限，避免解析为有符号long时溢出。
                || new BigInteger(value).compareTo(MAX_ID) > 0) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge metadata ID must be an unsigned decimal ID.");
        }
    }
}
