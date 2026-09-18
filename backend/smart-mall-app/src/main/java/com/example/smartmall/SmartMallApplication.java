package com.example.smartmall;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class SmartMallApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartMallApplication.class, args);
    }
}
