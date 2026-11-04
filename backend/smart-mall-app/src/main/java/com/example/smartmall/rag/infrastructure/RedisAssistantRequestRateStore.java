package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.domain.AssistantRequestRateStore;
import com.example.smartmall.shared.error.*;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/** One key, server-clock UTC hour, atomic check/increment; publishing limits never resets this ledger. */
@Component
public class RedisAssistantRequestRateStore implements AssistantRequestRateStore {
    private static final String PREFIX="smart-mall:assistant:hourly:v1:";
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
    private final StringRedisTemplate redis;
    public RedisAssistantRequestRateStore(StringRedisTemplate redis){this.redis=redis;}
    @Override public void consume(String fingerprint,int limit) {
        if(fingerprint==null || !fingerprint.matches("[0-9a-f]{64}") || limit<1 || limit>100000)throw new IllegalArgumentException("Invalid assistant request ledger input.");
        try {
            String result=redis.execute(CONSUME,List.of(PREFIX+fingerprint),Integer.toString(limit));
            if("1:0".equals(result))return;
            if(result!=null && result.startsWith("0:")) {
                long seconds=Long.parseLong(result.substring(2));
                if(seconds>=1 && seconds<=3600)throw new RateLimitException(seconds);
            }
            throw unavailable();
        }catch(DataAccessException | NumberFormatException failure){throw unavailable();}
    }
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Assistant request rate control is temporarily unavailable.");}
}
