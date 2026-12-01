package com.xsframework.app.auth;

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
        "com.xsframework.module.auth",
        "com.xsframework.app.auth"
})
@EntityScan("com.xsframework.module.auth")
@EnableJpaRepositories("com.xsframework.module.auth")
@OpenAPIDefinition(info = @Info(
        title = "XS Auth Service API",
        version = "1.0.0",
        description = "Auth domain API contract: login, refresh, logout, signing keys."
))
public class AuthServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}
