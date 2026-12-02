# Feature: Request trace id propagation (ADR 0013)

The framework must attach one correlation id to every request, expose it on the
response and in logs, and keep it intact across a service split.

## Scenario: A request arrives without a trace id

- **Given** the monolith is running in development mode
- **When** `GET /api/v1/tenants` is sent without an `X-Trace-Id` header
- **Then** the JSON response `traceId` is a 32-character lowercase hex string
- **And** the `X-Trace-Id` response header equals the JSON `traceId`
- **And** every log line emitted while handling the request carries `trace=<that id>`

## Scenario: A caller supplies a safe trace id

- **Given** a client wants to correlate a chain of calls
- **When** `GET /api/v1/tenants` is sent with `X-Trace-Id: client-trace_001`
- **Then** the JSON response `traceId` is exactly `client-trace_001`
- **And** the `X-Trace-Id` response header is exactly `client-trace_001`

## Scenario: A caller supplies an unsafe trace id

- **Given** a header value containing spaces, control characters, or more than 64 characters
- **When** the request reaches `TraceIdFilter`
- **Then** `TraceContext.sanitize` rejects the value
- **And** a freshly generated 32-character hex id is used instead
- **And** the response header and body agree on the replacement

Examples of rejected values: `bad value with spaces`, `line\nbreak`, `a` repeated 65 times, empty string.

## Scenario: A business failure still carries the trace id

- **Given** an order that does not exist
- **When** `GET /api/v1/orders/{randomUuid}` is sent with `X-Trace-Id: trace-404`
- **Then** the HTTP status is 404 with `code = NOT_FOUND`
- **And** the JSON response `traceId` is `trace-404`
- **And** the `X-Trace-Id` response header is `trace-404`

## Scenario: A split deployment keeps the same trace across the HTTP boundary

- **Given** `xs-app-console` and `xs-app-order` are running with the audit port in remote mode
- **When** `POST /api/v1/orders` is sent to the order service with `X-Trace-Id: split-trace-001`
- **Then** the order response body and `X-Trace-Id` header both contain `split-trace-001`
- **And** the `AuditPort` HTTP call forwards `X-Trace-Id: split-trace-001`
- **And** the console service logs `INFO [trace=split-trace-001] Audit event recorded: actionCode=ORDER_CREATED`
- **And** the console's audit query returns the matching event for that tenant

## Scenario: A scheduled batch job opens its own trace context

- **Given** `OutboxRelayScheduler` invokes `OutboxRelay.dispatch` outside any request thread
- **When** no `TraceContext` is active
- **Then** the relay wraps the batch in `TraceContext.call(generate(), ...)`
- **And** it puts the generated id into MDC for the duration of the batch
- **And** it removes the MDC value in `finally`
- **But When** `dispatch` is triggered from an HTTP endpoint, it reuses the request's existing trace id instead

## Scenario: A pooled request thread is left clean

- **Given** a request carrying `X-Trace-Id: cleanup-trace` has completed
- **Then** `TraceContext.current()` is null on that thread
- **And** `MDC.get("traceId")` is null on that thread

## Scenario: The console UI exposes the correlation

- **Given** a browser opens `/` on `xs-app-console`
- **Then** the welcome page forwards to `index.html`
- **And** the page loads the runtime `/v3/api-docs` contract and shows the service name, version and path count
- **And** it lists tenants, audit events, outbox events and config items for the configured tenant
- **And** the status bar shows the last response's `X-Trace-Id` header and JSON `traceId` side by side with an equality indicator
- **And** a user can create a tenant, dispatch the outbox relay, retry a `FAILED` event, and supply a custom trace id
