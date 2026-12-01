package com.xsframework.app.order;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = {
        "com.xsframework.common",
        "com.xsframework.api",
        "com.xsframework.starter",
        "com.xsframework.module.order",
        "com.xsframework.app.order"
})
@EntityScan("com.xsframework.module.order")
@EnableJpaRepositories("com.xsframework.module.order")
@EnableScheduling
@OpenAPIDefinition(info = @Info(
        title = "XS Order Service API",
        version = "1.0.0",
        description = "First business domain API contract: tenant-private orders with line items."
))
public class OrderServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrderServiceApplication.class, args);
    }
}
