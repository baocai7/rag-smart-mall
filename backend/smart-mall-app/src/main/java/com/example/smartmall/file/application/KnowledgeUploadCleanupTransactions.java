package com.example.smartmall.file.application;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.file.domain.KnowledgeUploadCleanupRepository;
import com.example.smartmall.file.domain.KnowledgeUploadCleanupRepository.FileRow;
import com.example.smartmall.file.domain.KnowledgeUploadCleanupRepository.Task;
import com.example.smartmall.file.domain.KnowledgeUploadFileRepository;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import com.example.smartmall.shared.error.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.nio.charset.StandardCharsets;
import java.security.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class KnowledgeUploadCleanupTransactions {
    static final Duration QUIET=Duration.ofMinutes(10),LEASE=Duration.ofSeconds(60);
    private static final Pattern KEY=Pattern.compile("knowledge/[1-9][0-9]{0,18}/[0-9]{4}/(?:0[1-9]|1[0-2])/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(?:pdf|docx|html|htm|txt)");
    private final KnowledgeUploadCleanupRepository repository;
    private final KnowledgeUploadFileRepository references;
    private final MinioProperties properties;
    private final Clock clock;
    public KnowledgeUploadCleanupTransactions(KnowledgeUploadCleanupRepository repository,KnowledgeUploadFileRepository references,MinioProperties properties,Clock clock){this.repository=repository;this.references=references;this.properties=properties;this.clock=clock;}

    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public Page list(Long cursor,int limit,Supplier<Actor> authority){
        Actor actor=authority.get();var rows=repository.listOwned(actor.id(),properties.bucket(),cursor,limit+1);boolean more=rows.size()>limit;
        var items=rows.stream().limit(limit).map(file -> view(file,repository.findTask(file.id(),false))).toList();
        recheck(actor,authority);
        return new Page(items,more?Long.toString(rows.get(limit-1).id()):null);
    }
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public View detail(long fileId,Supplier<Actor> authority){
        Actor actor=authority.get();FileRow file=repository.findOwned(fileId,actor.id(),properties.bucket(),false);
        if(file==null){recheck(actor,authority);throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Knowledge upload was not found.");}
        View result=view(file,repository.findTask(fileId,false));
        recheck(actor,authority);return result;
    }

    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public Claim claim(long fileId,String fingerprint,Supplier<Actor> authority,String trace){
        Actor actor=authority.get();FileRow file=owned(fileId,actor,true);Task task=repository.findTask(fileId,true);
        if(!fingerprint(file).equals(fingerprint))throw conflict();
        if(task!=null){
            same(task,file,fingerprint);
            if("COMPLETED".equals(task.status())){
                completed(file,task);View result=view(file,task);
                recheck(actor,authority);return new Claim(file.id(),task.id(),actor.id(),fingerprint,null,result);
            }
            if("RUNNING".equals(task.status())&&task.leaseUntil()!=null&&task.leaseUntil().isAfter(now()))throw new ApiException(ErrorCode.STATE_CONFLICT,"Upload cleanup is already running.");
            requireFailed(file);
        }else{
            if(!reasons(file,null).isEmpty())throw conflict();
            if("UPLOADING".equals(file.status())&&!repository.failUploading(file.id()))throw conflict();
            long id=IdWorker.getId();repository.insert(id,file.id(),actor.id(),fingerprint,now());
            Actor current=recheck(actor,authority);
            repository.audit("KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED",id,file.id(),actor.id(),current.role(),trace,"PENDING",0,null,null);
            recheck(actor,authority);
            task=repository.findTask(fileId,true);
        }
        String token=UUID.randomUUID().toString();repository.save(task.id(),"RUNNING",task.attempts(),token,now().plus(LEASE),null,null,null,now());
        Actor current=recheck(actor,authority);
        repository.audit("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED",task.id(),file.id(),actor.id(),current.role(),trace,"RUNNING",task.attempts(),null,null);
        recheck(actor,authority);
        return new Claim(file.id(),task.id(),actor.id(),fingerprint,token,null);
    }

    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public Address validate(Claim claim,Supplier<Actor> authority){
        Actor actor=authority.get();FileRow file=owned(claim.fileId(),actor,true);Task task=repository.findTask(file.id(),true);fenced(claim,file,task,actor);
        recheck(actor,authority);return new Address(file.bucket(),file.key());
    }

    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public boolean reserveDelete(Claim claim,Supplier<Actor> authority,String trace){
        Actor actor=authority.get();FileRow file=owned(claim.fileId(),actor,true);Task task=repository.findTask(file.id(),true);fenced(claim,file,task,actor);
        Actor current=recheck(actor,authority);
        if(task.attempts()>=3){
            repository.save(task.id(),"REVIEW_REQUIRED",task.attempts(),null,null,null,"DELETE_BUDGET_EXHAUSTED",null,now());
            repository.audit("KNOWLEDGE_UPLOAD_CLEANUP_REVIEW_REQUIRED",task.id(),file.id(),actor.id(),current.role(),trace,"REVIEW_REQUIRED",task.attempts(),null,"DELETE_BUDGET_EXHAUSTED");
            recheck(actor,authority);return false;
        }
        repository.save(task.id(),"RUNNING",task.attempts()+1,claim.token(),now().plus(LEASE),null,null,null,now());
        current=recheck(actor,authority);
        repository.audit("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED",task.id(),file.id(),actor.id(),current.role(),trace,"RUNNING",task.attempts()+1,null,null);
        recheck(actor,authority);return true;
    }

    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public View complete(Claim claim,String outcome,Supplier<Actor> authority,String trace){
        if(!Set.of("DELETE_CONFIRMED","ABSENT_CONFIRMED").contains(outcome))throw conflict();
        Actor actor=authority.get();FileRow file=owned(claim.fileId(),actor,true);Task task=repository.findTask(file.id(),true);fenced(claim,file,task,actor);
        if(!repository.markDeleted(file.id(),now()))throw conflict();
        repository.save(task.id(),"COMPLETED",task.attempts(),null,null,outcome,null,now(),now());
        Actor current=recheck(actor,authority);
        repository.audit("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED",task.id(),file.id(),actor.id(),current.role(),trace,"COMPLETED",task.attempts(),outcome,null);
        recheck(actor,authority);
        return view(repository.findOwned(file.id(),actor.id(),properties.bucket(),false),repository.findTask(file.id(),false));
    }

    @Transactional(propagation=Propagation.REQUIRES_NEW,readOnly=true,isolation=Isolation.READ_COMMITTED,timeout=5)
    public View completedIfRecorded(Claim claim,Supplier<Actor> authority){
        Actor actor=authority.get();FileRow file=owned(claim.fileId(),actor,false);Task task=repository.findTask(file.id(),false);
        if(task==null||!"COMPLETED".equals(task.status()))return null;
        same(task,file,claim.fingerprint());completed(file,task);View result=view(file,task);
        recheck(actor,authority);return result;
    }

    /** Internal release of one exact lease; no new deletion authority is granted. */
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public void defer(Claim claim,String error,String trace){
        if(!Set.of("DEPENDENCY_UNAVAILABLE","ACCESS_DENIED","STATE_CONFLICT").contains(error))throw conflict();
        FileRow file=repository.findOwned(claim.fileId(),claim.owner(),properties.bucket(),true);
        if(file==null)return;
        Task task=repository.findTask(file.id(),true);
        if(task==null||task.id()!=claim.taskId()||!"RUNNING".equals(task.status())||!Objects.equals(task.token(),claim.token()))return;
        String status=task.attempts()>=3?"REVIEW_REQUIRED":"PENDING";
        repository.save(task.id(),status,task.attempts(),null,null,null,error,null,now());
        repository.audit("KNOWLEDGE_UPLOAD_CLEANUP_DEFERRED",task.id(),file.id(),claim.owner(),null,trace,status,task.attempts(),null,error);
    }

    private FileRow owned(long id,Actor actor,boolean lock){
        if(actor==null||actor.id()<=0)throw new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.");
        FileRow file=repository.findOwned(id,actor.id(),properties.bucket(),lock);
        if(file==null)throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Knowledge upload was not found.");
        return file;
    }
    private Actor recheck(Actor actor,Supplier<Actor> authority){Actor current=authority.get();if(current.id()!=actor.id())throw new ApiException(ErrorCode.ACCESS_DENIED,"Current knowledge cleanup permission is required.");return current;}
    private void same(Task task,FileRow file,String fingerprint){if(task.fileId()!=file.id()||task.owner()!=file.owner()||!task.fingerprint().equals(fingerprint)||!fingerprint(file).equals(fingerprint))throw conflict();}
    private void requireFailed(FileRow file){if(file.deletedAt()!=null||!"FAILED".equals(file.status())||!metadata(file)||file.createdAt().isAfter(now().minus(QUIET))||references.hasReferences(file.id(),file.key()))throw conflict();}
    private void fenced(Claim claim,FileRow file,Task task,Actor actor){
        if(task==null||task.id()!=claim.taskId()||actor.id()!=claim.owner()||!"RUNNING".equals(task.status())||!Objects.equals(task.token(),claim.token())||task.leaseUntil()==null||!task.leaseUntil().isAfter(now()))throw conflict();
        same(task,file,claim.fingerprint());requireFailed(file);
    }
    private void completed(FileRow file,Task task){
        if(!"DELETED".equals(file.status())||file.deletedAt()==null||!metadata(file)||references.hasReferences(file.id(),file.key())||!repository.hasCompletionReceipt(task.id(),file.id()))throw conflict();
    }
    private View view(FileRow file,Task task){
        var reasons=reasons(file,task);return new View(Long.toString(file.id()),file.filename(),file.contentType(),file.sizeBytes(),file.status(),file.createdAt(),
                task==null?"NOT_REQUESTED":task.status(),task==null?0:task.attempts(),task==null?null:task.outcome(),task==null?null:task.error(),reasons.isEmpty(),List.copyOf(reasons),
                fingerprint(file),file.createdAt()==null?null:file.createdAt().plus(QUIET),task!=null&&"RUNNING".equals(task.status())?task.leaseUntil():null);
    }
    private List<String> reasons(FileRow file,Task task){
        var reasons=new ArrayList<String>();
        if(!metadata(file))reasons.add("INVALID_METADATA");
        if(file.deletedAt()!=null||!("FAILED".equals(file.status())||"UPLOADING".equals(file.status())))reasons.add("FILE_STATE_PROTECTED");
        if(file.createdAt()==null||file.createdAt().isAfter(now().minus(QUIET)))reasons.add("QUIET_PERIOD");
        if(references.hasReferences(file.id(),file.key()))reasons.add("REFERENCED");
        if(task!=null&&"RUNNING".equals(task.status())&&task.leaseUntil()!=null&&task.leaseUntil().isAfter(now()))reasons.add("CLEANUP_RUNNING");
        return reasons;
    }
    private boolean metadata(FileRow file){return file.id()>0&&file.owner()>0&&Objects.equals(file.bucket(),properties.bucket())&&KEY.matcher(file.key()).matches()&&file.sizeBytes()>0&&file.sizeBytes()<=10L*1024*1024&&file.sha256().length==32&&file.createdAt()!=null;}
    static String fingerprint(FileRow file){
        try{MessageDigest digest=MessageDigest.getInstance("SHA-256");
            for(String value:List.of(Long.toString(file.id()),Long.toString(file.owner()),file.bucket(),file.key(),file.filename(),file.contentType(),Long.toString(file.sizeBytes()),HexFormat.of().formatHex(file.sha256()),String.valueOf(file.createdAt()))){byte[] bytes=value.getBytes(StandardCharsets.UTF_8);digest.update((bytes.length+":").getBytes(StandardCharsets.US_ASCII));digest.update(bytes);}
            return HexFormat.of().formatHex(digest.digest());
        }catch(NoSuchAlgorithmException exception){throw new IllegalStateException("SHA-256 unavailable",exception);}
    }
    private LocalDateTime now(){return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);}
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Knowledge upload cleanup state changed or the file is protected.");}
    public record Actor(long id,String role){}
    public record Address(String bucket,String key){}
    public record Claim(long fileId,long taskId,long owner,String fingerprint,String token,View completed){}
    @io.swagger.v3.oas.annotations.media.Schema(name="OwnedKnowledgeUploadView",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE)
    public record View(String fileId,String filename,String contentType,long sizeBytes,String uploadState,LocalDateTime createdAt,String cleanupState,int deleteAttemptCount,
                       String outcome,String errorCode,boolean eligible,List<String> protections,String fingerprint,LocalDateTime eligibleAfter,LocalDateTime retryAfter){}
    @io.swagger.v3.oas.annotations.media.Schema(name="OwnedKnowledgeUploadPage",additionalProperties=io.swagger.v3.oas.annotations.media.Schema.AdditionalPropertiesValue.FALSE)
    public record Page(List<View> items,String nextCursor){}
}
