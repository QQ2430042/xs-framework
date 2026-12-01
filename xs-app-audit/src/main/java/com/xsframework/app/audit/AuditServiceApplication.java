package com.xsframework.app.audit;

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
        "com.xsframework.module.audit",
        "com.xsframework.app.audit"
})
@EntityScan("com.xsframework.module.audit")
@EnableJpaRepositories("com.xsframework.module.audit")
@OpenAPIDefinition(info = @Info(
        title = "XS Audit Service API",
        version = "1.0.0",
        description = "Audit domain API contract: append and query audit events."
))
public class AuditServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AuditServiceApplication.class, args);
    }
}
