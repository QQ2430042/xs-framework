package com.xsframework.app.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = {
        "com.xsframework.common",
        "com.xsframework.api",
        "com.xsframework.starter",
        "com.xsframework.module.config",
        "com.xsframework.app.config"
})
@EntityScan("com.xsframework.module.config")
@EnableJpaRepositories("com.xsframework.module.config")
@OpenAPIDefinition(info = @Info(
        title = "XS Config Service API",
        version = "1.0.0",
        description = "Config domain API contract: tenant-scoped configuration items."
))
public class ConfigServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConfigServiceApplication.class, args);
    }
}
