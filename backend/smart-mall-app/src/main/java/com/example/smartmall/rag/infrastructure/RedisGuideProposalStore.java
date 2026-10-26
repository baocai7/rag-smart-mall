package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

/** Two-key Lua commits server-owned proposals and state together on the configured standalone Redis. */
@Repository
public class RedisGuideProposalStore implements GuideProposalStore {
    private static final DefaultRedisScript<Long> ISSUE = new DefaultRedisScript<>("""
            local raw=redis.call('GET',KEYS[1])
            local ttl=tonumber(ARGV[4])
            if raw then
              local ok,state=pcall(cjson.decode,raw)
              if not ok or type(state)~='table' or type(state.revision)~='string' then return -1 end
              if state.revision~=ARGV[1] then return 0 end
              local remaining=redis.call('PTTL',KEYS[1])
              if remaining<=0 then return -1 end
              ttl=math.min(ttl,remaining)
            elseif ARGV[1]~='' then return 0
            else redis.call('SET',KEYS[1],ARGV[2],'PX',ARGV[4]) end
            ttl=math.min(ttl,180000)
            redis.call('SET',KEYS[2],ARGV[3],'PX',ttl)
            return ttl
            """, Long.class);
    private static final DefaultRedisScript<String> READ = new DefaultRedisScript<>("""
            local raw=redis.call('GET',KEYS[1])
            if not raw then return '' end
            if redis.call('PTTL',KEYS[1])<=0 then return '!' end
            return raw
            """, String.class);
    private static final DefaultRedisScript<Long> APPLY = new DefaultRedisScript<>("""
            local proposal=redis.call('GET',KEYS[2])
            if not proposal or proposal~=ARGV[2] then return 0 end
            local remaining=redis.call('PTTL',KEYS[2])
            if remaining<=0 then return -1 end
            local raw=redis.call('GET',KEYS[1])
            if not raw then return 0 end
            local ok,state=pcall(cjson.decode,raw)
            if not ok or type(state)~='table' or type(state.revision)~='string' then return -1 end
            if state.revision~=ARGV[1] then return 0 end
            if redis.call('PTTL',KEYS[1])<=0 then return -1 end
            redis.call('SET',KEYS[1],ARGV[3],'PX',ARGV[5])
            redis.call('SET',KEYS[2],ARGV[4],'PX',remaining)
            return 1
            """, Long.class);
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final ObjectReader reader;
    public RedisGuideProposalStore(StringRedisTemplate redis, ObjectMapper json) {
        this.redis=redis; this.json=json;
        this.reader=json.readerFor(GuideProposal.class).with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }
    @Override public Issued issue(long id, ConversationOwner owner, GuideStateSnapshot current, GuideSlots slots,
            String stamp, long promptId, int promptVersion, Duration ttl) {
        return issue(id,owner,current,slots,stamp,Long.valueOf(promptId),Integer.valueOf(promptVersion),null,ttl);
    }
    @Override public Issued issueExplicit(long id,ConversationOwner owner,GuideStateSnapshot current,GuideSlots slots,String stamp,Duration ttl){
        return issue(id,owner,current,slots,stamp,null,null,"EXPLICIT_SLOT_EDIT",ttl);
    }
    private Issued issue(long id,ConversationOwner owner,GuideStateSnapshot current,GuideSlots slots,String stamp,Long promptId,Integer promptVersion,String source,Duration ttl){
        validateTtl(ttl);
        var base=current.initialized()?current:new GuideStateSnapshot(UUID.randomUUID().toString(),0,GuideSlots.empty(),true);
        var proposal=new GuideProposal(UUID.randomUUID().toString(),base.revision(),slots,stamp,promptId,promptVersion,null,source);
        try {
            Long result=redis.execute(ISSUE,keys(id,owner),current.revision()==null?"":current.revision(),encode(base),encode(proposal),Long.toString(ttl.toMillis()));
            if (Long.valueOf(0).equals(result)) throw conflict();
            if (result==null || result<1) throw unavailable();
            return new Issued(proposal,result);
        } catch (ApiException ex) { throw ex; } catch (Exception ex) { throw unavailable(); }
    }
    @Override public GuideProposal read(long id, ConversationOwner owner, String token) {
        if (!GuideProposal.uuid(token)) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid proposal token.");
        try {
            String raw=redis.execute(READ,List.of(keys(id,owner).get(1)));
            if (raw==null || raw.equals("!") || raw.length()>16000) throw unavailable();
            if (raw.isEmpty()) throw missing();
            GuideProposal proposal=reader.readValue(raw);
            if (!proposal.token().equals(token)) throw missing();
            return proposal;
        } catch (ApiException ex) { throw ex; } catch (Exception ex) { throw unavailable(); }
    }
    @Override public GuideStateSnapshot apply(long id, ConversationOwner owner, GuideProposal proposal,
            GuideStateSnapshot current, Duration ttl) {
        validateTtl(ttl);
        if (proposal.appliedState()!=null || !proposal.expectedRevision().equals(current.revision())) throw conflict();
        var next=new GuideStateSnapshot(UUID.randomUUID().toString(),current.guideRound(),proposal.slots(),true);
        var consumed=new GuideProposal(proposal.token(),proposal.expectedRevision(),proposal.slots(),proposal.catalogFingerprint(),
                proposal.promptVersionId(),proposal.promptVersion(),next,proposal.proposalSource());
        try {
            Long result=redis.execute(APPLY,keys(id,owner),current.revision(),encode(proposal),encode(next),encode(consumed),Long.toString(ttl.toMillis()));
            if (Long.valueOf(0).equals(result)) throw conflict();
            if (!Long.valueOf(1).equals(result)) throw unavailable();
            return next;
        } catch (ApiException ex) { throw ex; } catch (Exception ex) { throw unavailable(); }
    }
    private List<String> keys(long id,ConversationOwner owner) {
        String state=RedisGuideStateStore.key(id,owner);
        return List.of(state,state.replace(":guide:v1:",":guide-proposal:v1:"));
    }
    private String encode(Object value) throws com.fasterxml.jackson.core.JsonProcessingException {
        String raw=json.writeValueAsString(value); if(raw.length()>16000) throw unavailable(); return raw;
    }
    private void validateTtl(Duration ttl) { if(ttl==null || ttl.toMillis()<1 || ttl.compareTo(Duration.ofHours(1))>0) throw new IllegalArgumentException("Invalid proposal TTL."); }
    private ApiException conflict() { return new ApiException(ErrorCode.STATE_CONFLICT,"Guide proposal or state changed; create a new preview."); }
    private ApiException missing() { return new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Guide proposal was not found or has expired."); }
    private ApiException unavailable() { return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Guide confirmation is temporarily unavailable."); }
}
