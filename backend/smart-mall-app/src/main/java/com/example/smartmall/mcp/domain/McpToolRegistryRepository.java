// 声明 com.example.smartmall.mcp.domain 包，归属领域契约层，描述数据与接口。
package com.example.smartmall.mcp.domain;

// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;

// 定义工具注册查询及当前用户管理权限检查的持久化契约。
public interface McpToolRegistryRepository {
    // 从当前数据库检查用户是否有效，且拥有有效平台管理员角色和 config:manage 权限。
    boolean mayManage(long actorId);
    // 读取已启用工具的 ACTIVE 版本，并按可选角色编码筛选关联行。
    List<McpToolRegistryEntry> findActive(String roleCode);
}
