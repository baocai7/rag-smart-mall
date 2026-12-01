// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入启用类目的 ID、父节点与排序定义。
import com.example.smartmall.catalog.domain.CategoryDefinition;
// 引入类目持久化访问端口。
import com.example.smartmall.catalog.domain.CategoryRepository;
// 引入包含子节点的目录树数据。
import com.example.smartmall.catalog.domain.CategoryTreeNode;
// 引入可扩展列表。
import java.util.ArrayList;
// 引入稳定的多字段排序规则。
import java.util.Comparator;
// 引入按键查询的数据索引。
import java.util.HashMap;
// 引入无序去重集合。
import java.util.HashSet;
// 引入保持插入顺序的映射。
import java.util.LinkedHashMap;
// 引入有序列表。
import java.util.List;
// 引入键值映射。
import java.util.Map;
// 引入去重集合。
import java.util.Set;
// 引入Spring 应用服务注册注解。
import org.springframework.stereotype.Service;
// 引入Spring 事务边界。
import org.springframework.transaction.annotation.Transactional;

// 注册为 Spring 应用服务，负责组合目录业务规则。
@Service
// 把已启用的平铺类目构造成稳定排序的目录树；先检查重复 ID、循环引用和超过五层的异常数据。
public class CategoryTreeService {

    // 类目树最多允许五层。
    private static final int MAX_DEPTH = 5;
    // 类目按排序值、名称、编码、ID 依次确定稳定的展示顺序。
    private static final Comparator<CategoryDefinition> DISPLAY_ORDER = Comparator
            // 先按字段排序值建立比较规则。
            .comparingInt(CategoryDefinition::sortOrder)
            // 继续确定相同排序值下的稳定顺序，保证规范结果可重复。
            .thenComparing(CategoryDefinition::name)
            // 继续确定相同排序值下的稳定顺序，保证规范结果可重复。
            .thenComparing(CategoryDefinition::code)
            // 继续确定相同排序值下的稳定顺序，保证规范结果可重复。
            .thenComparingLong(CategoryDefinition::id);

    // 目录数据访问端口。
    private final CategoryRepository repository;

    // 注入类目处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public CategoryTreeService(CategoryRepository repository) {
        // 保存注入的目录数据访问端口。
        this.repository = repository;
    }

    // 使用只读事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly = true)
    // 读取启用类目，建立父子分组并稳定排序，最后递归生成目录树。
    public List<CategoryTreeNode> getTree() {
        // 设置类目集合：从数据库读取当前启用的类目定义。
        List<CategoryDefinition> categories = repository.findEnabled();
        // 设置按 ID 建立的索引：建立类目 ID 索引，检查重复 ID、祖先循环和超深层级。
        Map<Long, CategoryDefinition> byId = indexAndValidate(categories);
        // 设置按父 ID 分组的子类目列表：按键查询的映射。
        Map<Long, List<CategoryDefinition>> childrenByParent = new HashMap<>();
        // 设置根类目集合：可按顺序追加的列表。
        List<CategoryDefinition> roots = new ArrayList<>();

        // 逐项处理类目记录或标签，为父子分组或祖先链校验建立当前节点。
        for (CategoryDefinition category : categories) {
            // 当前为根类目，走根节点处理规则。
            if (category.parentId() == null) {
                // 收集没有父节点的根类目。
                roots.add(category);
            // 父类目也在启用集合中，才把当前类目挂到该父节点下。
            } else if (byId.containsKey(category.parentId())) {
                // 传入按父 ID 分组的子类目列表。
                childrenByParent
                        // 第一次遇到该父节点、SKU 或规格轴时创建分组容器。
                        .computeIfAbsent(category.parentId(), ignored -> new ArrayList<>())
                        // 将当前值加入按顺序收集的结果。
                        .add(category);
            }
        }

        // 按统一显示顺序排序当前类目列表。
        roots.sort(DISPLAY_ORDER);
        // 按统一显示顺序排序当前类目列表。
        childrenByParent.values().forEach(children -> children.sort(DISPLAY_ORDER));
        // 返回根类目集合的stream。
        return roots.stream()
                // 将每条已读取数据转换为所需的类目结果结构。
                .map(root -> toTree(root, childrenByParent))
                // 收集转换后的元素，形成不可修改的结果列表。
                .toList();
    }

    // 建立类目 ID 索引，检查重复 ID、祖先循环和超深层级。
    private Map<Long, CategoryDefinition> indexAndValidate(List<CategoryDefinition> categories) {
        // 设置按 ID 建立的索引：保持插入顺序的映射。
        Map<Long, CategoryDefinition> byId = new LinkedHashMap<>();
        // 逐项处理类目记录或标签，为父子分组或祖先链校验建立当前节点。
        for (CategoryDefinition category : categories) {
            // 同一个类目 ID 重复出现，拒绝构造不确定的目录树。
            if (byId.put(category.id(), category) != null) {
                // 抛出错误：目录树出现重复、循环或超深数据。
                throw corruptTree("duplicate category id");
            }
        }

        // 逐项处理类目记录或标签，为父子分组或祖先链校验建立当前节点。
        for (CategoryDefinition category : categories) {
            // 设置类目祖先路径：用于去重的集合。
            Set<Long> path = new HashSet<>();
            // 设置当前已读取的记录：类目记录或标签。
            CategoryDefinition current = category;
            // 初始化当前遍历深度，为后续计数或条件判断提供起点。
            int depth = 0;
            // 沿当前类目的父链遍历，检测循环并累计深度。
            while (current != null) {
                // 本条祖先路径中再次出现相同 ID，说明存在循环。
                if (!path.add(current.id())) {
                    // 抛出错误：目录树出现重复、循环或超深数据。
                    throw corruptTree("category cycle");
                }
                // 累计向上遍历的类目层数，用于最大深度检查。
                depth++;
                // 祖先链超过最大五层，报告损坏的目录树。
                if (depth > MAX_DEPTH) {
                    // 抛出错误：目录树出现重复、循环或超深数据。
                    throw corruptTree("category depth exceeds " + MAX_DEPTH);
                }
                // 向当前命令、记录或响应传入父类目 ID。
                current = current.parentId() == null ? null : byId.get(current.parentId());
            }
        }
        // 返回按 ID 建立的索引。
        return byId;
    }

    // 递归把平铺类目及子节点映射为对外使用的树节点。
    private CategoryTreeNode toTree(
            // 类目记录或标签。
            CategoryDefinition category,
            // 按父 ID 分组的子类目列表。
            Map<Long, List<CategoryDefinition>> childrenByParent) {
        // 设置子类目节点：按父 ID 分组的子类目列表。
        List<CategoryTreeNode> children = childrenByParent
                // 没有分组时使用空列表，避免递归构树时出现空指针。
                .getOrDefault(category.id(), List.of())
                // 逐项处理分组中的元素以生成返回结果。
                .stream()
                // 将每条已读取数据转换为所需的类目结果结构。
                .map(child -> toTree(child, childrenByParent))
                // 收集转换后的元素，形成不可修改的结果列表。
                .toList();
        // 返回包含子节点的类目树节点。
        return new CategoryTreeNode(
                // 向当前命令、记录或响应传入记录标识、业务编码、显示名称、类目层级。
                category.id(), category.code(), category.name(), category.level(), children);
    }

    // 构建目录树数据异常，明确指出重复、循环或层级等问题。
    private IllegalStateException corruptTree(String reason) {
        // 返回目录数据或内部处理状态不一致异常。
        return new IllegalStateException("Catalog category tree is invalid: " + reason);
    }
}
