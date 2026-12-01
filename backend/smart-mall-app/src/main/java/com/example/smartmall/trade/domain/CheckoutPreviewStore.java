// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 使用 Duration 表示或计算业务时间。
import java.time.Duration;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;

// 结算预览快照的限时保存查找与失效端口。
public interface CheckoutPreviewStore {

    // 将结算预览快照序列化并设置限时存储。
    void save(String token, CheckoutPreviewSnapshot snapshot, Duration ttl);

    // 读取并反序列化结算预览快照。
    Optional<CheckoutPreviewSnapshot> find(String token);

    // 按凭证删除已消费的结算预览快照。
    void delete(String token);
}
