package com.ghaslago;

import com.ghaslago.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Ghasla Go - laundry pickup and return service for one pilot zone in Jeddah.
 *
 * Layers (see docs/ARCHITECTURE.md):
 *   web (REST controllers, DTOs)  ->  service (booking and handoff rules)
 *   ->  repository (Spring Data JPA)  ->  relational database (H2 / MySQL).
 */
@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(AppProperties.class)
public class GhaslaGoApplication {

    public static void main(String[] args) {
        SpringApplication.run(GhaslaGoApplication.class, args);
    }
}
