# ADR 0013: TraceId / MDC observability and the console UI

- Status: Accepted
- Related: ADR 0003 (remote adapters), ADR 0006 (five architecture calibers), ADR 0010 (RBAC), ADR 0012 (outbox relay), VISION (step 4), CI_GATES W04

## Context

`ApiResponse.traceId` existed as a null placeholder, so a support engineer could not correlate a failing request with a log line, and a split deployment lost all correlation at the HTTP boundary. VISION step 4 also called for a console UI, but ADR 0006 decided the frontend is a separate consumer of OpenAPI with **no `admin-ui` Java module** in this repository. Both gaps need closing without weakening the module boundaries or the G03 dependency baseline.

## Decision

1. **A framework-free trace context.** `TraceContext` lives in `xs-common-core` and uses only a `ThreadLocal`. It deliberately does **not** reference SLF4J: `xs-common-core` must stay dependency-free (ArchUnit G04), while remote adapters need to read the trace id without pulling a logging implementation. `xs-starter-web` bridges it into `MDC`.

2. **One servlet filter owns the request scope.** `TraceIdFilter` runs at `Ordered.HIGHEST_PRECEDENCE` in `WebAutoConfiguration`, so tenant resolution, audit logging and `GlobalExceptionHandler` all see the MDC value. It sets `TraceContext`, `MDC["traceId"]` and the `X-Trace-Id` response header, then restores both in `finally` — pooled request threads never leak state.

3. **Inbound ids are untrusted.** `TraceContext.sanitize` accepts only `[A-Za-z0-9_-]{1,64}` after trimming; anything else is replaced by a freshly generated 32-character lowercase hex id. This prevents log forging through embedded newlines and header injection into downstream services.

4. **The response envelope carries the id automatically.** `ApiResponse.ok` / `ApiResponse.fail` read `TraceContext.current()`, so success and error responses (including 404 / 400 from `GlobalExceptionHandler`) are consistent without touching any controller. The 401 JSON written by `JwtTenantFilter` is the only exception — it is hand-written to keep `xs-module-auth` free of Jackson — but the `X-Trace-Id` response header is still present.

5. **Remote calls propagate it.** Both `TenantHeaderInterceptor` implementations (`xs-adapter-user-http`, `xs-adapter-audit-http`) now forward `X-Trace-Id` alongside `X-Tenant-Id`. The receiving service's `TraceIdFilter` reuses the inbound id, so one trace spans order → console in a split deployment.

6. **Batch jobs open the context explicitly.** `OutboxRelay.dispatch` has no request thread. When no trace is active it wraps the batch in `TraceContext.call(TraceContext.generate(), ...)` and puts the id into MDC; an HTTP-triggered dispatch reuses the request's id. This mirrors the `TenantContext.call` rule from ADR 0012 — no implicit ThreadLocal inheritance.

7. **One logging pattern for all nine assemblies.** Each `xs-app-*/application.yml` sets `logging.pattern.level: "%5p [trace=%X{traceId:-}]"`. This is configuration, not a dependency, so G03 is unaffected. `AuditService.record` now logs one INFO line per event, giving every cross-service audit write a greppable trace id.

8. **A static, zero-build console UI.** `xs-app-console/src/main/resources/static/index.html` is a single self-contained page (inline CSS/JS, no npm, no CDN, no new Maven dependency) served same-origin by the console service at `/`. It consumes the runtime `/v3/api-docs` contract plus the tenant / audit / outbox / config / user endpoints, and displays the response-header and response-body trace ids side by side so the correlation is visible. Data is rendered with `textContent`, never `innerHTML`, to avoid XSS. Honouring ADR 0006, there is no `admin-ui` module and no Java frontend build.

## Consequences

- Trace ids are now consistent across the response body, the response header, every log line and both sides of a remote call. The dual-process smoke proved an inbound `split-trace-001` reaches the console as `INFO [trace=split-trace-001] Audit event recorded: actionCode=ORDER_CREATED`.
- Observability here means **correlation**, not metrics or distributed tracing exporters. There is no Micrometer/OTel export, no span model, and no sampling decision; those would be a separate ADR. The `X-Trace-Id` header is compatible with W3C `traceparent` bridging later.
- The UI is deliberately read-mostly: it can create tenants, dispatch the outbox and retry a FAILED event, but it has no login. It is a dev/ops console running in header-trust mode; production use requires the JWT profile and `outbox:*` permission seeding from ADR 0010 / ADR 0012.
- Adding `xs-app-console` as a test-scope dependency of `xs-integration-tests` changes the G03 dependency tree, so the baseline is regenerated in the same commit.
- New regression coverage: 9 `TraceIdIntegrationTest` cases, 4 `ContextPropagationIntegrationTest` cases and 3 `ConsoleUiIntegrationTest` cases (16 tests). The suite grows from 37 to 53 tests.
