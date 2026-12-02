# xs-framework

基于 Spring Boot 4 / JDK 25 / JPA 的长期维护服务基座，采用 SDD（Spec-Driven Development）方式演进。同一套 `api-* / module-* / starter-* / app-*` 模块即可装配为**单体**，也可拆成**独立微服务**。

> **交付状态（2026-12-02）**：全部开发成果**已推送到 `origin/main`**，本地 `main` 与远程同指 `f6c20c5…`。8 个功能域（auth / audit / config / authz / order / outbox / observability / 控制面生产化）共 8 个功能 commit 全部在线、sha 未改写；历史通过 merge commit 与远程基线 `410f353` 接通，未使用 force push、未丢失远程历史。清单、接通方式与推送通道说明见 `docs/spec/DELIVERY_STATUS.md`。

## 技术基线

| 项 | 版本 |
|---|---|
| JDK | 25（LTS） |
| Spring Boot | 4.2.0 |
| Spring Framework | 7.1.0 |
| Spring Cloud | 2026.0.0（BOM） |
| Hibernate ORM | 7.4.15.Final |
| PostgreSQL | 目标基线 19；真实 RLS 验证环境 17.12（开发态 H2） |
| Flyway | 12.11.0 |

完整版本清单在 `xs-dependencies/pom.xml`；版本基线决策见 `docs/adr/0001-package-and-version-baseline.md`。

## 模块一览

- `xs-common-core` — 零框架内核：统一响应、错误码、租户上下文、`TraceContext` 链路标识、ID 生成
- `xs-api-user` / `xs-api-tenant` / `xs-api-auth` / `xs-api-audit` / `xs-api-config` / `xs-api-authz` / `xs-api-order` / `xs-api-outbox` — 领域端口与 DTO（纯 Java，无框架注解）
- `xs-starter-web` / `xs-starter-data` / `xs-starter-outbox` — Web / 数据 / 事务性 outbox 横切（`BaseEntity` 租户私有、`GlobalEntity` 控制面全局、`TraceIdFilter` + MDC）
- `xs-module-user` / `xs-module-tenant` / `xs-module-auth` / `xs-module-audit` / `xs-module-config` / `xs-module-authz` / `xs-module-order` — 领域垂直切片：Entity / Repository / Service / Controller + Flyway
- `xs-adapter-user-http` / `xs-adapter-audit-http` — HTTP 声明式远程适配器（`@HttpExchange` + `RestClient`），租户头与链路头透传
- `xs-app-monolith`（18080）、`xs-app-user`（18081）、`xs-app-tenant`（18082）、`xs-app-auth`（18083）、`xs-app-audit`（18084）、`xs-app-config`（18085）、`xs-app-authz`（18086）、`xs-app-order`（18087）、`xs-app-console`（18088） — 九种装配；console 在 `/` 同源托管静态控制台 UI，并额外提供生产 JWT profile（ADR 0014）
- `xs-tests/xs-arch-tests` / `xs-tests/xs-integration-tests` — ArchUnit 边界门禁 + HTTP 全链路测试

完整职责表：`docs/spec/MODULE_CATALOG.md`（初始基线快照；最新清单见 `docs/spec/VISION.md`）。

## 快速开始

```bash
# 门禁全套（enforcer → 依赖基线 → 编译测试 → OpenAPI lint/覆盖/漂移 → 密钥扫描）
bash scripts/ci/verify.sh

# 一键演示：构建九种装配 → 启动三个基线服务 → 冒烟 → 停止
bash scripts/deploy/demo.sh

# 手动启动单体并调用（带上自定义链路标识，响应头与响应体都会回显）
bash scripts/deploy/start.sh monolith
curl -i -H 'X-Tenant-Id: tenant-1' -H 'X-Trace-Id: my-trace-001' \
  -H 'Content-Type: application/json' \
  -d '{"username":"zhangsan","displayName":"张三"}' \
  http://127.0.0.1:18080/api/v1/users
bash scripts/deploy/stop.sh monolith

# 启动控制面服务并打开控制台 UI（http://127.0.0.1:18088/）
bash scripts/deploy/start.sh console
bash scripts/deploy/stop.sh console
```

