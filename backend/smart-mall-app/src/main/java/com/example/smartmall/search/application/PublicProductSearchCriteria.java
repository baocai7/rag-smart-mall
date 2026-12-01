// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 保存公开搜索HTTP参数的原始字符串；应用服务统一解析金额、布尔值、模式、排序和分页。
public record PublicProductSearchCriteria(String q, String categoryId, String brand, String minPrice,
        // 声明或传递maxPrice（价格上界）、onSaleOnly（公开搜索只看上架的确认条件）、onlyInStock（仅有库存条件）、sort（服务端排序策略）、page（页码或单路结果页）、size（每页条数）、mode（实际检索模式），保持调用参数与当前业务范围一致。
        String maxPrice, String onSaleOnly, String onlyInStock, String sort, String page, String size, String mode) { }
