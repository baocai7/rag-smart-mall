package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.*;
import com.example.smartmall.shared.error.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

/** Bounded review of known task targets; a preview is never authority to delete an index. */
@Service
public class ProductIndexCleanupService {
    public static final int RETENTION_DAYS=7;
    private final ProductIndexCleanupSnapshotService snapshots;
    private final ProductIndexInventory inventory;
    public ProductIndexCleanupService(ProductIndexCleanupSnapshotService snapshots,ProductIndexInventory inventory){this.snapshots=snapshots;this.inventory=inventory;}
    @Transactional(propagation=Propagation.NEVER)
    public CleanupPage preview(Long cursor,int limit){return guarded(()->snapshots.load(cursor,limit),limit,true).page();}
    @Transactional(propagation=Propagation.NEVER)
    public Review reviewTarget(long id){return guarded(()->snapshots.loadTarget(id),1,true);}
    @Transactional(propagation=Propagation.NEVER)
    public Review reviewForActor(long actor,long id){return guarded(()->snapshots.loadTargetForActor(actor,id),1,false);}
    private Review guarded(java.util.function.Supplier<ProductIndexCleanupSnapshotService.Snapshot> load,int limit,boolean authenticated){
        try{
            var snapshot=load.get();int read=inventory.readGeneration(snapshot.configured());
            verifyRead(snapshot,read);var items=new ArrayList<CleanupCandidate>();
            for(var job:snapshot.jobs().stream().limit(limit).toList()){
                if(!job.namespace().equals(snapshot.configured().indexPrefix()))throw new IllegalStateException("Cleanup namespace changed.");
                var index=new ProductSearchIndexContract(job.namespace(),job.targetGeneration(),job.embeddingDimensions());
                var observed=inventory.inspect(index);var reasons=new ArrayList<Protection>();
                if(job.targetGeneration()==snapshot.route().activeGeneration())reasons.add(Protection.ACTIVE_GENERATION);
                if(job.targetGeneration()==snapshot.configured().version())reasons.add(Protection.CONFIGURED_GENERATION);
                if(Objects.equals(job.targetGeneration(),snapshot.rollbackGeneration()))reasons.add(Protection.ROLLBACK_GENERATION);
                if(Objects.equals(job.targetGeneration(),snapshot.route().buildingGeneration()))reasons.add(Protection.BUILDING_GENERATION);
                var intent=snapshot.intent();if(intent!=null&&"PUBLISHING".equals(intent.status())&&(job.targetGeneration()==intent.sourceGeneration()||job.targetGeneration()==intent.targetGeneration()))reasons.add(Protection.UNRESOLVED_PUBLICATION);
                if(!Set.of("PUBLISHED","FAILED","CANCELLED").contains(job.status()))reasons.add(Protection.TASK_NOT_TERMINAL);
                if(job.finishedAt()==null)reasons.add(Protection.COMPLETION_TIME_UNKNOWN);
                else if(job.finishedAt().isAfter(snapshot.observedAt().minusDays(RETENTION_DAYS)))reasons.add(Protection.RETENTION_PERIOD);
                if(observed.hasAliases())reasons.add(Protection.INDEX_HAS_ALIASES);
                boolean eligible=observed.present()&&reasons.isEmpty();
                items.add(new CleanupCandidate(Long.toString(job.id()),job.targetGeneration(),job.status(),job.finishedAt(),index.physicalIndexName(),observed.present(),observed.indexUuid(),eligible,List.copyOf(reasons),eligible?fingerprint(snapshot,job,observed):null));
            }
            // Neither a changing SQL route nor a changing actual alias can produce a successful mixed observation.
            if(inventory.readGeneration(snapshot.configured())!=read)throw new ApiException(ErrorCode.STATE_CONFLICT,"Read generation changed during cleanup preview.");
            if(authenticated)snapshots.confirm(snapshot);else snapshots.confirmForActor(snapshot);
            return new Review(snapshot,new CleanupPage(items,snapshot.jobs().size()>limit?items.getLast().jobId():null,snapshot.route().activeGeneration(),read,snapshot.route().revision(),snapshot.rollbackGeneration(),RETENTION_DAYS,snapshot.observedAt()));
        }catch(ApiException e){throw e;}
        catch(DataAccessException|IllegalStateException|IllegalArgumentException e){throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product index cleanup preview is temporarily unavailable.");}
    }
    private void verifyRead(ProductIndexCleanupSnapshotService.Snapshot s,int read){
        if(read==s.route().activeGeneration())return;var intent=s.intent();
        if(intent==null||!"PUBLISHING".equals(intent.status())||s.route().activeGeneration()!=intent.sourceGeneration()||read!=intent.targetGeneration())
            throw new IllegalStateException("Actual read alias differs from SQL routing.");
    }
    private String fingerprint(ProductIndexCleanupSnapshotService.Snapshot s,ProductRebuildJob j,ProductIndexInventory.Observation o){
        try{String value="CLEANUP_PREVIEW_V1|"+s.configured().indexPrefix()+"|"+s.route()+"|"+s.intent()+"|"+s.rollbackGeneration()+"|"+j.id()+"|"+j.status()+"|"+j.targetGeneration()+"|"+j.finishedAt()+"|"+o.indexUuid()+"|"+RETENTION_DAYS;
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable.");}
    }
    public record Review(ProductIndexCleanupSnapshotService.Snapshot snapshot,CleanupPage page){public CleanupCandidate candidate(){return page.items().getFirst();}}
    public enum Protection{ACTIVE_GENERATION,CONFIGURED_GENERATION,ROLLBACK_GENERATION,BUILDING_GENERATION,UNRESOLVED_PUBLICATION,TASK_NOT_TERMINAL,COMPLETION_TIME_UNKNOWN,RETENTION_PERIOD,INDEX_HAS_ALIASES}
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexCleanupCandidate")
    public record CleanupCandidate(String jobId,int generation,String jobStatus,LocalDateTime finishedAt,String physicalIndex,boolean indexPresent,String indexUuid,boolean eligible,List<Protection> protections,String candidateFingerprint) { }
    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexCleanupPage")
    public record CleanupPage(List<CleanupCandidate> items,String nextCursor,int activeGeneration,int observedReadGeneration,long routingRevision,Integer rollbackGeneration,int retentionDays,LocalDateTime observedAt) { }
}
