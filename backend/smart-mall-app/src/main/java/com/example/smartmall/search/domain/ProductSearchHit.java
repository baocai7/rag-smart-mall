// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入BigDecimal，精确表示金额或检查无符号ID范围。
import java.math.BigDecimal;

/** Search projection fields; price and stock are hints, never checkout facts. */
// 商品索引命中投影；价格和库存只作搜索提示，不能当作结算或库存承诺。
public record ProductSearchHit(
        // 声明或传递productId（商品标识），保持调用参数与当前业务范围一致。
        String productId,
        // 声明或传递title（商品标题），保持调用参数与当前业务范围一致。
        String title,
        // 声明或传递brandName（品牌名称），保持调用参数与当前业务范围一致。
        String brandName,
        // 声明或传递categoryId（类目标识），保持调用参数与当前业务范围一致。
        String categoryId,
        // 声明或传递priceMin（最低SKU价格），保持调用参数与当前业务范围一致。
        BigDecimal priceMin,
        // 声明或传递priceMax（最高SKU价格），保持调用参数与当前业务范围一致。
        BigDecimal priceMax,
        // 声明或传递stockAvailable（索引库存提示），保持调用参数与当前业务范围一致。
        boolean stockAvailable,
        // 声明或传递status（当前状态），保持调用参数与当前业务范围一致。
        String status,
        // 声明或传递version（商品或索引版本），保持调用参数与当前业务范围一致。
        long version,
        // 声明或传递score（相关性分数），保持调用参数与当前业务范围一致。
        double score) {
    // 校验公开搜索命中的标识、上架状态、价格范围、版本与分数。
    public ProductSearchHit {
        // 命中必须是有效商品和类目ID、非空标题、上架状态、合法价格和有限分数。
        if (!validId(productId) || title == null || title.isBlank()
                // 公开结果只接受ON_SALE投影和有效类目标识。
                || !"ON_SALE".equals(status) || !validId(categoryId)
                // 最低/最高价都必须非负、精度合法且在数据库范围内。
                || !validPrice(priceMin) || !validPrice(priceMax)
                // 最低价不得大于最高价，业务版本不能为负，分数不能是NaN或无穷大。
                || priceMin.compareTo(priceMax) > 0 || version < 0 || !Double.isFinite(score)) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalArgumentException("Product search hit is invalid.");
        }
    }

    // 检查商品标识的十进制格式和有符号long存储范围。
    private static boolean validId(String value) {
        // ID必须为1到19位的规范正十进制，否则直接判定无效。
        if (value == null || !value.matches("[1-9][0-9]{0,18}")) { return false; }
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 返回本步骤结果：检查商品标识的十进制格式和有符号long存储范围。
            return Long.parseLong(value) > 0;
        // 将格式、范围或契约校验失败转换为此入口约定的安全错误。
        } catch (NumberFormatException exception) {
            // 返回否定结果。
            return false;
        }
    }

    // 检查金额非负、最多两位小数且不超过数据库金额上限。
    private static boolean validPrice(BigDecimal value) {
        // 返回本步骤结果：检查金额非负、最多两位小数且不超过数据库金额上限。
        return value != null && value.signum() >= 0 && value.stripTrailingZeros().scale() <= 2
                // 搜索价格提示不得超出9999999999.99。
                && value.compareTo(new BigDecimal("9999999999.99")) <= 0;
    }
}
