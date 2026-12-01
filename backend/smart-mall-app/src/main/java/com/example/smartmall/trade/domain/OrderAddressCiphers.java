// 本文件属于交易模块的领域数据与规则契约包。
package com.example.smartmall.trade.domain;

// 使用 Arrays 保存集合可选结果或处理编码。
import java.util.Arrays;

// 封装订单固化的收货地址密文和摘要，以字节副本保护快照不被外部修改。
public record OrderAddressCiphers(
        // 声明收货人姓名密文。
        byte[] receiverCipher,
        // 声明收货联系电话密文。
        byte[] phoneCipher,
        // 声明收货联系电话摘要。
        byte[] phoneHash,
        // 声明省级区划编码。
        String provinceCode,
        // 声明市级区划编码。
        String cityCode,
        // 声明区县区划编码。
        String districtCode,
        // 声明详细地址密文。
        byte[] detailCipher,
        // 声明地址快照摘要。
        byte[] snapshotHash) {

    // 构造记录时校验边界或复制可变数据，保证保存后的快照有效且不受外部修改。
    public OrderAddressCiphers {
        // 复制收货人姓名密文的字节内容，保护已形成的快照不被外部修改。
        receiverCipher = receiverCipher.clone();
        // 复制收货联系电话密文的字节内容，保护已形成的快照不被外部修改。
        phoneCipher = phoneCipher.clone();
        // 复制收货联系电话摘要的字节内容，保护已形成的快照不被外部修改。
        phoneHash = phoneHash.clone();
        // 复制详细地址密文的字节内容，保护已形成的快照不被外部修改。
        detailCipher = detailCipher.clone();
        // 复制地址快照摘要的字节内容，保护已形成的快照不被外部修改。
        snapshotHash = snapshotHash.clone();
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
    // 返回联系电话摘要副本以保护快照。
    public byte[] phoneHash() {
        // 返回收货联系电话摘要的独立字节副本，防止调用方修改内部数组。
        return phoneHash.clone();
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 返回详细地址密文字节副本以保护快照。
    public byte[] detailCipher() {
        // 返回详细地址密文的独立字节副本，防止调用方修改内部数组。
        return detailCipher.clone();
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 返回内部摘要的独立字节副本，避免调用方改变快照或幂等判断依据。
    public byte[] snapshotHash() {
        // 返回地址快照摘要的独立字节副本，防止调用方修改内部数组。
        return snapshotHash.clone();
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 比较记录各业务字段，字节数组按内容比较。
    public boolean equals(Object other) {
        // 当当前对象等于传入的待比较对象时处理此分支。
        if (this == other) {
            // 返回与全部业务字段及数组内容对应的相等判断结果。
            return true;
        }
        // 传入对象不是同一种记录类型时直接判定不相等。
        if (!(other instanceof OrderAddressCiphers that)) {
            // 返回与全部业务字段及数组内容对应的相等判断结果。
            return false;
        }
        // 返回与全部业务字段及数组内容对应的相等判断结果。
        return Arrays.equals(receiverCipher, that.receiverCipher)
                // 同时比较收货联系电话密文，确保记录相等判断覆盖该内容。
                && Arrays.equals(phoneCipher, that.phoneCipher)
                // 同时比较收货联系电话摘要，确保记录相等判断覆盖该内容。
                && Arrays.equals(phoneHash, that.phoneHash)
                // 同时比较省级区划编码，确保记录相等判断覆盖该内容。
                && provinceCode.equals(that.provinceCode)
                // 同时比较市级区划编码，确保记录相等判断覆盖该内容。
                && cityCode.equals(that.cityCode)
                // 同时比较区县区划编码，确保记录相等判断覆盖该内容。
                && districtCode.equals(that.districtCode)
                // 同时比较详细地址密文，确保记录相等判断覆盖该内容。
                && Arrays.equals(detailCipher, that.detailCipher)
                // 同时比较地址快照摘要，确保记录相等判断覆盖该内容。
                && Arrays.equals(snapshotHash, that.snapshotHash);
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按与相等判断一致的字段计算哈希值。
    public int hashCode() {
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        int result = Arrays.hashCode(receiverCipher);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Arrays.hashCode(phoneCipher);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Arrays.hashCode(phoneHash);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + provinceCode.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + cityCode.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + districtCode.hashCode();
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Arrays.hashCode(detailCipher);
        // 将按与相等判断一致的字段计算哈希值所得结果纳入哈希累计值，与相等判断保持一致。
        result = 31 * result + Arrays.hashCode(snapshotHash);
        // 返回与全部业务字段及数组内容对应的累计哈希值。
        return result;
    }
}
