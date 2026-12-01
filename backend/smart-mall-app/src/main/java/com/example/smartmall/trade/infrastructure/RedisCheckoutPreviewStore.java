// 本文件属于交易模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.trade.infrastructure;

// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CheckoutPreviewSnapshot，用于保存预览时用户地址版本商品价格数量金额及有效期，作为后续下单的比对依据。
import com.example.smartmall.trade.domain.CheckoutPreviewSnapshot;
// 引入 CheckoutPreviewStore，用于结算预览快照的限时保存查找与失效端口。
import com.example.smartmall.trade.domain.CheckoutPreviewStore;
// 引入 ObjectMapper，用于将快照事件或测试载荷转换为 JSON 的工具。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 StandardCharsets，供本文件的业务数据访问或测试协作使用。
import java.nio.charset.StandardCharsets;
// 使用 MessageDigest 生成安全随机凭证或计算请求摘要。
import java.security.MessageDigest;
// 使用 NoSuchAlgorithmException 生成安全随机凭证或计算请求摘要。
import java.security.NoSuchAlgorithmException;
// 使用 Duration 表示或计算业务时间。
import java.time.Duration;
// 使用 HexFormat 保存集合可选结果或处理编码。
import java.util.HexFormat;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 Logger 记录业务运行和异常日志。
import org.slf4j.Logger;
// 使用 LoggerFactory 记录业务运行和异常日志。
import org.slf4j.LoggerFactory;
// 使用 StringRedisTemplate 存储预览快照或协调下单锁。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 Repository，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Repository;

// 注册数据库访问适配器，便于注入及异常转换。
@Repository
// 在 Redis 中限时保存和读取结算预览快照，并将依赖故障转换为业务异常。
public class RedisCheckoutPreviewStore implements CheckoutPreviewStore {

    // 为当前类创建日志记录器，用于记录扫描结果或依赖异常。
    private static final Logger LOG = LoggerFactory.getLogger(RedisCheckoutPreviewStore.class);
    // 准备结算预览快照的 Redis 键前缀：固定文本“smart-mall:checkout-preview:v1:”。
    private static final String KEY_PREFIX = "smart-mall:checkout-preview:v1:";

    // 保存Redis 字符串操作入口依赖或数据，供本类方法复用。
    private final StringRedisTemplate redisTemplate;
    // 保存JSON 序列化与反序列化工具依赖或数据，供本类方法复用。
    private final ObjectMapper objectMapper;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public RedisCheckoutPreviewStore(
            // 声明Redis 字符串操作入口。
            StringRedisTemplate redisTemplate,
            // 声明JSON 序列化与反序列化工具。
            ObjectMapper objectMapper) {
        // 保存构造注入的Redis 字符串操作入口，供后续业务步骤复用。
        this.redisTemplate = redisTemplate;
        // 保存构造注入的JSON 序列化与反序列化工具，供后续业务步骤复用。
        this.objectMapper = objectMapper;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 将结算预览快照序列化并设置限时存储。
    public void save(String token, CheckoutPreviewSnapshot snapshot, Duration ttl) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 把序列化的预览快照写入 Redis，并使用配置的有效期自动失效。
            redisTemplate.opsForValue().set(
                    // 按调用顺序传入以固定前缀构造结算预览 Redis 存储键所得结果、将业务字段序列化为 JSON 文本供快照或事件保存所得结果、预览快照的有效时长。
                    key(token), objectMapper.writeValueAsString(snapshot), ttl);
        // 捕获 Exception exception，按该业务入口的失败语义处理。
        } catch (Exception exception) {
            // 记录本次业务结果或依赖失败的必要上下文，便于定位问题。
            LOG.warn("checkout_preview_write_failed userId={} exceptionType={}",
                    // 按调用顺序传入编号的无符号文本，避免前端直接接收大整数、仅取异常类型名作为日志信息，避免输出底层敏感连接详情所得结果。
                    Long.toUnsignedString(snapshot.userId()), exception.getClass().getSimpleName());
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw unavailable();
        }
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 读取并反序列化结算预览快照。
    public Optional<CheckoutPreviewSnapshot> find(String token) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备待处理的输入值：取得 Redis 字符串值操作入口所得结果。
            String value = redisTemplate.opsForValue().get(key(token));
            // 待处理的输入值未找到或未提供时进入错误或缺省处理。
            if (value == null) {
                // 没有找到符合条件的业务记录，返回空的 Optional 让上层决定缺省值或资源错误。
                return Optional.empty();
            }
            // 返回构造当前测试声明的值或参数组合所得结果。
            return Optional.of(objectMapper.readValue(value, CheckoutPreviewSnapshot.class));
        // 捕获 Exception exception，按该业务入口的失败语义处理。
        } catch (Exception exception) {
            // 记录本次业务结果或依赖失败的必要上下文，便于定位问题。
            LOG.warn("checkout_preview_read_failed exceptionType={}", exception.getClass().getSimpleName());
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw unavailable();
        }
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 按凭证删除已消费的结算预览快照。
    public void delete(String token) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 按凭证删除已消费的结算预览快照。
            redisTemplate.delete(key(token));
        // 捕获 Exception exception，按该业务入口的失败语义处理。
        } catch (Exception exception) {
            // 记录本次业务结果或依赖失败的必要上下文，便于定位问题。
            LOG.warn("checkout_preview_delete_failed exceptionType={}", exception.getClass().getSimpleName());
            // 依赖或事务不可用，转换为本接口约定的依赖故障错误。
            throw unavailable();
        }
    }

    // 以固定前缀构造结算预览 Redis 存储键。
    private String key(String token) {
        // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
        try {
            // 准备SHA-256 摘要字节：SHA-256 算法生成的输入字节摘要。
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    // 在当前参数位置传入按指定字符集编码后的文本字节。
                    .digest(token.getBytes(StandardCharsets.US_ASCII));
            // 返回构造当前测试声明的值或参数组合所得结果。
            return KEY_PREFIX + HexFormat.of().formatHex(digest);
        // 捕获 NoSuchAlgorithmException exception，按该业务入口的失败语义处理。
        } catch (NoSuchAlgorithmException exception) {
            // 关键持久化结果或内部数据不符合预期时中止，避免把异常状态返回为成功。
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    // 将依赖或事务故障表示为依赖不可用错误，保留该接口的固定错误说明。
    private ApiException unavailable() {
        // 返回对应业务异常对象，交由调用方抛出。
        return new ApiException(
                // 在当前参数位置传入依赖暂不可用。
                ErrorCode.DEPENDENCY_UNAVAILABLE,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Checkout preview storage is temporarily unavailable.");
    }
}
