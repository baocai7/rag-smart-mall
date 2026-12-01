// 声明用户收货地址所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 OptionalLong：使用集合、可选值、编码及文本工具。
import java.util.OptionalLong;

// 定义用户收货地址端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface UserAddressRepository {

    // 锁定有效用户行，以串行化同一用户的地址写入。
    boolean lockActiveUser(long userId);

    // 从实时角色权限关系核实用户能否管理自己的地址。
    boolean canAccessOwnAddresses(long actorId);

    // 检查用户是否已有未删除地址。
    boolean hasActiveAddress(long userId);

    // 读取指定用户的未删除地址。
    List<StoredUserAddress> findActiveByOwner(long userId);

    // 同时限定所属用户和地址 ID，并锁定未删除地址。
    Optional<StoredUserAddress> lockActiveByOwner(long userId, long addressId);

    // 清除该用户现有地址的默认标记。
    void clearDefault(long userId);

    // 创建用户收货地址记录。
    void create(StoredUserAddress address);

    // 更新用户收货地址记录。
    void update(
            // 接收用户 ID，供本方法或记录组件使用。
            long userId,
            // 接收地址 ID，供本方法或记录组件使用。
            long addressId,
            // 接收收件人姓名密文，供本方法或记录组件使用。
            byte[] receiverCipher,
            // 接收联系电话密文，供本方法或记录组件使用。
            byte[] phoneCipher,
            // 接收联系电话查询摘要，供本方法或记录组件使用。
            byte[] phoneHash,
            // 接收省级行政区编码，供本方法或记录组件使用。
            String provinceCode,
            // 接收市级行政区编码，供本方法或记录组件使用。
            String cityCode,
            // 接收区县行政区编码，供本方法或记录组件使用。
            String districtCode,
            // 接收详细地址密文，供本方法或记录组件使用。
            byte[] detailCipher,
            // 接收地址标签，供本方法或记录组件使用。
            String addressLabel);

    // 将指定用户所属地址设为默认地址。
    void makeDefault(long userId, long addressId);

    // 标记地址已删除并取消默认标记。
    void softDelete(long userId, long addressId);

    // 选择另一条未删除地址作为默认地址候选。
    OptionalLong findReplacementDefault(long userId, long excludedAddressId);

    // 以不可变记录承载用户收货地址的 StoredUserAddress，供层间传递或形成快照。
    record StoredUserAddress(
            // 接收记录 ID，供本方法或记录组件使用。
            long id,
            // 接收用户 ID，供本方法或记录组件使用。
            long userId,
            // 接收收件人姓名密文，供本方法或记录组件使用。
            byte[] receiverCipher,
            // 接收联系电话密文，供本方法或记录组件使用。
            byte[] phoneCipher,
            // 接收联系电话查询摘要，供本方法或记录组件使用。
            byte[] phoneHash,
            // 接收省级行政区编码，供本方法或记录组件使用。
            String provinceCode,
            // 接收市级行政区编码，供本方法或记录组件使用。
            String cityCode,
            // 接收区县行政区编码，供本方法或记录组件使用。
            String districtCode,
            // 接收详细地址密文，供本方法或记录组件使用。
            byte[] detailCipher,
            // 接收地址标签，供本方法或记录组件使用。
            String addressLabel,
            // 接收是否默认地址，供本方法或记录组件使用。
            boolean defaultAddress) {

        // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
        public StoredUserAddress {
            // 更新收件人姓名密文为字节数组副本，隔离调用方对内部敏感数据的修改。
            receiverCipher = receiverCipher.clone();
            // 更新联系电话密文为字节数组副本，隔离调用方对内部敏感数据的修改。
            phoneCipher = phoneCipher.clone();
            // 更新联系电话查询摘要为字节数组副本，隔离调用方对内部敏感数据的修改。
            phoneHash = phoneHash.clone();
            // 更新详细地址密文为字节数组副本，隔离调用方对内部敏感数据的修改。
            detailCipher = detailCipher.clone();
        }

        // 实现接口或父类约定的方法，保持调用方使用统一契约。
        @Override
        // receiverCipher。
        public byte[] receiverCipher() {
            // 返回字节数组副本，避免调用方改写内部敏感数据。
            return receiverCipher.clone();
        }

        // 实现接口或父类约定的方法，保持调用方使用统一契约。
        @Override
        // phoneCipher。
        public byte[] phoneCipher() {
            // 返回字节数组副本，避免调用方改写内部敏感数据。
            return phoneCipher.clone();
        }

        // 实现接口或父类约定的方法，保持调用方使用统一契约。
        @Override
        // phoneHash。
        public byte[] phoneHash() {
            // 返回字节数组副本，避免调用方改写内部敏感数据。
            return phoneHash.clone();
        }

        // 实现接口或父类约定的方法，保持调用方使用统一契约。
        @Override
        // detailCipher。
        public byte[] detailCipher() {
            // 返回字节数组副本，避免调用方改写内部敏感数据。
            return detailCipher.clone();
        }
    }
}
