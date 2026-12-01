package com.example.smartmall.rag.domain;

/** Revision fences both concurrent updates and stale work crossing a reset/expiry. */
// 导购短期状态快照；revision 同时隔离并发更新、重置及过期前的旧任务。
// 字段 revision：当前导购状态 UUID 版本。
// 字段 guideRound：当前导购轮次，受最大轮次约束。
// 字段 guideSlots：当前短期偏好槽位。
// 字段 initialized：短期状态是否已初始化。
public record GuideStateSnapshot(String revision, int guideRound, GuideSlots guideSlots, boolean initialized) {
    // 验证轮次、版本号和初始化标记之间的一致性。
    public GuideStateSnapshot {
        // 槽位不可为空；轮次零至五；已初始化必须带合法 UUID，未初始化只能是空状态。
        if (guideSlots==null || guideRound<0 || guideRound>5 || initialized!=(revision!=null)
                || revision!=null && !revision.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                || !initialized && (guideRound!=0 || !guideSlots.equals(GuideSlots.empty()))) {
            // 拒绝无法参与版本比较或与初始化语义冲突的快照。
            throw new IllegalArgumentException("Invalid guide state snapshot.");
        }
    }
    // 返回尚未建立状态的标准表示：无版本、零轮次、空偏好。
    public static GuideStateSnapshot missing() { return new GuideStateSnapshot(null,0,GuideSlots.empty(),false); }
}
