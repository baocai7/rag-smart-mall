// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 使用 EnumMap 保存集合可选结果或处理编码。
import java.util.EnumMap;
// 使用 EnumSet 保存集合可选结果或处理编码。
import java.util.EnumSet;
// 使用 Map 保存集合可选结果或处理编码。
import java.util.Map;
// 使用 Set 保存集合可选结果或处理编码。
import java.util.Set;

// 集中定义订单允许的状态迁移及终态边界，供支付履约售后流程校验。
public final class OrderStateMachine {

    // 准备订单状态允许迁移的只读映射：建立订单状态迁移表并冻结映射与目标集合所得结果。
    private static final Map<OrderStatus, Set<OrderStatus>> TRANSITIONS = transitions();

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    private OrderStateMachine() {
    }

    // 判断订单当前状态是否允许流转到目标状态。
    public static boolean canTransition(OrderStatus from, OrderStatus to) {
        // 当迁移前状态等于空值，或迁移后状态等于空值时处理此分支。
        if (from == null || to == null) {
            // 本次条件未满足或未完成变更，返回假。
            return false;
        }
        // 按状态迁移表返回允许的后续状态或迁移是否合法的判断。
        return TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    // 判断订单当前状态是否允许流转到目标状态。
    public static boolean canTransition(String from, String to) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 返回判断订单当前状态是否允许流转到目标状态所得结果。
            return canTransition(OrderStatus.valueOf(from), OrderStatus.valueOf(to));
        // 捕获 IllegalArgumentException | NullPointerException exception，按该业务入口的失败语义处理。
        } catch (IllegalArgumentException | NullPointerException exception) {
            // 本次条件未满足或未完成变更，返回假。
            return false;
        }
    }

    // 取得指定订单状态允许到达的后续状态集合。
    public static Set<OrderStatus> allowedNext(OrderStatus from) {
        // 按状态迁移表返回允许的后续状态或迁移是否合法的判断。
        return TRANSITIONS.getOrDefault(from, Set.of());
    }

    // 建立订单状态迁移表并冻结映射与目标集合。
    private static Map<OrderStatus, Set<OrderStatus>> transitions() {
        // 初始化本次处理结果，用于按订单状态建立迁移关系。
        EnumMap<OrderStatus, Set<OrderStatus>> result = new EnumMap<>(OrderStatus.class);
        // 把本项字段或分组写入本次处理结果，供后续查找或摘要计算。
        result.put(OrderStatus.PENDING_PAYMENT,
                // 构造当前测试声明的值或参数组合。
                EnumSet.of(OrderStatus.PAID, OrderStatus.CANCELLED));
        // 把本项字段或分组写入本次处理结果，供后续查找或摘要计算。
        result.put(OrderStatus.PAID,
                // 构造当前测试声明的值或参数组合。
                EnumSet.of(OrderStatus.PICKING, OrderStatus.SHIPPED, OrderStatus.AFTER_SALE));
        // 构造当前测试声明的值或参数组合。
        result.put(OrderStatus.PICKING, EnumSet.of(OrderStatus.SHIPPED));
        // 把本项字段或分组写入本次处理结果，供后续查找或摘要计算。
        result.put(OrderStatus.SHIPPED,
                // 构造当前测试声明的值或参数组合。
                EnumSet.of(OrderStatus.COMPLETED, OrderStatus.AFTER_SALE));
        // 把本项字段或分组写入本次处理结果，供后续查找或摘要计算。
        result.put(OrderStatus.AFTER_SALE,
                // 构造当前测试声明的值或参数组合。
                EnumSet.of(OrderStatus.COMPLETED, OrderStatus.CANCELLED));
        // 把各订单状态的后续状态集合替换为只读副本。
        result.replaceAll((status, next) -> Set.copyOf(next));
        // 返回集合的只读副本，避免外部修改已形成的业务快照。
        return Map.copyOf(result);
    }
}
