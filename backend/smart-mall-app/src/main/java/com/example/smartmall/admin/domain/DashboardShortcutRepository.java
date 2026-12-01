// 声明工作台快捷入口所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.domain;

// 引入 Set：使用集合、可选值、编码及文本工具。
import java.util.Set;

// 定义工作台快捷入口端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface DashboardShortcutRepository {
    // 核实当前数据库授权是否允许读取。
    boolean mayRead(long actor, Set<String> codes);
}
