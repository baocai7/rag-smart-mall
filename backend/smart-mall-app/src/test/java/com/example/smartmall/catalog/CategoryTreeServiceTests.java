// 将本组测试归入商品目录模块，与目录应用层及基础设施测试保持一致。
package com.example.smartmall.catalog;

// 引入 AssertJ assertThat 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ assertThatThrownBy 断言入口，核对结果或异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 设定模拟依赖返回值的工具。
import static org.mockito.Mockito.when;

// 引入目录应用层CategoryTreeService，构造待测业务操作或输入。
import com.example.smartmall.catalog.application.CategoryTreeService;
// 引入目录领域层CategoryDefinition，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.CategoryDefinition;
// 引入目录领域层CategoryRepository，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.CategoryRepository;
// 引入目录领域层CategoryTreeNode，表示测试事实或依赖边界。
import com.example.smartmall.catalog.domain.CategoryTreeNode;
// 引入构造有序测试集合的接口。
import java.util.List;
// 引入标记测试方法的注解。
import org.junit.jupiter.api.Test;
// 引入注册 JUnit 扩展的注解。
import org.junit.jupiter.api.extension.ExtendWith;
// 引入 Mockito Mock 参数匹配或模拟工具。
import org.mockito.Mock;
// 引入 Mockito MockitoExtension 参数匹配或模拟工具。
import org.mockito.junit.jupiter.MockitoExtension;

// 启用 Mockito 扩展，自动初始化本类的 @Mock 字段。
@ExtendWith(MockitoExtension.class)
// 验证分类树构建服务的业务行为、错误边界及返回数据。
class CategoryTreeServiceTests {

    // 由 Mockito 创建仓储或缓存替身，隔离外部存储。
    @Mock
    // 保存被模拟的目录仓储，供本组用例复用。
    private CategoryRepository repository;

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证分类树按排序值和编码稳定输出，并且父节点缺失的孤儿节点不会被提升为根节点。
    void buildsStableTreeAndDoesNotPromoteOrphans() {
        // 为“读取启用分类”指定本场景需要的返回数据。
        when(repository.findEnabled()).thenReturn(List.of(
                category(4, 1L, "CHILD_Z", "Zulu", 2, 10),
                category(2, null, "ROOT_B", "Beta", 1, 5),
                category(3, 1L, "CHILD_A", "Alpha", 2, 10),
                category(5, 99L, "ORPHAN", "Orphan", 2, 1),
                category(1, null, "ROOT_A", "Alpha root", 1, 20)));

        // 使用可控仓储和身份依赖构造待测服务，直接验证应用层业务逻辑。
        List<CategoryTreeNode> tree = new CategoryTreeService(repository).getTree();

        // 提取结果中的指定业务字段，继续核对内容及顺序。
        assertThat(tree).extracting(CategoryTreeNode::code).containsExactly("ROOT_B", "ROOT_A");
        assertThat(tree.get(1).children())
                // 提取结果中的指定业务字段，继续核对内容及顺序。
                .extracting(CategoryTreeNode::code)
                // 核对结果与预期数据完全一致，并保留预期顺序。
                .containsExactly("CHILD_A", "CHILD_Z");
        // 提取结果中的子分类集合后展开，继续核对内容及顺序。
        assertThat(tree).flatExtracting(CategoryTreeNode::children)
                // 提取结果中的指定业务字段，继续核对内容及顺序。
                .extracting(CategoryTreeNode::code)
                // 确认结果没有包含应过滤的记录或内部内容。
                .doesNotContain("ORPHAN");
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证没有启用分类时返回空树。
    void emptyRepositoryReturnsEmptyTree() {
        // 为“读取启用分类”指定本场景需要的返回数据。
        when(repository.findEnabled()).thenReturn(List.of());

        // 断言结果为空。
        assertThat(new CategoryTreeService(repository).getTree()).isEmpty();
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证分类互相引用形成环时快速报错，避免无限递归。
    void cycleFailsFastInsteadOfRecursingForever() {
        // 为“读取启用分类”指定本场景需要的返回数据。
        when(repository.findEnabled()).thenReturn(List.of(
                category(1, 2L, "A", "A", 1, 0),
                category(2, 1L, "B", "B", 2, 0)));

        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> new CategoryTreeService(repository).getTree())
                // 确认抛出的异常类型符合该失败场景。
                .isInstanceOf(IllegalStateException.class)
                // 核对异常说明包含cycle，区分具体数据错误。
                .hasMessageContaining("cycle");
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证仓储返回重复分类 ID 时立即拒绝构建分类树。
    void duplicateIdFailsFast() {
        // 为“读取启用分类”指定本场景需要的返回数据。
        when(repository.findEnabled()).thenReturn(List.of(
                category(1, null, "A", "A", 1, 0),
                category(1, null, "B", "B", 1, 0)));

        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> new CategoryTreeService(repository).getTree())
                // 确认抛出的异常类型符合该失败场景。
                .isInstanceOf(IllegalStateException.class)
                // 核对异常说明包含duplicate，区分具体数据错误。
                .hasMessageContaining("duplicate");
    }

    // 将下方方法登记为独立测试用例。
    @Test
    // 验证分类路径超过五层时立即失败。
    void moreThanFiveLevelsFailsFast() {
        // 为“读取启用分类”指定本场景需要的返回数据。
        when(repository.findEnabled()).thenReturn(List.of(
                category(1, null, "L1", "L1", 1, 0),
                category(2, 1L, "L2", "L2", 2, 0),
                category(3, 2L, "L3", "L3", 3, 0),
                category(4, 3L, "L4", "L4", 4, 0),
                category(5, 4L, "L5", "L5", 5, 0),
                category(6, 5L, "L6", "L6", 5, 0)));

        // 调用待测操作并捕获异常，随后核对异常类型、错误码及消息。
        assertThatThrownBy(() -> new CategoryTreeService(repository).getTree())
                // 确认抛出的异常类型符合该失败场景。
                .isInstanceOf(IllegalStateException.class)
                // 核对异常说明包含depth exceeds 5，区分具体数据错误。
                .hasMessageContaining("depth exceeds 5");
    }

    // 提供分类测试事实，供分类树或导购目录映射用例构造确定输入。
    private CategoryDefinition category(
            // 保存id 测试夹具标识或固定输入，供本组用例复用。
            long id,
            Long parentId,
            // 保存code 测试夹具标识或固定输入，供本组用例复用。
            String code,
            // 保存name 测试夹具标识或固定输入，供本组用例复用。
            String name,
            int level,
            int sortOrder) {
        // 返回具有指定父节点、层级及排序值的分类定义。
        return new CategoryDefinition(id, parentId, code, name, level, sortOrder);
    }
}
