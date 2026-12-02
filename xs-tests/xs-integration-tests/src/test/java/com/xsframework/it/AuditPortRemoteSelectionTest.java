package com.xsframework.it;

import com.xsframework.adapter.audit.http.AuditHttpAdapterAutoConfiguration;
import com.xsframework.adapter.audit.http.RemoteAuditPort;
import com.xsframework.api.audit.AuditPort;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bean selection for the audit HTTP adapter (ADR 0003). The wire call itself is covered
 * by the two-process split-deployment smoke; here we only prove the local/remote switch.
 */
class AuditPortRemoteSelectionTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AuditHttpAdapterAutoConfiguration.class));

    @Test
    void remoteModeRegistersHttpAdapter() {
        runner.withPropertyValues("xs.adapters.audit.mode=remote")
                .run(context -> assertInstanceOf(RemoteAuditPort.class, context.getBean(AuditPort.class)));
    }

    @Test
    void defaultModeLeavesAdapterInactive() {
        runner.run(context -> assertTrue(context.getBeansOfType(AuditPort.class).isEmpty()));
    }
}
