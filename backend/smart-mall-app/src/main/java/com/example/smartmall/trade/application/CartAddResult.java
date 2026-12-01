// 本文件属于交易模块的业务用例编排包。
package com.example.smartmall.trade.application;

// 引入 CartSnapshot，用于保存购物车商品行及重新汇总后的数量金额和勾选状态。
import com.example.smartmall.trade.domain.CartSnapshot;

// 封装加入购物车后的完整快照及是否创建新条目的标记。
public record CartAddResult(CartSnapshot cart, boolean created) {
}
