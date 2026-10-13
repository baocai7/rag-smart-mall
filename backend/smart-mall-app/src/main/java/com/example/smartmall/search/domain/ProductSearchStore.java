package com.example.smartmall.search.domain;

public interface ProductSearchStore {
    ProductSearchPage search(ProductSearchIndexContract contract, ProductSearchQuery query);
}