JDK 25 由部署脚本自动探测（`.tools/jdk25` → `JAVA_HOME` → `PATH`），无需手动设置。详细部署说明见 `docs/guides/DEPLOYMENT.md`。

## 远程适配器（微服务模式）

```bash
# 上游：单体（含本地 UserPort）
bash scripts/deploy/start.sh monolith

# 下游：18081 以 remote 模式指向 18080，业务代码零改动
# start.sh 只负责标准启动，remote 开关需直接传给 boot jar
.tools/jdk25/bin/java -jar xs-app-user/target/xs-app-user-*-boot.jar \
  --server.port=18081 \
  --xs.adapters.user.mode=remote \
  --xs.adapters.user.base-url=http://127.0.0.1:18080
```

远程调用、租户头传播与本地/远程 Bean 切换见 `docs/guides/HTTP_REMOTE_ADAPTER.md`。选型依据（不引入 gRPC）见 `docs/adr/0003-outbox-and-remote-adapters.md` 与 `docs/guides/PROTOCOL_BENCHMARK.md`。

## 可观测性与控制台 UI

每个请求由 `TraceIdFilter` 分配 `X-Trace-Id`（安全入站值可复用，否则生成 32 位 hex），写入 SLF4J MDC、响应头与 `ApiResponse.traceId`；九个装配的日志行统一带 `trace=...`。两个 HTTP 远程适配器与 outbox relay 也会传播或显式打开同一上下文，跨服务链路可用一个 id 检索。规格见 `docs/spec/observability/trace-propagation.spec.md`，设计见 `docs/adr/0013-observability-and-console-ui.md`。

控制台 UI 由 `xs-app-console` 在 `/` 同源托管（单文件静态页、无前端构建、无新增 Maven 依赖），直接消费运行时 OpenAPI，展示租户 / 审计 / outbox / 配置 / 用户，并并排显示响应头与响应体的 traceId；支持创建租户、执行 relay 投递、重投 `FAILED` 事件与自定义 trace id。启动 `bash scripts/deploy/start.sh console` 后打开 `http://127.0.0.1:18088/`。

### 控制面生产化（ADR 0014）

`xs-app-console` 新增 `application-prod.yml`：`allow-header=false` 强制从 Bearer JWT 建立租户上下文，静态 UI（`/`、`/index.html`、`/favicon.ico`）保持公开，但所有 `/api/v1/*` 一律要求 JWT。`PermissionPointSeeder` 在启动时幂等 seed 7 个全局权限点（真实 PG 上以 `SET LOCAL ROLE xs_console` 写入受 RLS 保护的字典）。`JwtTenantFilter` 的 401 与 `AuthorizationInterceptor` 的 403 手写 JSON 现在都携带 `traceId`，与 `ApiResponse` 对齐；UI 新增 Bearer Token 输入框，填入后 API 自动附带 `Authorization` header。

```bash
XS_AUTH_KEYS='prod-kid=<base64-secret>' XS_AUTH_BOOTSTRAP_KID='prod-kid' \
  .tools/jdk25/bin/java -jar xs-app-console/target/xs-app-console-*-boot.jar \
  --spring.profiles.active=prod --server.port=18088
# 浏览器打开 http://127.0.0.1:18088/，在页面填入登录后取得的 accessToken
```

真实 boot jar 的生产端到端冒烟已验证：权限点 seeding（`inserted=7`）、无 token 401 带 traceId、登录后 403 带 traceId、经 JWT 保护的 authz 端点完成授权后 200 带 traceId。规格见 `docs/spec/authz/production-profile.spec.md`，设计见 `docs/adr/0014-control-plane-production-hardening.md`。

## 架构与 SDD

