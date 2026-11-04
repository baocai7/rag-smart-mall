package com.example.smartmall.file.application;

import com.example.smartmall.file.domain.FailedProductMediaRepository;
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.error.*;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class OwnedFailedMediaQueryService {
    private static final Set<String> MIME=Set.of("image/png","image/jpeg","image/webp","application/pdf","video/mp4");
    private final CurrentPrincipalProvider principals;
    private final FailedProductMediaRepository repository;
    private final MinioProperties properties;
    public OwnedFailedMediaQueryService(CurrentPrincipalProvider principals,FailedProductMediaRepository repository,MinioProperties properties){this.principals=principals;this.repository=repository;this.properties=properties;}
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public Page list(int page,int size){
        if(page<1||page>200||size<1||size>50)throw new ApiException(ErrorCode.VALIDATION_FAILED,"page must be 1..200 and size 1..50.");
        long actor=actor();
        if(properties.bucket()==null||properties.bucket().isBlank())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"File storage scope is unavailable.");
        long total=repository.countOwnedFailed(actor,properties.bucket());
        var items=repository.findOwnedFailed(actor,properties.bucket(),page,size).stream().map(f->new Item(Long.toString(f.id()),"FAILED",f.createdAt(),f.sizeBytes(),f.contentType()!=null&&MIME.contains(f.contentType())?f.contentType():"application/octet-stream")).toList();
        recheck(actor);
        return new Page(page,size,total,items);
    }
    private long actor(){
        long actor=principals.current().filter(p->p.userId()>0).orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        if(!repository.canManageCatalog(actor))throw new ApiException(ErrorCode.ACCESS_DENIED,"Catalog permission is required.");
        return actor;
    }
    private void recheck(long actor){if(actor()!=actor)throw new ApiException(ErrorCode.ACCESS_DENIED,"Catalog permission is required.");}
    public record Item(String fileId,String status,Instant createdAt,long sizeBytes,String contentType){}
    public record Page(int page,int size,long total,List<Item> items){public Page{items=List.copyOf(items);}}
}
