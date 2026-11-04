package com.example.smartmall.file.application;

import com.example.smartmall.file.domain.FileObjectWriteRepository;
import com.example.smartmall.file.domain.KnowledgeUploadFileRepository;
import com.example.smartmall.shared.error.*;
import java.util.Arrays;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** File-module operations enlisted in the caller's short knowledge registration transaction. */
@Service
public class KnowledgeUploadFileService {
    private final FileObjectWriteRepository writes;
    private final KnowledgeUploadFileRepository files;
    public KnowledgeUploadFileService(FileObjectWriteRepository writes,KnowledgeUploadFileRepository files){this.writes=writes;this.files=files;}
    @Transactional(propagation=Propagation.MANDATORY)
    public void stage(FileRef file){
        writes.insertUploading(file.id(),file.bucket(),file.key(),file.originalName(),file.contentType(),file.sizeBytes(),file.sha256(),"KNOWLEDGE",file.actorId());
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public void activate(FileRef file){
        var state=files.find(file.id(),true);
        if(!matches(state,file)||!"UPLOADING".equals(state.status())||files.hasReferences(file.id(),file.key())||!files.markActive(file.id()))throw conflict();
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public boolean failUnregistered(FileRef file){
        var state=files.find(file.id(),true);
        if(!matches(state,file)||!("UPLOADING".equals(state.status())||"FAILED".equals(state.status()))||files.hasReferences(file.id(),file.key()))return false;
        return "FAILED".equals(state.status())||files.markFailed(file.id());
    }
    @Transactional(propagation=Propagation.MANDATORY,readOnly=true)
    public boolean activeOwned(FileRef file){var state=files.find(file.id(),false);return matches(state,file)&&"ACTIVE".equals(state.status());}
    private boolean matches(KnowledgeUploadFileRepository.State state,FileRef file){
        return state!=null&&!state.deleted()&&state.id()==file.id()&&state.creatorId()==file.actorId()
                &&"KNOWLEDGE".equals(state.bizType())&&Objects.equals(state.bucket(),file.bucket())&&Objects.equals(state.key(),file.key())
                &&Objects.equals(state.originalName(),file.originalName())&&Objects.equals(state.contentType(),file.contentType())
                &&state.sizeBytes()==file.sizeBytes()&&Arrays.equals(state.sha256(),file.sha256());
    }
    private ApiException conflict(){return new ApiException(ErrorCode.STATE_CONFLICT,"Knowledge upload file state changed.");}
    public record FileRef(long id,long actorId,String bucket,String key,String originalName,String contentType,long sizeBytes,byte[] sha256){
        public FileRef{sha256=sha256.clone();}
        @Override public byte[] sha256(){return sha256.clone();}
    }
}
