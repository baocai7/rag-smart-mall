package com.example.smartmall.knowledge.application;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.file.application.KnowledgeUploadFileService;
import com.example.smartmall.file.application.KnowledgeUploadFileService.FileRef;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.shared.error.*;
import java.util.UUID;
import java.util.HexFormat;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class KnowledgeUploadRegistrationService {
    private final KnowledgeVersionWriteRepository versions;
    private final KnowledgeIndexJobWriteRepository jobs;
    private final KnowledgeUploadFileService files;
    private final KnowledgeManagementAuthorization authorization;
    public KnowledgeUploadRegistrationService(KnowledgeVersionWriteRepository versions,KnowledgeIndexJobWriteRepository jobs,
            KnowledgeUploadFileService files,KnowledgeManagementAuthorization authorization){this.versions=versions;this.jobs=jobs;this.files=files;this.authorization=authorization;}
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,readOnly=true,timeout=5)
    public void preflight(long sourceId,KnowledgeManagementAuthorization.Manager actor){authorization.recheck(actor);source(sourceId,false,actor);}
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public Ticket stage(long sourceId,KnowledgeManagementAuthorization.Manager actor,FileRef file,String trace){
        authorization.recheck(actor);var source=source(sourceId,true,actor);
        if(versions.contentHashExists(sourceId,file.sha256()))throw duplicate();
        if(file.actorId()!=actor.userId())throw conflict();
        files.stage(file);authorization.recheck(actor);
        return new Ticket(sourceId,source.version(),IdWorker.getId(),IdWorker.getId(),"KB"+UUID.randomUUID().toString().replace("-","").substring(0,30),file,trace);
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public KnowledgeFileReceptionResult register(Ticket ticket,KnowledgeManagementAuthorization.Manager actor){
        authorization.recheck(actor);var source=source(ticket.sourceId(),true,actor);
        if(actor.userId()!=ticket.file().actorId()||source.version()!=ticket.sourceVersion())throw conflict();
        if(versions.contentHashExists(source.id(),ticket.file().sha256()))throw duplicate();
        int versionNo=versions.nextVersionNo(source.id());
        files.activate(ticket.file());
        versions.insert(ticket.versionId(),source.id(),versionNo,ticket.file().id(),ticket.file().sha256());
        jobs.insert(ticket.jobId(),ticket.jobNo(),idempotency(source.id(),ticket.file().sha256()),ticket.versionId(),actor.userId());
        var current=authorization.recheck(actor);
        versions.auditReceived(current.userId(),current.role(),ticket.trace(),source.id(),ticket.versionId(),versionNo,ticket.file().id(),ticket.jobId(),ticket.file().sha256(),ticket.file().sizeBytes());
        authorization.recheck(actor);
        return result(ticket,versionNo);
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,readOnly=true,isolation=Isolation.READ_COMMITTED,timeout=5)
    public KnowledgeFileReceptionResult committed(Ticket ticket){
        if(!files.activeOwned(ticket.file())||!versions.registered(ticket.versionId(),ticket.sourceId(),ticket.file().id(),ticket.jobId(),ticket.file().actorId(),ticket.file().sha256(),ticket.trace()))return null;
        // The assigned version is immutable; read it through the receipt query rather than recalculate MAX.
        int versionNo=versions.receivedVersionNo(ticket.versionId());
        return result(ticket,versionNo);
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public boolean abandon(FileRef file){return files.failUnregistered(file);}
    private KnowledgeVersionWriteRepository.SourceState source(long id,boolean lock,KnowledgeManagementAuthorization.Manager actor){
        var source=versions.findSource(id,lock);
        if(source==null){
            authorization.recheck(actor);
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Knowledge source was not found.");
        }
        if(!"ENABLED".equals(source.status()))throw conflict();
        return source;
    }
    private KnowledgeFileReceptionResult result(Ticket t,int versionNo){return new KnowledgeFileReceptionResult(t.sourceId(),t.versionId(),versionNo,t.file().id(),t.jobId(),t.jobNo(),"PENDING");}
    private byte[] idempotency(long sourceId,byte[] hash){try{return MessageDigest.getInstance("SHA-256").digest((sourceId+":"+HexFormat.of().formatHex(hash)).getBytes(StandardCharsets.UTF_8));}catch(NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable",e);}}
    private ApiException duplicate(){return new ApiException(ErrorCode.STATE_CONFLICT,"This knowledge file content has already been received for the source.");}
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Knowledge upload source or registration state changed.");}
    public record Ticket(long sourceId,int sourceVersion,long versionId,long jobId,String jobNo,FileRef file,String trace){}
}
