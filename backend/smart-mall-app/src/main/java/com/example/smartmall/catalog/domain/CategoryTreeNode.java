package com.example.smartmall.catalog.domain;

import java.util.List;

public record CategoryTreeNode(
        long id,
        String code,
        String name,
        int level,
        List<CategoryTreeNode> children) {

    public CategoryTreeNode {
        children = List.copyOf(children);
    }
}
