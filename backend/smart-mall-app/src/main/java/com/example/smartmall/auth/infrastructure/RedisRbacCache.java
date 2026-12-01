// 声明RbacCache所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 AuthorizationSnapshot：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.AuthorizationSnapshot;
// 引入 RbacCache：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.RbacCache;
// 引入 ObjectMapper：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Optional：使用集合、可选值、编码及文本工具。
import java.util.Optional;
// 引入 Logger：记录后台处理或依赖故障的诊断日志。
import org.slf4j.Logger;
// 引入 LoggerFactory：记录后台处理或依赖故障的诊断日志。
import org.slf4j.LoggerFactory;
// 引入 StringRedisTemplate：访问 Redis 缓存或执行原子脚本。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;

// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// 权限缓存适配：用 JSON 保存按用户隔离的授权快照和 TTL；读取异常或身份不符时删除异常值并作为未命中处理。
public class RedisRbacCache implements RbacCache {

    // 约定 LOG：本实现的诊断日志入口。
    private static final Logger LOG = LoggerFactory.getLogger(RedisRbacCache.class);
    // 约定 KEY_PREFIX：当前用途在 Redis 中的键前缀。
    private static final String KEY_PREFIX = "smart-mall:rbac:v1:user:";

    // 声明Redis 字符串访问器依赖，由构造器注入后供业务使用。
    private final StringRedisTemplate redisTemplate;
    // 声明JSON 编解码器依赖，由构造器注入后供业务使用。
    private final ObjectMapper objectMapper;
    // 声明角色权限绑定配置依赖，由构造器注入后供业务使用。
    private final RbacProperties properties;

    // 通过构造器接收RbacCache所需依赖，并保存供后续业务调用。
    public RedisRbacCache(
            // 接收Redis 字符串访问器，供本方法或记录组件使用。
            StringRedisTemplate redisTemplate,
            // 接收JSON 编解码器，供本方法或记录组件使用。
            ObjectMapper objectMapper,
            // 接收角色权限绑定配置，供本方法或记录组件使用。
            RbacProperties properties) {
        // 保存Redis 字符串访问器依赖或配置，供实例方法复用。
        this.redisTemplate = redisTemplate;
        // 保存JSON 编解码器依赖或配置，供实例方法复用。
        this.objectMapper = objectMapper;
        // 保存角色权限绑定配置依赖或配置，供实例方法复用。
        this.properties = properties;
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // find。
    public Optional<AuthorizationSnapshot> find(long userId) {
        // 取得生成按用户隔离的 Redis 权限缓存键的结果，保存为缓存键或参数键名供后续使用。
        String key = key(userId);
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 取得Redis 字符串访问器经 opsForValue 处理得到的业务值，保存为当前待校验值供后续使用。
            String value = redisTemplate.opsForValue().get(key);
            // 若当前待校验值为空，进入此分支处理。
            if (value == null) {
                // 将查询命中或缺失转换为显式可选结果返回。
                return Optional.empty();
            }
            // 取得JSON 编解码器经 readValue 处理得到的业务值，保存为本次读取结果快照供后续使用。
            AuthorizationSnapshot snapshot = objectMapper.readValue(value, AuthorizationSnapshot.class);
            // 若当前数据与业务边界比较所得的判定，进入此分支处理。
            if (snapshot.userId() != userId) {
                // 传入尝试删除异常缓存值，清理失败只记录诊断日志的结果，对应上方调用或结果构造中的参数。
                safeDelete(key);
                // 将查询命中或缺失转换为显式可选结果返回。
                return Optional.empty();
            }
            // 将查询命中或缺失转换为显式可选结果返回。
            return Optional.of(snapshot);
        // 捕获本次处理失败，执行下方错误转换、失败标记或资源清理。
        } catch (Exception exception) {
            // 记录事件标识和诊断参数，供定位后台处理或依赖故障。
            LOG.warn("rbac_cache_read_failed userId={} exceptionType={}",
                    // 传入ID 的无符号十进制文本，避免前端数字精度丢失、exception经 getClass 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                    Long.toUnsignedString(userId), exception.getClass().getSimpleName());
            // 传入尝试删除异常缓存值，清理失败只记录诊断日志的结果，对应上方调用或结果构造中的参数。
            safeDelete(key);
            // 将查询命中或缺失转换为显式可选结果返回。
            return Optional.empty();
        }
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 写入权限快照及其缓存有效期。
    public void put(AuthorizationSnapshot snapshot) {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 把权限快照 JSON 与配置的 TTL 一起写入按用户隔离的 Redis 键。
            redisTemplate.opsForValue().set(
                    // 传入生成按用户隔离的 Redis 权限缓存键的结果，对应上方调用或结果构造中的参数。
                    key(snapshot.userId()),
                    // 传入业务对象序列化后的 JSON 文本，对应上方调用或结果构造中的参数。
                    objectMapper.writeValueAsString(snapshot),
                    // 传入角色权限绑定配置中的cacheTtl，对应上方调用或结果构造中的参数。
                    properties.cacheTtl());
        // 捕获本次处理失败，执行下方错误转换、失败标记或资源清理。
        } catch (Exception exception) {
            // 记录事件标识和诊断参数，供定位后台处理或依赖故障。
            LOG.warn("rbac_cache_write_failed userId={} exceptionType={}",
                    // 传入ID 的无符号十进制文本，避免前端数字精度丢失、exception经 getClass 处理得到的业务值，按上方方法或记录构造器的参数顺序绑定。
                    Long.toUnsignedString(snapshot.userId()), exception.getClass().getSimpleName());
        }
    }

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 使用户权限快照缓存失效。
    public void invalidate(long userId) {
        // 删除本次用户或测试范围内的 Redis 键，使旧权限快照或夹具缓存失效。
        redisTemplate.delete(key(userId));
    }

    // 尝试删除异常缓存值，清理失败只记录诊断日志。
    private void safeDelete(String key) {
        // 将依赖调用置于异常处理边界内，按后续分支转换或保留错误。
        try {
            // 删除本次用户或测试范围内的 Redis 键，使旧权限快照或夹具缓存失效。
            redisTemplate.delete(key);
        // 处理运行时失败；按本分支释放资源、记录清理故障或保持原异常。
        } catch (RuntimeException exception) {
            // 记录事件标识和诊断参数，供定位后台处理或依赖故障。
            LOG.warn("rbac_cache_cleanup_failed exceptionType={}", exception.getClass().getSimpleName());
        }
    }

    // 生成按用户隔离的 Redis 权限缓存键。
    private String key(long userId) {
        // 返回按当前业务参数计算或拼接得到的值。
        return KEY_PREFIX + Long.toUnsignedString(userId);
    }
}
