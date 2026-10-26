package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

@Repository
public class RedisGuideStateStore implements GuideStateStore {
    private static final DefaultRedisScript<String> READ=new DefaultRedisScript<>("""
            local raw=redis.call('GET',KEYS[1])
            if not raw then return '' end
            if redis.call('PTTL',KEYS[1])<=0 then return '!' end
            return raw
            """,String.class);
    private static final DefaultRedisScript<Long> WRITE=new DefaultRedisScript<>("""
            local raw=redis.call('GET',KEYS[1])
            if raw then
              local ok,value=pcall(cjson.decode,raw)
              if not ok or type(value)~='table' or type(value.revision)~='string' then return -1 end
              if value.revision~=ARGV[1] then return 0 end
            elseif ARGV[1]~='' then return 0 end
            redis.call('SET',KEYS[1],ARGV[2],'PX',ARGV[3])
            return 1
            """,Long.class);
    private static final DefaultRedisScript<Long> PROJECT=new DefaultRedisScript<>("""
            local raw=redis.call('GET',KEYS[1])
            if not raw then return 0 end
            if redis.call('PTTL',KEYS[1])<=0 then return -1 end
            local ok,value=pcall(cjson.decode,raw)
            if not ok or type(value)~='table' or type(value.revision)~='string' then return -1 end
            if value.revision==ARGV[2] then return 2 end
            if value.revision~=ARGV[1] then return 0 end
            redis.call('SET',KEYS[1],ARGV[3],'PX',ARGV[4])
            return 1
            """,Long.class);
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    public RedisGuideStateStore(StringRedisTemplate redis,ObjectMapper mapper){this.redis=redis;this.mapper=mapper;}
    @Override public GuideStateSnapshot read(long id,ConversationOwner owner){
        String key=key(id,owner);
        try {
            String encoded=redis.execute(READ,List.of(key));
            if (encoded==null) throw unavailable();
            if (encoded.isEmpty()) return GuideStateSnapshot.missing();
            if (encoded.length()>16000 || encoded.equals("!")) throw unavailable();
            var state=mapper.readerFor(GuideStateSnapshot.class).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(encoded);
            if (!(state instanceof GuideStateSnapshot snapshot) || !snapshot.initialized()) throw unavailable();
            return snapshot;
        } catch (Exception ex) { throw unavailable(); }
    }
    @Override public GuideStateSnapshot compareAndSet(long id,ConversationOwner owner,String expectedRevision,
            GuideSlots slots,int round,Duration ttl){
        String key=key(id,owner);
        if (ttl==null || ttl.toMillis()<1 || ttl.compareTo(Duration.ofHours(1))>0) throw new IllegalArgumentException("Invalid guide state TTL.");
        var next=new GuideStateSnapshot(UUID.randomUUID().toString(),round,slots,true);
        try {
            String encoded=mapper.writeValueAsString(next);
            if (encoded.length()>16000) throw unavailable();
            Long result=redis.execute(WRITE,List.of(key),expectedRevision==null?"":expectedRevision,encoded,Long.toString(ttl.toMillis()));
            if (Long.valueOf(0).equals(result)) throw new ApiException(ErrorCode.STATE_CONFLICT,"Guide state changed; read the current revision.");
            if (!Long.valueOf(1).equals(result)) throw unavailable();
            return next;
        } catch (ApiException ex) { throw ex; } catch (Exception ex) { throw unavailable(); }
    }
    @Override public GuideTurnCommit.ProjectionStatus projectCommitted(long id,ConversationOwner owner,
            String baseRevision,GuideStateSnapshot next,Duration ttl){
        if (!GuideProposal.uuid(baseRevision) || next==null || !next.initialized() || next.guideRound()<1
                || baseRevision.equals(next.revision()) || ttl==null || ttl.toMillis()<1 || ttl.compareTo(Duration.ofHours(1))>0) {
            throw new IllegalArgumentException("Invalid committed guide projection.");
        }
        // Fully validate the bounded cache value before Lua inspects its revision.
        var current=read(id,owner);
        if (!current.initialized()) return GuideTurnCommit.ProjectionStatus.SUPERSEDED;
        if (baseRevision.equals(current.revision()) && (next.guideRound()!=current.guideRound()+1
                || !canonical(next.guideSlots()).equals(canonical(current.guideSlots())))) throw unavailable();
        try {
            var result=redis.execute(PROJECT,List.of(key(id,owner)),baseRevision,next.revision(),
                    mapper.writeValueAsString(next),Long.toString(ttl.toMillis()));
            if (Long.valueOf(0).equals(result)) return GuideTurnCommit.ProjectionStatus.SUPERSEDED;
            if (Long.valueOf(1).equals(result)) return GuideTurnCommit.ProjectionStatus.APPLIED;
            if (Long.valueOf(2).equals(result)) {
                // Compare decoded values, not JSON field ordering/decimal formatting across processes or MySQL.
                var applied=read(id,owner);
                if (!next.revision().equals(applied.revision()) || next.guideRound()!=applied.guideRound()
                        || !canonical(next.guideSlots()).equals(canonical(applied.guideSlots()))) throw unavailable();
                return GuideTurnCommit.ProjectionStatus.APPLIED;
            }
            throw unavailable();
        } catch (ApiException ex) { throw ex; } catch (Exception ex) { throw unavailable(); }
    }
    private GuideSlots canonical(GuideSlots slots) {
        return new GuideSlots(slots.categoryId(),slots.budgetMin()==null?null:slots.budgetMin().stripTrailingZeros(),
                slots.budgetMax()==null?null:slots.budgetMax().stripTrailingZeros(),slots.scenario(),slots.specs(),slots.excludeBrands(),slots.onlyInStock());
    }
    static String key(long id,ConversationOwner owner){
        if (id<=0 || owner==null) throw new IllegalArgumentException("Guide state requires a session and owner.");
        try {
            var digest=MessageDigest.getInstance("SHA-256");digest.update((byte)(owner.isGuest()?'g':'u'));
            digest.update(owner.isGuest()?owner.guestKeyHash():ByteBuffer.allocate(8).putLong(owner.userId()).array());
            return "smart-mall:rag:guide:v1:"+id+":"+HexFormat.of().formatHex(digest.digest());
        }catch(java.security.NoSuchAlgorithmException ex){throw new IllegalStateException("SHA-256 is required.");}
    }
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Guide state is temporarily unavailable.");}
}
