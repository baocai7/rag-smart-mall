// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 商品搜索只读端口，由适配器查询已发布别名，不提供MySQL全表扫描回退。
public interface ProductSearchStore {
    // 根据当前用例执行有界检索，并校验结果符合该模块的候选和分页约定。
    ProductSearchPage search(ProductSearchIndexContract contract, ProductSearchQuery query);
}
