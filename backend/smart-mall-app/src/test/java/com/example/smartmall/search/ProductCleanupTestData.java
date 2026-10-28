package com.example.smartmall.search;
import com.example.smartmall.search.application.*;
import com.example.smartmall.search.domain.*;
import java.time.*;import java.util.*;
final class ProductCleanupTestData{
    static final String NS="cleanup-test",HASH="a".repeat(64);static final LocalDateTime NOW=LocalDateTime.of(2026,10,27,14,0);
    static ProductCleanupTask task(String status,int attempts){return new ProductCleanupTask(100,"PC-100",NS,20,7,7,HASH,2,2,"uuid-2",HASH,status,attempts,Math.min(attempts,3),null,null,"owner","token",NOW.plusSeconds(60),NOW,NOW,null);}
    static ProductCleanupCommand command(){return new ProductCleanupCommand(UUID.fromString("00000000-0000-0000-0000-000000000001"),20,NS+"_product_v2","uuid-2",HASH,"DELETE_INDEX");}
    static ProductIndexCleanupService.Review review(boolean eligible){var source=new ProductRebuildJob(20,"PR-20",NS,7,HASH,1,2,2,HASH,1,1,1,1,1,"PUBLISHED",null,null,null,null,NOW.minusDays(9),NOW.minusDays(9),NOW.minusDays(8));var snapshot=new ProductIndexCleanupSnapshotService.Snapshot(7,new ProductSearchIndexContract(NS,1,2),new ProductIndexRoute(6,2,null,null,8),null,3,List.of(source),NOW);var candidate=new ProductIndexCleanupService.CleanupCandidate("20",2,"PUBLISHED",source.finishedAt(),NS+"_product_v2",true,"uuid-2",eligible,List.of(),eligible?HASH:null);return new ProductIndexCleanupService.Review(snapshot,new ProductIndexCleanupService.CleanupPage(List.of(candidate),null,6,6,8,3,7,NOW));}
}
