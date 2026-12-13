package com.osint;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class EagleEyeCollectorApplication {
    public static void main(String[] args) {
        SpringApplication.run(EagleEyeCollectorApplication.class, args);
    }
}
