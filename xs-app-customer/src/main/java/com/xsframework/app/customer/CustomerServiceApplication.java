package com.xsframework.app.customer;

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
        "com.xsframework.module.customer",
        "com.xsframework.app.customer"
})
@EntityScan("com.xsframework.module.customer")
@EnableJpaRepositories("com.xsframework.module.customer")
@EnableScheduling
@OpenAPIDefinition(info = @Info(
        title = "XS Customer Service API",
        version = "1.0.0",
        description = "Customer business domain contract: tenant-private customer master data."
))
public class CustomerServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CustomerServiceApplication.class, args);
    }
}
