package com.xsframework.it;

import com.xsframework.app.console.ConsoleServiceApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ADR 0013: the console assembly hosts the zero-build static UI and exposes the
 * runtime OpenAPI contract the UI consumes. Both must stay reachable.
 */
@SpringBootTest(
        classes = ConsoleServiceApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:xs_console_ui;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
        }
)
@AutoConfigureMockMvc
class ConsoleUiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void welcomePageForwardsToTheConsoleDocument() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));
    }

    @Test
    void servesTheConsoleDocumentWithTraceInstrumentation() throws Exception {
        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/html"))
                // ASCII-only markers: MockMvc decodes static resources with the platform
                // charset, while a browser honours the <meta charset="UTF-8"> tag.
                .andExpect(content().string(containsString("<meta charset=\"UTF-8\">")))
                .andExpect(content().string(containsString("xs-framework")))
                .andExpect(content().string(containsString("X-Trace-Id")))
                .andExpect(content().string(containsString("id=\"token\"")))
                .andExpect(content().string(containsString("Authorization")))
                .andExpect(content().string(containsString("/api/v1/outbox-events")))
                .andExpect(content().string(containsString("ADR 0013")))
                .andExpect(header().exists("X-Trace-Id"));
    }

    @Test
    void servesBuiltInLoginFormForProductionJwt() throws Exception {
        // ADR 0016 FP5: the UI can obtain its own JWT from the bootstrap login endpoint
        // instead of requiring a manually pasted token. ASCII-only markers only.
        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"login-panel\"")))
                .andExpect(content().string(containsString("id=\"login-user\"")))
                .andExpect(content().string(containsString("id=\"login-pass\"")))
                .andExpect(content().string(containsString("id=\"btn-login\"")))
                .andExpect(content().string(containsString("/api/v1/auth/login")))
                .andExpect(content().string(containsString("xs.console.accessToken")))
                .andExpect(content().string(containsString("btn-logout")));
    }

    @Test
    void exposesRuntimeOpenApiWithOutboxContract() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("XS Console Service API"))
                .andExpect(jsonPath("$.paths['/api/v1/outbox-events']").exists());
    }
}
