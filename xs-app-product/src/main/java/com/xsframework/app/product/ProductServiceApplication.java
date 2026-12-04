package com.xsframework.app.product;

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
        "com.xsframework.module.product",
        "com.xsframework.app.product"
})
@EntityScan("com.xsframework.module.product")
@EnableJpaRepositories("com.xsframework.module.product")
@EnableScheduling
@OpenAPIDefinition(info = @Info(
        title = "XS Product Service API",
        version = "1.0.0",
        description = "Product business domain contract: tenant-private product master data."
))
public class ProductServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ProductServiceApplication.class, args);
    }
}
