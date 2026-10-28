package com.example.smartmall.search.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
@ConfigurationProperties(prefix="smart-mall.search.product-rebuild")
public record ProductRebuildProperties(@DefaultValue("false")boolean enabled,@DefaultValue("5")int batchSize,
        @DefaultValue("5000")long scanIntervalMs,@DefaultValue("10000")long initialDelayMs,
        @DefaultValue("5000")long heartbeatIntervalMs,@DefaultValue("2m")Duration maxBatchRunTime) {
    @ConstructorBinding
    public ProductRebuildProperties {
        maxBatchRunTime=maxBatchRunTime==null?Duration.ofMinutes(2):maxBatchRunTime;
        if(batchSize<1||batchSize>20||scanIntervalMs<1000||initialDelayMs<0||heartbeatIntervalMs<1000||heartbeatIntervalMs>20000
                ||maxBatchRunTime.compareTo(Duration.ofSeconds(5))<0||maxBatchRunTime.compareTo(Duration.ofMinutes(5))>0)throw new IllegalArgumentException("Invalid rebuild worker settings.");
    }
    public ProductRebuildProperties(){this(false,5,5000,10000,5000,Duration.ofMinutes(2));}
}
