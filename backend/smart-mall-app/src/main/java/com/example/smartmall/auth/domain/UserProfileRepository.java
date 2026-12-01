// 声明用户个人资料所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.domain;

// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;

// 定义用户个人资料端口契约，将业务规则与数据库、缓存或加密实现解耦。
public interface UserProfileRepository {

    // 从实时角色权限关系核实用户能否访问自己的资料。
    boolean canAccessOwnProfile(long actorId);

    // 按 ID 查询仍有效的用户资料。
    Optional<StoredUserProfile> findActiveById(long userId);

    // 按用户 ID 和预期版本更新昵称，并递增资料版本。
    boolean updateNickname(long userId, String nickname, long expectedVersion);

    // 以不可变记录承载用户个人资料的 StoredUserProfile，供层间传递或形成快照。
    record StoredUserProfile(
            // 接收记录 ID，供本方法或记录组件使用。
            long id,
            // 接收规范化用户名，供本方法或记录组件使用。
            String username,
            // 接收手机号密文，供本方法或记录组件使用。
            byte[] mobileCipher,
            // 接收昵称，供本方法或记录组件使用。
            String nickname,
            // 接收状态编码，供本方法或记录组件使用。
            String status,
            // 接收版本号，供本方法或记录组件使用。
            long version) {

        // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
        public StoredUserProfile {
            // 更新手机号密文为字节数组副本，隔离调用方对内部敏感数据的修改。
            mobileCipher = mobileCipher == null ? null : mobileCipher.clone();
        }

        // 实现接口或父类约定的方法，保持调用方使用统一契约。
        @Override
        // mobileCipher。
        public byte[] mobileCipher() {
            // 返回字节数组副本，避免调用方改写内部敏感数据。
            return mobileCipher == null ? null : mobileCipher.clone();
        }
    }
}
