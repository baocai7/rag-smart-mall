// 声明 com.example.smartmall.shared.trace 包，归属请求追踪工具。
package com.example.smartmall.shared.trace;

// 引入 BigInteger，用于大整数或精确小数计算。
import java.math.BigInteger;
// 引入 SecureRandom，用于密码学随机数及密钥处理。
import java.security.SecureRandom;
// 引入 Clock，用于时间表示与可替换时钟。
import java.time.Clock;

// 将 48 位毫秒时间和 80 位安全随机数编码为 26 位 Crockford Base32 追踪号。
public class TraceIdGenerator {

    // 定义 CROCKFORD_BASE32 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final char[] CROCKFORD_BASE32 =
            // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
            "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
    // 定义 BASE_MASK 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final BigInteger BASE_MASK = BigInteger.valueOf(31);

    // 保存时钟（Clock）；由构造器或依赖注入提供。
    private final Clock clock;
    // 保存安全随机数生成器（SecureRandom）；由构造器或依赖注入提供。
    private final SecureRandom random;

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public TraceIdGenerator() {
        // 通过 `this(Clock.systemUTC(), new SecureRandom())` 完成当前依赖调用或数据转换。
        this(Clock.systemUTC(), new SecureRandom());
    }

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public TraceIdGenerator(Clock clock, SecureRandom random) {
        // 保存时钟，供当前对象后续方法使用。
        this.clock = clock;
        // 保存安全随机数生成器，供当前对象后续方法使用。
        this.random = random;
    }

    // 编码 6 字节毫秒时间和 10 字节随机数，得到 26 字符的 Crockford Base32 追踪号。
    public String next() {
        // 分配 128 位原始追踪号：前 48 位时间，后 80 位随机数。
        byte[] value = new byte[16];
        // 读取毫秒时间戳，编码到追踪号前 6 个字节。
        long timestamp = clock.millis();
        // 从时间区最低字节向高位依次写入，形成 6 字节大端时间编码。
        for (int index = 5; index >= 0; index--) {
            // 取当前时间戳的低 8 位，写入对应字节位置。
            value[index] = (byte) timestamp;
            // 无符号右移 8 位，为下一轮取更高字节做准备。
            timestamp >>>= 8;
        }

        // 为随机部分分配 10 字节，即 80 位随机熵。
        byte[] entropy = new byte[10];
        // 用安全随机数填充字节数组，作为追踪号的随机部分。
        random.nextBytes(entropy);
        // 按指定偏移复制随机字节到追踪号原始数组。
        System.arraycopy(entropy, 0, value, 6, entropy.length);

        // 将 16 字节原始追踪号按正整数处理，避免最高位被解释为符号位。
        BigInteger number = new BigInteger(1, value);
        // 为 26 个 Base32 字符分配结果数组。
        char[] encoded = new char[26];
        // 在 `index >= 0` 成立期间重复处理当前逻辑。
        for (int index = encoded.length - 1; index >= 0; index--) {
            // 取整数最低 5 位作为 Base32 字母表下标，写入当前字符。
            encoded[index] = CROCKFORD_BASE32[number.and(BASE_MASK).intValue()];
            // 右移 5 位，准备编码下一组 Base32 字符。
            number = number.shiftRight(5);
        }
        // 把字符数组转换为最终 26 字符追踪号。
        return new String(encoded);
    }
}
