package com.xsframework.app.console;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Control-plane assembly (ADR 0002 / VISION step 3). Owns console domains plus the
 * outbox console; business services reach it through remote adapters over HTTP/JSON.
 */
@SpringBootApplication(scanBasePackages = {
        "com.xsframework.common",
        "com.xsframework.api",
        "com.xsframework.starter",
        "com.xsframework.module",
        "com.xsframework.app.console"
})
@EntityScan("com.xsframework.module")
@EnableJpaRepositories("com.xsframework.module")
@OpenAPIDefinition(info = @Info(
        title = "XS Console Service API",
        version = "1.0.0",
        description = "Control-plane API contract: tenants, users, auth, audit, config, authorization and outbox."
))
public class ConsoleServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ConsoleServiceApplication.class, args);
    }
}
