package com.xsframework.app.authz;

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
        "com.xsframework.module.authz",
        "com.xsframework.app.authz"
})
@EntityScan("com.xsframework.module.authz")
@EnableJpaRepositories("com.xsframework.module.authz")
@OpenAPIDefinition(info = @Info(
        title = "XS Authorization Service API",
        version = "1.0.0",
        description = "Authorization domain API contract: RBAC roles, permissions and bindings."
))
public class AuthzServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuthzServiceApplication.class, args);
    }
}
