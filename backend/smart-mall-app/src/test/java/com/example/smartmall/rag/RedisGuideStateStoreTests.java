package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.rag.infrastructure.RedisGuideStateStore;
import com.example.smartmall.shared.error.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

class RedisGuideStateStoreTests {
    final StringRedisTemplate redis=mock(StringRedisTemplate.class);
    final RedisGuideStateStore store=new RedisGuideStateStore(redis,new ObjectMapper());
    final ConversationOwner owner=new ConversationOwner(7L,null);
    @Test void corruptOrUnavailableCacheNeverBecomesMissingPreferences(){
        doReturn("").when(redis).execute(any(RedisScript.class),anyList());assertThat(store.read(1,owner).initialized()).isFalse();
        for(String value:List.of("!","{broken}","x".repeat(16001),"{\"revision\":null,\"guideRound\":0,\"guideSlots\":{},\"initialized\":false}")){
            doReturn(value).when(redis).execute(any(RedisScript.class),anyList());
            assertThatThrownBy(()->store.read(1,owner)).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        }
        doThrow(new IllegalStateException("synthetic secret endpoint")).when(redis).execute(any(RedisScript.class),anyList());
        assertThatThrownBy(()->store.read(1,owner)).hasMessage("Guide state is temporarily unavailable.");
    }
    @Test void atomicCompareFailuresAreDistinctFromDependencyFailures(){
        doReturn(0L).when(redis).execute(any(RedisScript.class),anyList(),any(),any(),any());
        assertThatThrownBy(()->store.compareAndSet(1,owner,null,GuideSlots.empty(),0,Duration.ofMinutes(30)))
                .isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
        doReturn(-1L).when(redis).execute(any(RedisScript.class),anyList(),any(),any(),any());
        assertThatThrownBy(()->store.compareAndSet(1,owner,null,GuideSlots.empty(),0,Duration.ofMinutes(30)))
                .isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
    }
}
