package com.example.smartmall.search.application;

import com.example.smartmall.catalog.application.CatalogProductIndexQueryService;
import com.example.smartmall.search.domain.*;
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.time.LocalDateTime;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.*;

/** Fresh SQL authorization and catalog/route facts, without Elasticsearch or model I/O. */
@Service
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ,timeout=5)
public class ProductIndexDiagnosticSnapshotService {
    private final ProductIndexDiagnosticRepository repository;
    private final CatalogProductIndexQueryService catalog;
    private final ProductIndexRoutingService routing;
    private final ProductSearchIndexProvisioner indexes;
    private final CurrentPrincipalProvider principals;

    public ProductIndexDiagnosticSnapshotService(ProductIndexDiagnosticRepository repository,
            CatalogProductIndexQueryService catalog,ProductIndexRoutingService routing,
            ProductSearchIndexProvisioner indexes,CurrentPrincipalProvider principals) {
        this.repository=repository;this.catalog=catalog;this.routing=routing;this.indexes=indexes;this.principals=principals;
    }

    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public Snapshot load(long productId) {
        if(productId<=0)throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid product identity.");
        try {
            long actor=actor();
            if(!repository.mayRead(actor))throw denied();
            var found=repository.product(productId);
            if(found.isEmpty()){recheck(actor);throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Product was not found.");}
            var state=found.get();
            if(state.businessVersion()<0||state.businessVersion()==Long.MAX_VALUE||state.confirmedVersion()<0)
                throw new IllegalStateException("Invalid product version state.");
            var projection=catalog.snapshot(productId).orElseThrow(()->new IllegalStateException("Product projection disappeared."));
            if(projection.version()!=state.businessVersion())throw new IllegalStateException("Product projection is inconsistent.");
            var configured=indexes.configuredContract();
            var snapshot=new Snapshot(actor,configured,routing.resolve(configured),state,projection.product().isPresent(),
                    repository.lastIncrementalSuccessAt(productId));
            recheck(actor);return snapshot;
        } catch(DataAccessException|TransactionException|IllegalStateException|IllegalArgumentException e) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product index diagnostic is currently unavailable.");
        }
    }

    public void confirm(Snapshot observed) {
        if(!load(observed.product().id()).equals(observed))
            throw new ApiException(ErrorCode.STATE_CONFLICT,"Product or index route changed during observation; retry.");
    }

    private long actor() {
        return principals.current().filter(p->p.userId()>0)
                .orElseThrow(()->new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
    }
    private void recheck(long actor) {
        if(actor()!=actor||!repository.mayRead(actor))throw denied();
    }
    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED,"Current product index diagnostic permission is required.");
    }

    public record Snapshot(long actor,ProductSearchIndexContract configured,ProductIndexRoute route,
            ProductIndexDiagnosticRepository.ProductState product,boolean indexable,
            LocalDateTime lastIncrementalSuccessAt) { }
}