- 架构总览：`docs/spec/ARCHITECTURE.md`
- 目标与已定口径：`docs/spec/VISION.md`、`docs/adr/0006-five-architecture-calibers.md`
- 交付 / Git 同步状态：`docs/spec/DELIVERY_STATUS.md`（已推送功能清单、历史接通方式与推送通道说明）
- CI 门禁规则：`docs/spec/CI_GATES.md`
- GWT 用例：`docs/spec/user/create-user.spec.md`、`docs/spec/tenant/manage-tenant.spec.md`、`docs/spec/order/create-order.spec.md`、`docs/spec/outbox/manage-outbox.spec.md`、`docs/spec/observability/trace-propagation.spec.md`、`docs/spec/authz/production-profile.spec.md`
- authored OpenAPI：`docs/spec/openapi/`，运行时契约：`docs/api/openapi.{yaml,json}`

## 已知边界

- observability 与控制台 UI 已完成（ADR 0013）：TraceId/MDC 全链路、跨服务传播、relay 显式上下文、九装配日志 pattern、console 静态 UI；16 个新增回归测试。控制面生产化（ADR 0014）另增 3 个生产 profile 集成用例，全套 **56 个测试**通过。当前只做链路关联，不含 Micrometer/OTel 指标与 tracing exporter；UI 无内置登录页（ADR 0014 仅提供 Bearer Token 输入，token 由 auth 域或外部颁发）。控制面生产化（JWT / 权限点 seeding / 401-403 traceId）已完成，见 ADR 0014。
- W04 六路径租户隔离已在真实 **PostgreSQL 17.12** 上实测：V1–V16 全量迁移成功（14 表 / 15 policy），REST、JPQL、native query、JdbcClient、batch job 五条路径验证通过（跨租户读 404、WITH CHECK 拒绝越权写、sentinel 上下文下 relay 跨租户发现并投递 3 行）；cache 路径待 observability 阶段。文档目标版本仍写 PG19，需 PG19 镜像可用后复测；Docker 冒烟（W05）、OWASP 扫描（W03）仍未接入。
- outbox 与服务拆分已完成（ADR 0003 / ADR 0012）：`st_outbox_event`（V15/V16）、`PENDING → PUBLISHED / PENDING / FAILED` 状态机与手动重投、order 写入同事务埋点、`xs-adapter-audit-http`、`xs-app-console`（18088）、`xs-app-order` remote 模式（定时 relay + 远程审计投递）。双进程冒烟与真实 PG 冒烟均通过。
- `xs-app-console` 已支持生产 JWT 模式（ADR 0014）：`application-prod.yml` + `PermissionPointSeeder` 幂等 seed `outbox:read` / `outbox:dispatch` / `outbox:retry` 等 7 个权限点（全局权限字典受 RLS 保护，不能用 Flyway 插入，PG 上以 `SET LOCAL ROLE xs_console` 写入）。`xs-app-order` / `xs-app-authz` 等其他独立装配仍为 dev header 模式，迁移到 JWT 属后续工作。
- auth 域已完成登录/刷新/登出/密钥轮转（ADR 0007），audit/config 已完成（ADR 0008），JWT 验签过滤器已落地（ADR 0009）：`allow-header=false` 时从 JWT 的 `tid` claim 建立 `TenantContext`，伪造 header 无法越权；bootstrap 认证端点仍信任 header（登录时无 token）。生产用 `--spring.profiles.active=prod`。独立装配（app-user/tenant/audit/config）仍为 header 模式，迁移到 JWT 属后续服务拆分工作。
- authorization 授权域已完成（ADR 0010）：完整 RBAC 四表（V11/V12）、`@RequirePermission` 注解 + 拦截器，生产 JWT 模式下标注端点 deny-by-default（无权限 403）；dev header 模式不强制。授权管理端点不进 header 白名单，需 JWT 调用。
- order 首个业务域已完成（ADR 0011）：`st_order` + `st_order_item`（V13/V14）、金额由明细汇总、`CREATED -> PAID/CANCELLED` 状态流转、`@RequirePermission` 标注与审计事件，monolith 与 `xs-app-order`（18087）双装配。独立服务仍为 dev header 模式（不装配 JWT 过滤器与授权拦截器），全链路强制只在 monolith 生产 profile 生效。
- V1–V6 迁移脚本在基线阶段被直接修改过；上线后任何变更必须走新增迁移。

## License

Apache License 2.0（见 `LICENSE`）。
