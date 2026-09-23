package com.example.smartmall.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.example.smartmall.catalog.application.CategoryTreeService;
import com.example.smartmall.catalog.domain.CategoryDefinition;
import com.example.smartmall.catalog.domain.CategoryRepository;
import com.example.smartmall.catalog.domain.CategoryTreeNode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CategoryTreeServiceTests {

    @Mock
    private CategoryRepository repository;

    @Test
    void buildsStableTreeAndDoesNotPromoteOrphans() {
        when(repository.findEnabled()).thenReturn(List.of(
                category(4, 1L, "CHILD_Z", "Zulu", 2, 10),
                category(2, null, "ROOT_B", "Beta", 1, 5),
                category(3, 1L, "CHILD_A", "Alpha", 2, 10),
                category(5, 99L, "ORPHAN", "Orphan", 2, 1),
                category(1, null, "ROOT_A", "Alpha root", 1, 20)));

        List<CategoryTreeNode> tree = new CategoryTreeService(repository).getTree();

        assertThat(tree).extracting(CategoryTreeNode::code).containsExactly("ROOT_B", "ROOT_A");
        assertThat(tree.get(1).children())
                .extracting(CategoryTreeNode::code)
                .containsExactly("CHILD_A", "CHILD_Z");
        assertThat(tree).flatExtracting(CategoryTreeNode::children)
                .extracting(CategoryTreeNode::code)
                .doesNotContain("ORPHAN");
    }

    @Test
    void emptyRepositoryReturnsEmptyTree() {
        when(repository.findEnabled()).thenReturn(List.of());

        assertThat(new CategoryTreeService(repository).getTree()).isEmpty();
    }

    @Test
    void cycleFailsFastInsteadOfRecursingForever() {
        when(repository.findEnabled()).thenReturn(List.of(
                category(1, 2L, "A", "A", 1, 0),
                category(2, 1L, "B", "B", 2, 0)));

        assertThatThrownBy(() -> new CategoryTreeService(repository).getTree())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("cycle");
    }

    @Test
    void duplicateIdFailsFast() {
        when(repository.findEnabled()).thenReturn(List.of(
                category(1, null, "A", "A", 1, 0),
                category(1, null, "B", "B", 1, 0)));

        assertThatThrownBy(() -> new CategoryTreeService(repository).getTree())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("duplicate");
    }

    @Test
    void moreThanFiveLevelsFailsFast() {
        when(repository.findEnabled()).thenReturn(List.of(
                category(1, null, "L1", "L1", 1, 0),
                category(2, 1L, "L2", "L2", 2, 0),
                category(3, 2L, "L3", "L3", 3, 0),
                category(4, 3L, "L4", "L4", 4, 0),
                category(5, 4L, "L5", "L5", 5, 0),
                category(6, 5L, "L6", "L6", 5, 0)));

        assertThatThrownBy(() -> new CategoryTreeService(repository).getTree())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("depth exceeds 5");
    }

    private CategoryDefinition category(
            long id,
            Long parentId,
            String code,
            String name,
            int level,
            int sortOrder) {
        return new CategoryDefinition(id, parentId, code, name, level, sortOrder);
    }
}
