package com.example.smartmall.rag.domain;

/** Server-owned confirmation data. Never contains raw messages, owner credentials or provider output. */
// 服务端持有的偏好确认提案；保存版本围栏与目录指纹，不携带原始聊天或身份凭证。
// 字段 token：服务端签发的提案确认令牌。
// 字段 expectedRevision：客户端所见状态版本，防止覆盖较新的导购状态。
// 字段 slots：提案中待确认的完整偏好槽位。
// 字段 catalogFingerprint：生成提案时的受控商品目录摘要。
public record GuideProposal(String token, String expectedRevision, GuideSlots slots, String catalogFingerprint,
        // 本轮使用的提示词版本 ID；提案对应的提示词版本序号；已经确认应用的状态快照，用于重试幂等。
        Long promptVersionId, Integer promptVersion, GuideStateSnapshot appliedState,
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL) String proposalSource) {
    // 兼容旧调用方的基本类型版本参数，转到可空版本字段的统一构造器。
    public GuideProposal(String token,String expectedRevision,GuideSlots slots,String catalogFingerprint,long promptVersionId,int promptVersion,GuideStateSnapshot appliedState){
        // 将提示词版本装箱；旧提案默认来源为模型槽位提取。
        this(token,expectedRevision,slots,catalogFingerprint,Long.valueOf(promptVersionId),Integer.valueOf(promptVersion),appliedState,null);
    }
    // 校验确认令牌、预期版本、来源、目录摘要及已应用状态的一致性。
    public GuideProposal {
        // 两个版本令牌必须是 UUID，目录摘要为 SHA-256；模型提案需版本号，显式编辑不带模型版本。
        if (!uuid(token) || !uuid(expectedRevision) || slots == null || catalogFingerprint == null
                || !catalogFingerprint.matches("[0-9a-f]{64}")
                || proposalSource==null && (promptVersionId==null || promptVersionId<=0 || promptVersion==null || promptVersion<=0)
                || proposalSource!=null && (!proposalSource.equals("EXPLICIT_SLOT_EDIT") || promptVersionId!=null || promptVersion!=null)
                || appliedState != null && (!appliedState.initialized() || !slots.equals(appliedState.guideSlots()))) {
            // 提案数据不满足服务端确认契约时立即拒绝。
            throw new IllegalArgumentException("Invalid guide proposal.");
        }
    }
    // 旧数据未写来源时按模型提取解释，显式编辑返回已保存来源。
    public String source(){return proposalSource==null?"MODEL_SLOT_EXTRACTION":proposalSource;}
    // 按固定小写 UUID 格式检查令牌，不接受其他形式的任意文本。
    public static boolean uuid(String value) { return value != null && value.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"); }
}
