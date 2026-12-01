// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.AssistantRequestRateStore;
// 引入统一业务错误，向上区分限流、状态冲突和依赖不可用。
import com.example.smartmall.shared.error.*;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.List;
// 识别存储访问故障，映射为统一依赖不可用错误。
import org.springframework.dao.DataAccessException;
// 引入字符串 Redis 客户端，访问受限快照、回放列表或租约。
import org.springframework.data.redis.core.StringRedisTemplate;
// 引入 Redis Lua 脚本封装，在服务端原子执行多步校验和更新。
import org.springframework.data.redis.core.script.DefaultRedisScript;
// 引入 Spring 组件标记，使适配器可被容器发现与注入。
import org.springframework.stereotype.Component;

/** One key, server-clock UTC hour, atomic check/increment; publishing limits never resets this ledger. */
// 注册为 Spring 组件，由容器管理并注入调用方。
@Component
// 以 Redis 服务端 UTC 整点窗口原子扣减助手请求额度，异常时拒绝放行。
public class RedisAssistantRequestRateStore implements AssistantRequestRateStore {
    // 按请求方指纹隔离小时请求账本的 Redis 版本前缀。
    private static final String PREFIX="smart-mall:assistant:hourly:v1:";
    // Lua 使用 Redis TIME 计算 UTC 小时窗口；校验已有哈希的字段、数值及 TTL，原子检查额度、加一并在下一整点过期。返回 1:0 表示成功，0:秒数表示超限，X 表示账本损坏。
    private static final DefaultRedisScript<String> CONSUME=new DefaultRedisScript<>("""
            local time=redis.call('TIME')
            local now=tonumber(time[1])+tonumber(time[2])/1000000
            local window=math.floor(now/3600)*3600
            local reset=window+3600
            local limit=tonumber(ARGV[1])
            local count=0
            local function canonical(value, maximum, length)
              if not value or string.len(value)>length or not string.match(value,'^%d+$') then return nil end
              if string.len(value)>1 and string.sub(value,1,1)=='0' then return nil end
              local number=tonumber(value)
              if not number or number<0 or number>maximum then return nil end
              return number
            end
            if redis.call('EXISTS',KEYS[1])==1 then
              if redis.call('HLEN',KEYS[1])~=2 then return 'X' end
              local values=redis.call('HMGET',KEYS[1],'w','c')
              local storedWindow=canonical(values[1],999999999999,12)
              local storedCount=canonical(values[2],100000,6)
              local ttl=redis.call('PTTL',KEYS[1])
              if not storedWindow or not storedCount or storedWindow%3600~=0 or storedWindow>window or ttl<0 or ttl>3600000 then return 'X' end
              if storedWindow==window then count=storedCount end
            end
            if count>=limit then return '0:'..tostring(math.max(1,math.ceil(reset-now))) end
            redis.call('HSET',KEYS[1],'w',string.format('%.0f',window),'c',tostring(count+1))
            redis.call('PEXPIREAT',KEYS[1],reset*1000)
            return '1:0'
            """,String.class);
    // Redis 字符串访问入口，用于执行原子脚本及有界读取。
    private final StringRedisTemplate redis;
    // 保存注入的 JDBC 访问依赖，供本适配器执行参数化持久化操作。
    public RedisAssistantRequestRateStore(StringRedisTemplate redis){this.redis=redis;}
    // 校验请求方指纹和额度后原子消耗小时额度；超限返回重试秒数，存储异常返回依赖不可用。
    @Override public void consume(String fingerprint,int limit) {
        // 请求方指纹必须是 64 位小写十六进制摘要，小时额度限制在 1 到 100000。
        if(fingerprint==null || !fingerprint.matches("[0-9a-f]{64}") || limit<1 || limit>100000)throw new IllegalArgumentException("Invalid assistant request ledger input.");
        try {
            // 以请求方指纹定位账本，由 Lua 原子判断当前 UTC 小时额度并计数。
            String result=redis.execute(CONSUME,List.of(PREFIX+fingerprint),Integer.toString(limit));
            // 脚本明确返回成功标记才允许请求继续。
            if("1:0".equals(result))return;
            // 脚本返回超限前缀时，解析距离小时窗口结束的重试秒数。
            if(result!=null && result.startsWith("0:")) {
                // 从脚本超限结果读取等待时长。
                long seconds=Long.parseLong(result.substring(2));
                // 只接受一小时范围内的等待秒数，并转为统一限流异常。
                if(seconds>=1 && seconds<=3600)throw new RateLimitException(seconds);
            }
            // 构造依赖不可用错误，避免 Redis 或数据损坏时继续执行受控业务。
            throw unavailable();
        // Redis 访问失败或返回值损坏时，按限流依赖不可用处理。
        }catch(DataAccessException | NumberFormatException failure){throw unavailable();}
    }
    // 构造依赖不可用错误，避免 Redis 或数据损坏时继续执行受控业务。
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Assistant request rate control is temporarily unavailable.");}
}
