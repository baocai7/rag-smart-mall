package com.example.smartmall.integration;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.rag.infrastructure.RedisAssistantRequestRateStore;
import com.example.smartmall.shared.error.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class AssistantRequestRateRedisIT {
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name->false).withExposedPorts(6379);
    static LettuceConnectionFactory connections;
    static StringRedisTemplate redis;
    static RedisAssistantRequestRateStore store;
    static final String PREFIX="smart-mall:assistant:hourly:v1:";
    static final DefaultRedisScript<Long> CLOCK=new DefaultRedisScript<>("return tonumber(redis.call('TIME')[1])",Long.class);
    @BeforeAll static void connect(){connections=new LettuceConnectionFactory(REDIS.getHost(),REDIS.getMappedPort(6379));connections.afterPropertiesSet();redis=new StringRedisTemplate(connections);redis.afterPropertiesSet();store=new RedisAssistantRequestRateStore(redis);}
    @AfterAll static void close(){if(connections!=null)connections.destroy();}
    String fingerprint(){return UUID.randomUUID().toString().replace("-","")+UUID.randomUUID().toString().replace("-","");}
    long window(){return Objects.requireNonNull(redis.execute(CLOCK,List.of()))/3600*3600;}
    @BeforeEach void avoidBoundary()throws Exception {long left=3600-Objects.requireNonNull(redis.execute(CLOCK,List.of()))%3600;if(left<10)Thread.sleep((left+1)*1000);}
    void unavailable(org.assertj.core.api.ThrowableAssert.ThrowingCallable action){assertThatThrownBy(action).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);}
    @Test @Timeout(30) void parallelRequestsAdmitExactlyTheQuotaAndNeverIncrementRejectedAttempts()throws Exception {
        String id=fingerprint();var start=new CountDownLatch(1);List<Future<Boolean>> results=new ArrayList<>();
        try(var workers=Executors.newFixedThreadPool(16)) {
            for(int i=0;i<48;i++)results.add(workers.submit(()->{start.await();try{store.consume(id,10);return true;}catch(RateLimitException expected){assertThat(expected.retryAfterSeconds()).isBetween(1L,3600L);return false;}}));
            start.countDown();int allowed=0;for(var result:results)if(result.get(10,TimeUnit.SECONDS))allowed++;assertThat(allowed).isEqualTo(10);
        }
        assertThat(redis.opsForHash().entries(PREFIX+id)).containsEntry("c","10").containsEntry("w",Long.toString(window())).hasSize(2);
        assertThat(redis.getExpire(PREFIX+id,TimeUnit.MILLISECONDS)).isBetween(1L,3600000L);
    }
    @Test void loweringAndRaisingLimitsRetainUsedCountAndServerHour() {
        String id=fingerprint();store.consume(id,20);store.consume(id,20);String w=Objects.toString(redis.opsForHash().get(PREFIX+id,"w"));
        assertThatThrownBy(()->store.consume(id,2)).isInstanceOf(RateLimitException.class);assertThat(redis.opsForHash().get(PREFIX+id,"c")).isEqualTo("2");
        store.consume(id,3);assertThatThrownBy(()->store.consume(id,3)).isInstanceOf(RateLimitException.class);
        assertThat(redis.opsForHash().get(PREFIX+id,"c")).isEqualTo("3");assertThat(redis.opsForHash().get(PREFIX+id,"w")).isEqualTo(w);
        long remaining=3600-Objects.requireNonNull(redis.execute(CLOCK,List.of()))%3600;
        assertThat(redis.getExpire(PREFIX+id)).isBetween(Math.max(1,remaining-2),remaining);
    }
    @Test void anOlderServerHourStartsAtOneAndASeparateIdentityHasAnIndependentQuota() {
        String id=fingerprint();redis.opsForHash().putAll(PREFIX+id,Map.of("w",Long.toString(window()-3600),"c","100000"));redis.expire(PREFIX+id,Duration.ofMinutes(1));
        store.consume(id,1);assertThat(redis.opsForHash().get(PREFIX+id,"c")).isEqualTo("1");assertThat(redis.opsForHash().get(PREFIX+id,"w")).isEqualTo(Long.toString(window()));
        assertThatThrownBy(()->store.consume(id,1)).isInstanceOf(RateLimitException.class);store.consume(fingerprint(),1);
    }
    @Test void malformedLedgersFailClosedWithoutMutation() {
        for(var values:List.of(Map.of("w",Long.toString(window()),"c","01"),Map.of("w",Long.toString(window()),"c","-1"),Map.of("w",Long.toString(window()),"c","100001"),Map.of("w",Long.toString(window()+3600),"c","1"),Map.of("w",Long.toString(window()+1),"c","1"),Map.of("w",Long.toString(window()),"c","1","extra","1"),Map.of("w",Long.toString(window())))) {
            String id=fingerprint();redis.opsForHash().putAll(PREFIX+id,values);redis.expire(PREFIX+id,Duration.ofMinutes(1));
            var before=redis.opsForHash().entries(PREFIX+id);unavailable(()->store.consume(id,20));assertThat(redis.opsForHash().entries(PREFIX+id)).isEqualTo(before);
        }
    }
    @Test void missingExpiryExcessiveExpiryAndWrongRedisTypeAreUnavailable() {
        String id=fingerprint();redis.opsForHash().putAll(PREFIX+id,Map.of("w",Long.toString(window()),"c","1"));unavailable(()->store.consume(id,20));
        redis.expire(PREFIX+id,Duration.ofHours(2));unavailable(()->store.consume(id,20));
        String wrong=fingerprint();redis.opsForValue().set(PREFIX+wrong,"synthetic",Duration.ofMinutes(1));unavailable(()->store.consume(wrong,20));
        assertThat(redis.opsForValue().get(PREFIX+wrong)).isEqualTo("synthetic");
    }
    @Test void rawOrMalformedFingerprintsAndUnsupportedLimitsNeverReachRedis() {
        for(String id:Arrays.asList(null,"203.0.113.7","x".repeat(64),"a".repeat(63),"A".repeat(64)))assertThatThrownBy(()->store.consume(id,20)).isInstanceOf(IllegalArgumentException.class);
        String id=fingerprint();for(int n:new int[]{0,-1,100001})assertThatThrownBy(()->store.consume(id,n)).isInstanceOf(IllegalArgumentException.class);
        assertThat(redis.hasKey(PREFIX+id)).isFalse();
    }
}
