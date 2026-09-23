package com.example.smartmall.catalog.application;

import com.example.smartmall.catalog.domain.CategoryDefinition;
import com.example.smartmall.catalog.domain.CategoryRepository;
import com.example.smartmall.catalog.domain.CategoryTreeNode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryTreeService {

    private static final int MAX_DEPTH = 5;
    private static final Comparator<CategoryDefinition> DISPLAY_ORDER = Comparator
            .comparingInt(CategoryDefinition::sortOrder)
            .thenComparing(CategoryDefinition::name)
            .thenComparing(CategoryDefinition::code)
            .thenComparingLong(CategoryDefinition::id);

    private final CategoryRepository repository;

    public CategoryTreeService(CategoryRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<CategoryTreeNode> getTree() {
        List<CategoryDefinition> categories = repository.findEnabled();
        Map<Long, CategoryDefinition> byId = indexAndValidate(categories);
        Map<Long, List<CategoryDefinition>> childrenByParent = new HashMap<>();
        List<CategoryDefinition> roots = new ArrayList<>();

        for (CategoryDefinition category : categories) {
            if (category.parentId() == null) {
                roots.add(category);
            } else if (byId.containsKey(category.parentId())) {
                childrenByParent
                        .computeIfAbsent(category.parentId(), ignored -> new ArrayList<>())
                        .add(category);
            }
        }

        roots.sort(DISPLAY_ORDER);
        childrenByParent.values().forEach(children -> children.sort(DISPLAY_ORDER));
        return roots.stream()
                .map(root -> toTree(root, childrenByParent))
                .toList();
    }

    private Map<Long, CategoryDefinition> indexAndValidate(List<CategoryDefinition> categories) {
        Map<Long, CategoryDefinition> byId = new LinkedHashMap<>();
        for (CategoryDefinition category : categories) {
            if (byId.put(category.id(), category) != null) {
                throw corruptTree("duplicate category id");
            }
        }

        for (CategoryDefinition category : categories) {
            Set<Long> path = new HashSet<>();
            CategoryDefinition current = category;
            int depth = 0;
            while (current != null) {
                if (!path.add(current.id())) {
                    throw corruptTree("category cycle");
                }
                depth++;
                if (depth > MAX_DEPTH) {
                    throw corruptTree("category depth exceeds " + MAX_DEPTH);
                }
                current = current.parentId() == null ? null : byId.get(current.parentId());
            }
        }
        return byId;
    }

    private CategoryTreeNode toTree(
            CategoryDefinition category,
            Map<Long, List<CategoryDefinition>> childrenByParent) {
        List<CategoryTreeNode> children = childrenByParent
                .getOrDefault(category.id(), List.of())
                .stream()
                .map(child -> toTree(child, childrenByParent))
                .toList();
        return new CategoryTreeNode(
                category.id(), category.code(), category.name(), category.level(), children);
    }

    private IllegalStateException corruptTree(String reason) {
        return new IllegalStateException("Catalog category tree is invalid: " + reason);
    }
}
