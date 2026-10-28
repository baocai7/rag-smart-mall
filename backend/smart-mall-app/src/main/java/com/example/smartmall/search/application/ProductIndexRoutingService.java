package com.example.smartmall.search.application;

import com.example.smartmall.search.domain.*;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductIndexRoutingService {
    private final ProductIndexRoutingRepository repository;
    public ProductIndexRoutingService(ProductIndexRoutingRepository repository){this.repository=repository;}
    @Transactional(readOnly=true)
    public ProductIndexRoute resolve(ProductSearchIndexContract configured){
        configured.requireProvisionable();
        var route=repository.find(configured.indexPrefix()).orElseGet(()->new ProductIndexRoute(configured.version(),configured.embeddingDimensions(),null,null,0));
        if(route.embeddingDimensions()!=configured.embeddingDimensions())throw new IllegalStateException("Product index routing dimensions differ from current configuration.");
        return route;
    }
    @Transactional
    public boolean abandonUnpublishedBuilding(ProductSearchIndexContract configured,ProductIndexRoute route){
        if(route.buildingJobId()==null)return false;
        return repository.abandonUnpublishedBuilding(configured.indexPrefix(),route.buildingJobId(),LocalDateTime.now(ZoneOffset.UTC));
    }
}
