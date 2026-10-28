package com.example.smartmall.search.application;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.*;
@ConfigurationProperties(prefix="smart-mall.search.product-cleanup")
public record ProductCleanupProperties(@DefaultValue("false")boolean enabled,@DefaultValue("5000")long scanIntervalMs,@DefaultValue("10000")long initialDelayMs,@DefaultValue("5000")long heartbeatIntervalMs,@DefaultValue("1m")Duration maxRunTime){
    @ConstructorBinding public ProductCleanupProperties{maxRunTime=maxRunTime==null?Duration.ofMinutes(1):maxRunTime;if(scanIntervalMs<1000||initialDelayMs<0||heartbeatIntervalMs<1000||heartbeatIntervalMs>20000||maxRunTime.compareTo(Duration.ofSeconds(5))<0||maxRunTime.compareTo(Duration.ofMinutes(2))>0)throw new IllegalArgumentException("Invalid cleanup worker settings.");}
    public ProductCleanupProperties(){this(false,5000,10000,5000,Duration.ofMinutes(1));}
}
