// 本文件属于履约模块的领域数据与规则契约包。
package com.example.smartmall.fulfillment.domain;

// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;

// 封装队列中的订单仓库分组及剩余预占商品和收件密文。
public record FulfillmentOrderGroup(
        // 声明订单编号。
        long orderId,
        // 声明订单业务号。
        String orderNo,
        // 声明当前状态。
        String status,
        // 声明支付成功时间。
        Instant paidAt,
        // 声明记录创建时间。
        Instant createdAt,
        // 声明数据版本号。
        int version,
        // 声明仓库编号。
        long warehouseId,
        // 声明仓库编码。
        String warehouseCode,
        // 声明仓库名称。
        String warehouseName,
        // 声明收货人姓名密文。
        byte[] receiverCipher,
        // 声明收货联系电话密文。
        byte[] phoneCipher,
        // 声明省级区划编码。
        String provinceCode,
        // 声明市级区划编码。
        String cityCode,
        // 声明区县区划编码。
        String districtCode,
        // 声明详细地址密文。
        byte[] detailCipher,
        // 声明商品明细集合。
        List<Line> lines) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public FulfillmentOrderGroup {
        // 复制收货人姓名密文的字节内容，保护已形成的快照不被外部修改。
        receiverCipher = receiverCipher.clone();
        // 复制收货联系电话密文的字节内容，保护已形成的快照不被外部修改。
        phoneCipher = phoneCipher.clone();
        // 复制详细地址密文的字节内容，保护已形成的快照不被外部修改。
        detailCipher = detailCipher.clone();
        // 将商品明细集合保存为只读副本，避免调用方修改集合内容。
        lines = List.copyOf(lines);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 返回收货人密文字节副本以保护快照。
    public byte[] receiverCipher() {
        // 返回收货人姓名密文的独立字节副本，防止调用方修改内部数组。
        return receiverCipher.clone();
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 返回联系电话密文字节副本以保护快照。
    public byte[] phoneCipher() {
        // 返回收货联系电话密文的独立字节副本，防止调用方修改内部数组。
        return phoneCipher.clone();
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 返回详细地址密文字节副本以保护快照。
    public byte[] detailCipher() {
        // 返回详细地址密文的独立字节副本，防止调用方修改内部数组。
        return detailCipher.clone();
    }

    // 封装当前业务明细中的商品编号数量金额或展示字段，供本层逐项映射。
    public record Line(
            // 声明订单明细编号。
            long orderItemId,
            // 声明规格商品编号。
            long skuId,
            // 声明规格编码。
            String skuCode,
            // 声明商品标题。
            String title,
            // 声明商品规格 JSON。
            String specJson,
            // 声明原订购数量。
            int orderedQuantity,
            // 声明尚未发出的预占数量。
            int remainingQuantity) {
    }
}
