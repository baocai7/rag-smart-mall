package com.example.smartmall.bootstrap.config;

import com.example.smartmall.shared.trace.TraceIdGenerator;
import java.security.SecureRandom;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class FoundationConfiguration {

    @Bean
    Clock applicationClock() {
        return Clock.systemUTC();
    }

    @Bean
    SecureRandom secureRandom() {
        return new SecureRandom();
    }

    @Bean
    TraceIdGenerator traceIdGenerator(Clock applicationClock, SecureRandom secureRandom) {
        return new TraceIdGenerator(applicationClock, secureRandom);
    }
}
