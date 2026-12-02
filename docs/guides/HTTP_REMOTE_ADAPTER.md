# HTTP 声明式远程适配器使用说明

ADR 0003 已决定：跨服务同步调用只用 HTTP/JSON 声明式客户端，**不引入 gRPC**。本文说明如何把某个 `api-*` 端口从本地实现切换到 HTTP 远程实现，业务代码零改动。

## 1. 已实现的样例

`xs-adapter-user-http` 为 `UserPort` 提供远程实现：

| 类 | 职责 |
|---|---|
| `UserHttpExchange` | `@HttpExchange("/api/v1/users")` 声明式客户端接口：`POST` 创建、`GET /{userId}` 查询 |
| `RemoteUserPort` | `implements UserPort`，把 `UserHttpExchange` 的响应解包成 `UserView`；失败时抛 `BusinessException` |
| `RemoteResponse<T>` | 对齐 `ApiResponse` 的线格式（`code/message/data/traceId`），避免依赖 `xs-starter-web` |
| `TenantHeaderInterceptor` | 每次出站请求传播当前 `TenantContext` 的 `X-Tenant-Id` 与 `TraceContext` 的 `X-Trace-Id`（ADR 0013） |
| `UserHttpAdapterAutoConfiguration` | 仅在 `xs.adapters.user.mode=remote` 时注册上述 Bean |

切换机制：

- `UserService`（本地实现）标注 `@ConditionalOnProperty(prefix="xs.adapters.user", name="mode", havingValue="local", matchIfMissing=true)`
- 远程适配器标注 `havingValue="remote"`

两者互斥，因此注入 `UserPort` 的 Controller 无需任何改动。

## 2. 两种模式的配置

默认（本地，无需配置）：

```yaml
xs:
  adapters:
    user:
      mode: local   # 或省略
```

远程模式：

```yaml
xs:
  adapters:
    user:
      mode: remote
      base-url: http://127.0.0.1:18080   # 上游 user API 所在服务
```

`base-url` 未配置时默认 `http://127.0.0.1:18081`。

## 3. 端到端实测（已验证）

```bash
# 终端 1：单体作为上游（含本地 UserPort）
java -jar xs-app-monolith/target/xs-app-monolith-0.1.0-SNAPSHOT-boot.jar --server.port=18080

# 终端 2：用户服务切到 remote 模式，指向上游
java -jar xs-app-user/target/xs-app-user-0.1.0-SNAPSHOT-boot.jar \
  --server.port=18081 \
  --xs.adapters.user.mode=remote \
  --xs.adapters.user.base-url=http://127.0.0.1:18080

# 终端 3：调用 18081，请求实际经 HTTP 打到 18080
curl -X POST http://127.0.0.1:18081/api/v1/users \
  -H 'Content-Type: application/json' -H 'X-Tenant-Id: tenant-remote' \
  -d '{"username":"adapter-user","displayName":"Adapter"}'
```

实测结果：返回 `code=0`，`tenantId=tenant-remote`；随后直接用 `GET http://127.0.0.1:18080/api/v1/users/{id}` 带上同租户可查回，换租户返回 404。证明：

1. 端口实现切换生效（18081 自身没有写库，数据在上游）；
2. 租户头经 `TenantHeaderInterceptor` 传播到上游，RLS 判定正确；
3. 响应线格式与本地模式完全一致。

## 4. 自动化测试

`xs-tests/xs-integration-tests` 中：

- `UserPortLocalSelectionTest`：默认模式注入的是 `UserService`
- `UserPortRemoteSelectionTest`：`mode=remote` 时注入的是 `RemoteUserPort`

两者共用 `MonolithApplication`，只靠属性区分，证明切换是装配层决策。

## 5. 给新域加远程适配器

以 `order` 为例：

1. 新建 `xs-adapter-order-http`，依赖 `xs-api-order` + `spring-boot-starter-webmvc`。
2. 照 `UserHttpExchange` 写 `@HttpExchange` 接口（路径对齐该域 Controller 的 authored OpenAPI）。
3. 实现 `RemoteOrderPort implements OrderPort`，解包 `RemoteResponse`。
4. 写自动配置，条件为 `xs.adapters.order.mode=remote`，并注册到 `AutoConfiguration.imports`。
5. 给本地 `OrderService` 加相同的 `@ConditionalOnProperty(mode=local, matchIfMissing=true)`。
6. 在需要远程能力的 app pom 中加适配器依赖；补 bean 选择测试。

约束：

