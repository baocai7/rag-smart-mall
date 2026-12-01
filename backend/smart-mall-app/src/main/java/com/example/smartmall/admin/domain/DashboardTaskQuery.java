// 声明DashboardTaskQuery所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.domain;

/** Bounded task slices for explicitly supported work areas. */
// 通过构造器接收DashboardTaskQuery所需依赖，并保存供后续业务调用。
public record DashboardTaskQuery(DashboardMetric metric,int page,int size) {
    // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
    public DashboardTaskQuery {
        // 若工作台指标类型为空，进入此分支处理。
        if(metric==null || !supported(metric) || page<1 || page>200 || size<1 || size>50) {
            // 抛出 IllegalArgumentException，阻止无效数据或失败状态继续处理。
            throw new IllegalArgumentException("Invalid dashboard task query.");
        }
    }
    // supported。
    public static boolean supported(DashboardMetric metric) {
        // 返回当前表达式确定的业务值。
        return metric==DashboardMetric.CATALOG_REVIEW || metric==DashboardMetric.PRODUCT_INDEX_FAILURES
                // 继续以或组合条件：当前表达式确定的业务值。
                || metric==DashboardMetric.KNOWLEDGE_INDEX_FAILURES || metric==DashboardMetric.PLATFORM_ALERTS || metric==DashboardMetric.SUPPORT_ACTIVE || metric==DashboardMetric.FULFILLMENT_WAITING;
    }
    // offset。
    public int offset() { return (page-1)*size; }
}
