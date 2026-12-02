package com.xsframework.it;

import com.xsframework.api.authz.AuthzPort;
import com.xsframework.api.authz.RequirePermission;
import com.xsframework.common.AuthPrincipal;
import com.xsframework.common.TraceContext;
import com.xsframework.module.authz.interceptor.AuthorizationInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ADR 0015 FP3 — a standalone business service (order) has no role/permission tables and
 * therefore no {@link AuthzPort} bean. The interceptor must still work in {@code claims}
 * mode, while {@code local} mode must fail fast instead of quietly allowing the request.
 *
 * <p>These are pure unit tests: no Spring context is started, and no additional assembly is
 * put on the test classpath (which would risk colliding application*.yml files).</p>
 */
class AuthorizationInterceptorOptionalPortTest {

    private static final String PERMISSION_KEY = "order:create";

    static class SecuredController {
        @RequirePermission(PERMISSION_KEY)
        public void create() {
        }
    }

    static class OpenController {
        public void read() {
        }
    }

    /** An empty provider: exactly what a claims-only standalone assembly injects. */
    private static ObjectProvider<AuthzPort> emptyAuthzPort() {
        return new DefaultListableBeanFactory().getBeanProvider(AuthzPort.class);
    }

    private static HandlerMethod securedHandler() throws Exception {
        return new HandlerMethod(new SecuredController(), SecuredController.class.getMethod("create"));
    }

    private static MockHttpServletRequest requestWithPrincipal(List<String> permissions) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(AuthPrincipal.REQUEST_ATTRIBUTE,
                new AuthPrincipal.Value("user-1", "tenant-1", permissions));
        return request;
    }

    @Test
    void claimsModeAllowsFromSnapshotWithoutAnyAuthzPortBean() throws Exception {
        AuthorizationInterceptor interceptor =
                new AuthorizationInterceptor(emptyAuthzPort(), AuthorizationInterceptor.MODE_CLAIMS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(
                requestWithPrincipal(List.of(PERMISSION_KEY)), response, securedHandler()));
    }

    @Test
    void claimsModeDeniesWhenSnapshotLacksThePermission() throws Exception {
        AuthorizationInterceptor interceptor =
                new AuthorizationInterceptor(emptyAuthzPort(), AuthorizationInterceptor.MODE_CLAIMS);
        MockHttpServletRequest request = requestWithPrincipal(List.of("order:pay"));
        MockHttpServletResponse response = new MockHttpServletResponse();
        TraceContext.set("trace-claims-deny");
        try {
            assertFalse(interceptor.preHandle(request, response, securedHandler()));
        } finally {
            TraceContext.clear();
        }
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"code\":\"FORBIDDEN\""));
        assertTrue(response.getContentAsString().contains("\"traceId\":\"trace-claims-deny\""));
    }

    @Test
    void claimsModeIgnoresAnEmptySnapshotAndNeverConsultsAStore() throws Exception {
        AuthorizationInterceptor interceptor =
                new AuthorizationInterceptor(emptyAuthzPort(), AuthorizationInterceptor.MODE_CLAIMS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(
                requestWithPrincipal(List.of()), response, securedHandler()));
        assertEquals(403, response.getStatus());
    }

    @Test
    void localModeWithoutAnAuthzPortFailsFastRatherThanAllowing() throws Exception {
        AuthorizationInterceptor interceptor =
                new AuthorizationInterceptor(emptyAuthzPort(), AuthorizationInterceptor.MODE_LOCAL);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> interceptor.preHandle(
                        requestWithPrincipal(List.of(PERMISSION_KEY)),
                        new MockHttpServletResponse(), securedHandler()));
        assertTrue(ex.getMessage().contains("claims mode"), ex.getMessage());
    }

    @Test
    void devHeaderModeWithoutPrincipalStillPasses() throws Exception {
        AuthorizationInterceptor interceptor =
                new AuthorizationInterceptor(emptyAuthzPort(), AuthorizationInterceptor.MODE_LOCAL);
        MockHttpServletRequest request = new MockHttpServletRequest();

        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), securedHandler()),
                "no verified principal means dev mode; authorization is not enforced");
    }

    @Test
    void unannotatedHandlerNeverChecksPermissions() throws Exception {
        AuthorizationInterceptor interceptor =
                new AuthorizationInterceptor(emptyAuthzPort(), AuthorizationInterceptor.MODE_LOCAL);

        assertTrue(interceptor.preHandle(new MockHttpServletRequest(),
                new MockHttpServletResponse(),
                new HandlerMethod(new OpenController(), OpenController.class.getMethod("read"))));
    }
}