- 适配器**不得**被 `api.*` 引用（保持纯 Java 契约）。
- 契约变更必须同时更新 authored spec 与运行时契约，G05/G06/G07 会拦截漂移。
- 异步事件不走同步适配器，走 transactional outbox（ADR 0012 已实现）；relay 的最终投递端可以是另一个 HTTP 适配器。

## 6. 第二个适配器：`AuditPort`（控制面汇聚）

`xs-adapter-audit-http` 是 `xs-app-order` 拆分时使用的真实适配器，与 `UserPort` 的写法一致：

| 类 | 职责 |
|---|---|
| `AuditHttpExchange` | `@HttpExchange("/api/v1/audit-events")`：`POST` 记录、`GET /{id}`、`GET` 带可选过滤查询 |
| `RemoteAuditPort` | `implements AuditPort`，把 `RecordAuditCommand` 原样发给 console（字段名与服务端 `RecordAuditRequest` 一致），必要时用 `TenantContext` 补齐 `tenantId` |
| `TenantHeaderInterceptor` | 出站传播 `X-Tenant-Id` 与 `X-Trace-Id` |
| `AuditHttpAdapterAutoConfiguration` | 仅 `xs.adapters.audit.mode=remote` 时生效，`@ConditionalOnMissingBean(AuditPort.class)` |

与 `UserPort` 不同：`xs-app-order` **不装配** `xs-module-audit`，所以本地 `AuditService` 根本不在 classpath，无需给本地实现加 `@ConditionalOnProperty`；`@ConditionalOnMissingBean` 只是防御性兜底。

## 7. 服务拆分实测（console + order，已验证）

```bash
# 终端 1：控制面服务（本地 AuditService / 全局审计表 / outbox console）
java -jar xs-app-console/target/xs-app-console-0.1.0-SNAPSHOT-boot.jar --server.port=18088

# 终端 2：业务服务（本地 outbox + 定时 relay + remote audit adapter）
XS_CONSOLE_URL=http://127.0.0.1:18088 \
  java -jar xs-app-order/target/xs-app-order-0.1.0-SNAPSHOT-boot.jar --server.port=18087

# 终端 3：在 18087 创建订单
curl -X POST http://127.0.0.1:18087/api/v1/orders \
  -H 'Content-Type: application/json' -H 'X-Tenant-Id: split-tenant' \
  -d '{"orderCustomerId":"customer-001","orderItems":[{"productName":"Keyboard","itemQuantity":2,"itemUnitPrice":10.00}]}'
```

`xs-app-order` 的 `application.yml` 已默认设置：

```yaml
xs:
  adapters:
    audit:
      mode: remote
      base-url: ${XS_CONSOLE_URL:http://127.0.0.1:18088}
  outbox:
    delivery-mode: remote-audit
    relay-enabled: true
    relay-interval-ms: 3000
```

端到端链路：

1. 业务写入 `st_order` / `st_order_item` / `st_outbox_event` 在**同一个本地事务**（ADR 0012）；
2. `OrderService.recordAudit` 经 `RemoteAuditPort` 把 `ORDER_CREATED` 同步 POST 到 console 的 `/api/v1/audit-events`，`X-Tenant-Id` 与 `X-Trace-Id` 由拦截器传播（ADR 0013）；
3. `OutboxRelayScheduler` 每 3 秒跑一次 `OutboxRelay.dispatch(0)`，逐个租户显式 `TenantContext.call` 打开上下文；
4. `AuditOutboxDeliveryConfiguration` 提供 `@Primary OutboxDeliveryPort`，把每条 `PENDING` 事件转成审计命令经 HTTP 投递到 console（`actorCode=OUTBOX_RELAY`），成功后行变 `PUBLISHED`。

实测结果（双进程 H2）：创建订单 `code=0` / `tenantId=split-tenant` / 金额 `20.00`；console 查到 1 条 `ORDER_CREATED`（租户正确）；order 侧 outbox 初始 `PENDING`，等待定时 relay 后变 `PUBLISHED`；console 再查到 1 条 `actorCode=OUTBOX_RELAY` 的记录。

拓扑说明：**每个装配 `xs-starter-outbox` 的服务拥有自己的本地 outbox 表与 relay**（否则跨库写就失去事务原子性）；console 的 outbox 端点查的是控制面自己产生的事件，当前为空。PostgreSQL 上 relay 的跨租户发现依赖 V16 的 sentinel 策略（`app.tenant_id = '__none__'`），业务服务的普通 login 即可工作，**不需要**授予 `xs_console` 角色（该角色会连带放开全局租户/密钥/权限字典表，属于越权）。
