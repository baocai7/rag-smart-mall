// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入BigInteger，精确表示金额或检查无符号ID范围。
import java.math.BigInteger;

/** Safe evidence projection returned by the knowledge read model. */
// 知识检索返回的安全证据投影，校验正文哈希与来源、版本、页码、分数，供后续引用核验。
public record KnowledgeSearchHit(String sourceId, String versionId, String chunkId,
        // 声明或传递productId（商品标识）、pageFrom（来源起始页码）、pageTo（来源终止页码）、contentHash（正文SHA-256哈希），保持调用参数与当前业务范围一致。
        String productId, Integer pageFrom, Integer pageTo, String contentHash,
        // 声明或传递content（知识正文）、score（相关性分数）、retriever（召回渠道），保持调用参数与当前业务范围一致。
        String content, double score, KnowledgeSearchRetriever retriever) {

    // 知识标识允许的无符号BIGINT最大值。
    private static final BigInteger MAX_ID = new BigInteger("18446744073709551615");

    // 校验从ES读出的证据投影，来源、版本、正文哈希和页码必须可验证。
    public KnowledgeSearchHit {
        // 校验知识元数据标识为有效的无符号十进制ID。
        requireId(sourceId, "sourceId");
        // 校验知识元数据标识为有效的无符号十进制ID。
        requireId(versionId, "versionId");
        // 只有提供了商品绑定时才校验该ID；通用知识允许没有商品绑定。
        if (productId != null) {
            // 校验知识元数据标识为有效的无符号十进制ID。
            requireId(productId, "productId");
        }
        // 证据必须包含分块ID与非空正文，正文长度、哈希、分数、召回渠道和页码均需合法。
        if (chunkId == null || chunkId.isBlank() || content == null || content.isBlank()
                // 正文不超过32000字符，且哈希字段必须存在。
                || content.length() > 32_000 || contentHash == null
                // 哈希须为64位十六进制，检索分数须有限且非负。
                || !contentHash.matches("[0-9a-fA-F]{64}") || !Double.isFinite(score) || score < 0
                // 命中必须说明召回渠道；起止页码必须同时存在或同时为空。
                || retriever == null || (pageFrom == null) != (pageTo == null)
                // 有页码时从第1页开始，终页不能早于起页。
                || (pageFrom != null && (pageFrom < 1 || pageTo < pageFrom))
                // 按正文重新计算SHA-256，与命中的哈希忽略大小写比较，拒绝内容与登记不符的片段。
                || !contentHash.equalsIgnoreCase(KnowledgeIndexDocument.sha256(content))) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalArgumentException("Knowledge search hit is invalid.");
        }
        // 规范化正文SHA-256哈希的首尾空白或大小写，后续按固定格式和白名单检查。
        contentHash = contentHash.toLowerCase(java.util.Locale.ROOT);
    }

    // 校验知识元数据标识为有效的无符号十进制ID。
    private static void requireId(String value, String field) {
        // 来源或版本ID必须是规范正十进制且处于无符号BIGINT范围。
        if (value == null || !value.matches("[1-9][0-9]{0,19}")
                // 使用大整数比较上限，防止20位ID超出允许范围。
                || new BigInteger(value).compareTo(MAX_ID) > 0) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException(field + " must be an unsigned decimal ID.");
        }
    }
}
