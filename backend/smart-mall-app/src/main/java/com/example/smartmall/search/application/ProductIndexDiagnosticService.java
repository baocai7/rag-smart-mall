package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.*;
import com.example.smartmall.shared.error.*;
import java.time.Clock;
import java.time.Instant;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.*;

@Service
@Transactional(propagation=Propagation.NEVER)
public class ProductIndexDiagnosticService {
    private final ProductIndexDiagnosticSnapshotService snapshots;
    private final ProductIndexInventory inventory;
    private final ProductIndexMetadataReader documents;
    private final Clock clock;

    public ProductIndexDiagnosticService(ProductIndexDiagnosticSnapshotService snapshots,
            ProductIndexInventory inventory,ProductIndexMetadataReader documents,Clock clock) {
        this.snapshots=snapshots;this.inventory=inventory;this.documents=documents;this.clock=clock;
    }

    public Diagnostic read(long productId) {
        try {
            var sql=snapshots.load(productId);
            var active=new ProductSearchIndexContract(sql.configured().indexPrefix(),sql.route().activeGeneration(),
                    sql.route().embeddingDimensions());
            requireReadGeneration(sql.configured(),active.version());
            var before=inventory.inspect(active);
            if(!before.present())throw new IllegalStateException("Active index is unavailable.");
            var document=documents.read(active,productId);
            if(!before.equals(inventory.inspect(active)))throw conflict();
            requireReadGeneration(sql.configured(),active.version());
            snapshots.confirm(sql);
            var product=sql.product();
            return new Diagnostic(Long.toString(productId),product.status(),product.deleted(),sql.indexable(),
                    Long.toString(product.businessVersion()),Long.toString(product.confirmedVersion()),
                    active.version(),sql.route().revision(),active.physicalIndexName(),before.indexUuid(),
                    document.present(),text(document.sourceVersion()),text(document.externalVersion()),document.status(),
                    comparison(sql,document),sql.lastIncrementalSuccessAt(),clock.instant());
        } catch(ApiException e) { throw e; }
        catch(DataAccessException|TransactionException|IllegalArgumentException|IllegalStateException e) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Product index diagnostic is currently unavailable.");
        }
    }

    private void requireReadGeneration(ProductSearchIndexContract configured,int expected) {
        if(inventory.readGeneration(configured)!=expected)throw conflict();
    }

    private String comparison(ProductIndexDiagnosticSnapshotService.Snapshot sql,ProductIndexMetadataReader.Observation doc) {
        if(!doc.present())return sql.indexable()?"MISSING_DOCUMENT":"ABSENT_NOT_INDEXABLE";
        if(!doc.validMetadata())return "INVALID_DOCUMENT";
        if(doc.externalVersion()!=doc.sourceVersion()+1)return "VERSION_CONFLICT";
        if(doc.sourceVersion()<sql.product().businessVersion())return "ES_BEHIND";
        if(doc.sourceVersion()>sql.product().businessVersion())return "ES_AHEAD";
        if(!doc.status().equals(sql.indexable()?"ON_SALE":"OFF_SALE"))return "STATE_MISMATCH";
        return "VERSION_MATCH";
    }
    private String text(Long value) { return value==null?null:Long.toString(value); }
    private ApiException conflict() { return new ApiException(ErrorCode.STATE_CONFLICT,"Product index identity or read generation changed; retry."); }

    @io.swagger.v3.oas.annotations.media.Schema(name="ProductIndexDiagnostic")
    public record Diagnostic(String productId,String productStatus,boolean deleted,boolean expectedSearchable,
            String businessVersion,String confirmedProjectionVersion,int activeGeneration,long routingRevision,
            String physicalIndex,String indexUuid,boolean documentPresent,String esSourceVersion,
            String esExternalVersion,String esDocumentStatus,String comparison,
            java.time.LocalDateTime lastIncrementalSuccessAt,Instant observedAt) { }
}
