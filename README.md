# xs-framework

基于 Spring Boot 4 / JDK 25 / JPA 的长期维护服务基座，采用 SDD（Spec-Driven Development）方式演进。同一套 `api-* / module-* / starter-* / app-*` 模块即可装配为**单体**，也可拆成**独立微服务**。

> **交付状态（2026-12-05）**：主线 #17（ADR 0015）、#18（ADR 0016）、#19（ADR 0017）、#20（ADR 0018）均已推送至 `origin/main`（`ec526f4..a5b36bf`，2026-12-04，GitHub API 复核 `remote main = a5b36bf`）。主线 **#21「customer 客户域 + order 跨域校验」（ADR 0019）与 #22「product 商品域 + 第二个跨域校验接缝」（ADR 0020，FP1–FP4）本地完成、待推送**。当前 HEAD 一律以 `git rev-parse main` 为准。历史通过 merge commit 与远程基线 `410f353` 接通，未使用 force push、未丢失远程历史。清单、接通方式与推送通道说明见 `docs/spec/DELIVERY_STATUS.md`。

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

- `xs-common-core` — 零框架内核：统一响应、错误码、租户上下文、`TraceContext` 链路标识、`AuthPrincipal` 身份、`ServiceTokenSupplier` M2M 端口、ID 生成
- `xs-api-user` / `xs-api-tenant` / `xs-api-auth` / `xs-api-audit` / `xs-api-config` / `xs-api-authz` / `xs-api-order` / `xs-api-customer` / `xs-api-product` / `xs-api-outbox` — 领域端口与 DTO（纯 Java，无框架注解）
- `xs-starter-web` / `xs-starter-data` / `xs-starter-outbox` / `xs-starter-cache` — Web / 数据 / 事务性 outbox / 租户感知缓存横切（`BaseEntity` 租户私有、`GlobalEntity` 控制面全局、`TraceIdFilter` + MDC、`TenantAwareKeyGenerator` 按 tenantId 隔离缓存键）
- `xs-module-user` / `xs-module-tenant` / `xs-module-auth` / `xs-module-audit` / `xs-module-config` / `xs-module-authz` / `xs-module-order` / `xs-module-customer` / `xs-module-product` — 领域垂直切片：Entity / Repository / Service / Controller + Flyway
- `xs-adapter-user-http` / `xs-adapter-audit-http` — HTTP 声明式远程适配器（`@HttpExchange` + `RestClient`），租户头与链路头透传，生产模式自动附加 M2M 服务令牌
- `xs-app-monolith`（18080）、`xs-app-user`（18081）、`xs-app-tenant`（18082）、`xs-app-auth`（18083）、`xs-app-audit`（18084）、`xs-app-config`（18085）、`xs-app-authz`（18086）、`xs-app-order`（18087）、`xs-app-console`（18088）、`xs-app-customer`（18089）、`xs-app-product`（18090） — 十一种装配；**各装配均提供生产 JWT profile**。console 在 `/` 同源托管静态控制台 UI（含内置登录页，ADR 0016）并提供生产 JWT profile（ADR 0014）；order 采用 claims 模式 RBAC（ADR 0015）；authz 走 local 判定、user 走 claims 判定、tenant/audit/config 仅验签（ADR 0016）
- `xs-tests/xs-arch-tests` / `xs-tests/xs-integration-tests` — ArchUnit 边界门禁 + HTTP 全链路测试

完整职责表：`docs/spec/MODULE_CATALOG.md`（初始基线快照；最新清单见 `docs/spec/VISION.md`）。

## 快速开始

```bash
# 门禁全套（enforcer → 依赖基线 → 编译测试 → OpenAPI lint/覆盖/漂移 → 密钥扫描）
bash scripts/ci/verify.sh

# 一键演示：构建十一种装配 → 启动三个基线服务 → 冒烟 → 停止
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

### 业务面生产化（ADR 0015）

`xs-app-order` 现可在 prod profile 下独立验签并鉴权，无需本地 RBAC 库：

- **JWT 自包含权限**：console 签发的 access token 带 HS256 签名的 `perms` 快照；`xs.authz.enforcement=local`（默认，实时查本地 authz 库）与 `claims`（按 token 快照判定）双模式并存。order 固定 `claims`，权限变更在重新登录 / 刷新后生效。
- **精确安全装配**：`OrderProductionSecurityConfiguration` 只注册 `JwtSigner` / `SigningKeyProvider` / `JwtTenantFilter` / `ServiceTokenIssuer` / claims 模式拦截器；不整包扫描 auth/authz，避免把控制面实体与 Controller 带进业务服务。`AuthorizationInterceptor` 的 `AuthzPort` 改为可选，`claims` 模式零跨库，`local` 模式缺 port 直接 fail-fast。
- **M2M 服务令牌**：生产模式下两个远程适配器自动附加短 TTL（60s）、空 `perms`、`sub=svc:*` 的服务令牌，用于通过 console 的 JWT 验签；dev header 模式不注入。
- **profile 分工**：`application-prod.yml` 只设 `allow-header=false` 与密钥 / 服务主体，不设 `rls-enabled`（由 `application-pg.yml` 负责，PG 上需同时激活 `prod,pg`），也不写 `xs.authz.enforcement`（固定在装配类里，避免污染同一 classpath 上的控制面配置）。

```bash
# 两侧共用同一套 HS256 密钥；生产 PostgreSQL 上需同时激活 prod,pg
export XS_AUTH_KEYS='prod-kid=<base64-secret>'
export XS_AUTH_BOOTSTRAP_KID='prod-kid'
.tools/jdk25/bin/java -jar xs-app-console/target/xs-app-console-*-boot.jar \
  --spring.profiles.active=prod --server.port=18088
XS_CONSOLE_URL=http://127.0.0.1:18088 \
  .tools/jdk25/bin/java -jar xs-app-order/target/xs-app-order-*-boot.jar \
  --spring.profiles.active=prod --server.port=18087
```

真实双进程 boot jar 冒烟已验证 `ORDER_PROD_SMOKE_OK`：无 token 401 带 traceId → 无权限 403 带 traceId → 授权后同一 token 仍 403（快照语义）→ 重新登录拿到新快照 → 200 带 traceId → 远程 `ORDER_CREATED` 审计与 `OUTBOX_RELAY` 异步事件均经 M2M 令牌落到 console。规格见 `docs/spec/authz/business-service-jwt.spec.md`，设计见 `docs/adr/0015-business-service-jwt-and-m2m-identity.md`。

### 全装配生产化 + UI 登录（ADR 0016）

其余独立装配现也支持 prod profile，十一种装配全部具备生产 JWT 能力：

- **auth**（签发源）：整包扫描 auth module，prod 下自动激活验签链；bootstrap 端点（login/refresh/credentials/keys）仍信任 header，其余 `/api/v1/**` 无 token 401。
- **authz**：自身持有 RBAC 表，`AuthorizationInterceptor` 走 `local` 实时判定；仅显式装配三件套（JwtSigner/SigningKeyProvider/JwtTenantFilter）。
- **user**：无本地 authz 库，固定 `claims` 模式判定 `user:create`，与 order 同为最小安全装配。
- **tenant / audit / config**：无 `@RequirePermission` 端点，只需 JWT 验签 + tenant 注入。
- **UI 内置登录**：console 页面新增登录表单，POST `/api/v1/auth/login` 取 token 存入 localStorage 并自动回填 Bearer Token，刷新后恢复；保留手动输入兜底。

五个装配的 `*ProductionSecurityConfiguration` 均以 `allow-header=false` 门控、只注册 DB-free 安全 bean，绝不整包扫描 `module.auth`。真实 boot jar 冒烟已验证：五服务「无 token 401 / 合法 JWT 200」、console+user 双进程 claims 链（403 → 授权后旧 token 仍 403 → 重新登录 200）、UI 登录面板与 console prod 端到端 `PROD_SMOKE_OK`。规格见 `docs/spec/authz/standalone-services-production.spec.md`，设计见 `docs/adr/0016-standalone-services-production-identity.md`。

### 租户感知缓存隔离（ADR 0017）

`xs-starter-cache` 补齐 W04 隔离矩阵的 **cache 路径**——此前唯一未实现的一格。`TenantAwareKeyGenerator` 把 `TenantContext.require()` 拼进缓存键（`tenantId|SimpleKey[...]`），无租户上下文直接抛 `TENANT_REQUIRED`，杜绝无键缓存条目被任意租户读取。缓存默认关闭（`xs.cache.enabled=false`，由 `XS_CACHE_ENABLED` 覆盖），开启时注册有界（10,000 条）/过期（300 s）的 `CaffeineCacheManager`，并通过 `CachingConfigurer` 把租户感知 key generator 设为 Spring Cache 基础设施默认，任何 `@Cacheable` 自动租户隔离、无需逐方法配置。

6 个 `TenantCacheIsolationTest` 用例（经 `ApplicationContextRunner` + 真实 Spring Cache/Caffeine）验证：同租户命中、跨租户同参数不串值、切回原租户取回自身值、缺上下文 fail-fast；monolith 真实 boot jar 双 profile 冒烟 `CACHE_PROD_SMOKE_OK`。规格见 `docs/spec/cache/tenant-cache-isolation.spec.md`，设计见 `docs/adr/0017-tenant-aware-cache-isolation.md`。

### customer 客户域 + 跨域校验（ADR 0019）

第二个真实业务域 `customer`：纯 Java 端口 `xs-api-customer`（`CustomerPort` / `CreateCustomerCommand` / `CustomerView` / `CustomerLevel`）、垂直切片 `xs-module-customer`（`st_customer` V17/V18，租户私有 RLS）、独立装配 `xs-app-customer`（18089，dev/H2 + pg + prod 三 profile）。客户建档即 `ACTIVE`，支持 `activate` / `disable` 双向切换与 `changeLevel`（NORMAL/VIP/SVIP）；4 个权限点（seed）+ 4 类 outbox/审计事件。

**跨域校验**是本域的架构验证价值：`OrderService` 只依赖 `com.xsframework.api.customer.CustomerPort`（从不 import 实现），下单时调用 `requireActiveCustomer` 校验客户存在且 ACTIVE——不存在返回 404、DISABLED 返回 400。通过 `xs.customer.order-validation-enabled`（默认 `true`）开关控制，order-only 装配无 `CustomerPort` bean 时自动跳过，既有测试显式关闭保持向后兼容。顺带修复框架缺陷：`GlobalExceptionHandler` 补 `@Valid` 失败（`MethodArgumentNotValidException` / `ConstraintViolationException`）→ HTTP 400，此前为 500。规格见 `docs/spec/customer/create-customer.spec.md`，设计见 `docs/adr/0019-customer-domain.md`。

### product 商品域 + 第二个跨域校验接缝（ADR 0020）

第三个真实业务域 `product`：纯 Java 端口 `xs-api-product`（`ProductPort` / `CreateProductCommand` / `ProductView` / `ProductStatus`）、垂直切片 `xs-module-product`（`st_product` V19/V20，租户私有 RLS）、独立装配 `xs-app-product`（18090，dev/H2 + pg + prod 三 profile）。商品建档即 `DRAFT`，支持 `on-sale` / `off-sale` 生命周期切换与 `changePrice`；4 个权限点（seed）+ 4 类 outbox/审计事件。

**第二个跨域接缝**：`CreateOrderCommand` 新增可选 `orderProductId`（JSON 契约向后兼容，不改订单表结构）；`OrderService` 只依赖 `com.xsframework.api.product.ProductPort`，当 `orderProductId` 非空时调用 `requireOnSaleProduct` 校验商品存在且 ON_SALE——不存在返回 404、非 ON_SALE 返回 400。通过 `xs.product.order-validation-enabled`（默认 `true`）开关控制，空值跳过以兼容所有未传该字段的既有调用，order-only 装配无 `ProductPort` bean 时亦自动跳过。至此 `api-*` 接缝由第三个独立业务域复用，并在 order 内形成 customer、product 两条跨域校验。规格见 `docs/spec/product/create-product.spec.md`，设计见 `docs/adr/0020-product-domain.md`。

### PG RLS 自动化隔离（ADR 0018）

`TenantRlsIsolationTest` 把 W04 剩余五条 DB 路径从手工脚本固化为 CI 自动化：Testcontainers 启动 PG17-alpine，`@DynamicPropertySource` 覆盖 H2 数据源并启用 `rls-enabled=true`。双角色纪律是关键——应用 DataSource 用 owner（superuser）跑 Flyway V1–V16（建 `xs_console` 角色与 policy），隔离断言走普通角色 `xs_tenant_app` 并经生产 `TenantRlsDataSource` 绑定 `app.tenant_id`（`FORCE RLS` 对 superuser 无效，普通角色断言才有意义）；授权放在 `@BeforeEach`（Flyway 迁移完成后）避免空授权。5 用例覆盖迁移基线、JdbcClient 逐租户可见性、native 跨租户谓词归零、WITH CHECK 拒绝越权写（断言错误源自 RLS）、batch sentinel 跨租户发现不泄漏。无 Docker 时 `disabledWithoutDocker=true` 自动跳过；`testcontainers.properties` 把 ryuk 镜像映射到 daocloud 源规避 docker.io 超时。实现期还修复了真实生产缺陷：Flyway 12 拆分数据库支持模块，9 个装配补齐 `flyway-database-postgresql`，否则真实 PG 迁移报 `Unsupported Database: PostgreSQL 17.12`。规格见 `docs/spec/cache/pg-rls-isolation.spec.md`，设计见 `docs/adr/0018-pg-rls-automated-isolation.md`。

## 架构与 SDD

- 架构总览：`docs/spec/ARCHITECTURE.md`
- 目标与已定口径：`docs/spec/VISION.md`、`docs/adr/0006-five-architecture-calibers.md`
- 交付 / Git 同步状态：`docs/spec/DELIVERY_STATUS.md`（已推送功能清单、历史接通方式与推送通道说明）
- CI 门禁规则：`docs/spec/CI_GATES.md`
- GWT 用例：`docs/spec/user/create-user.spec.md`、`docs/spec/tenant/manage-tenant.spec.md`、`docs/spec/order/create-order.spec.md`、`docs/spec/customer/create-customer.spec.md`、`docs/spec/product/create-product.spec.md`、`docs/spec/outbox/manage-outbox.spec.md`、`docs/spec/observability/trace-propagation.spec.md`、`docs/spec/authz/production-profile.spec.md`、`docs/spec/authz/business-service-jwt.spec.md`、`docs/spec/authz/standalone-services-production.spec.md`、`docs/spec/cache/tenant-cache-isolation.spec.md`、`docs/spec/cache/pg-rls-isolation.spec.md`
- authored OpenAPI：`docs/spec/openapi/`，运行时契约：`docs/api/openapi.{yaml,json}`

## 已知边界

- 全套 **105 个测试**（101 integration + 4 ArchUnit）通过：ADR 0013 的 16 个回归用例、ADR 0014 的 3 个生产 profile 集成用例、ADR 0015 的 4 个权限快照单测 + 1 个 claims 集成用例 + 6 个服务令牌传播用例 + 6 个可选 `AuthzPort` 单测、ADR 0016 的 1 个 UI 登录面板集成用例、ADR 0017 的 6 个缓存隔离用例、ADR 0018 的 5 个 PG RLS 数据路径用例、ADR 0019 的 6 个客户域用例 + 4 个 order↔customer 联动用例、ADR 0020 的 6 个商品域用例 + 4 个 order↔product 联动用例。当前 observability 只做链路关联，不含 Micrometer/OTel 指标与 tracing exporter；UI 已提供内置登录页（ADR 0016），token 由控制面签发并本地持久化。
- W04 六路径租户隔离均已固化为自动化用例：五条 DB 路径由 ADR 0018 的 `TenantRlsIsolationTest` 在 Testcontainers **PostgreSQL 17.12** 上以普通角色实测（迁移基线、JdbcClient、native、WITH CHECK、batch sentinel，纳入 `mvn clean verify`，无 Docker 时自动跳过）；**cache 路径由 ADR 0017 的 `xs-starter-cache` 经 6 个自动化用例验证**（同租户命中、跨租户不串值、fail-fast）。同期修复 Flyway 12 数据库支持模块拆分导致的真实 PG 迁移失败：9 个装配补齐 `flyway-database-postgresql`。文档目标版本仍写 PG19，需 PG19 镜像可用后对六路径复测才转阻断；Docker 冒烟（W05）、OWASP 扫描（W03）仍未接入。
- outbox 与服务拆分已完成（ADR 0003 / ADR 0012）：`st_outbox_event`（V15/V16）、`PENDING → PUBLISHED / PENDING / FAILED` 状态机与手动重投、order 写入同事务埋点、`xs-adapter-audit-http`、`xs-app-console`（18088）、`xs-app-order` remote 模式（定时 relay + 远程审计投递）。双进程冒烟与真实 PG 冒烟均通过，生产模式下远程写入改用 M2M 服务令牌（ADR 0015）。
- 十一种装配现已全部支持生产 JWT 模式：console（ADR 0014）用 `local` 实时判定并 seed 权限点（全局权限字典受 RLS 保护，不能用 Flyway 插入，PG 上以 `SET LOCAL ROLE xs_console` 写入）；order（ADR 0015）与 user（ADR 0016）无本地 authz 库，改用 JWT `perms` 快照的 `claims` 判定，order 另带 M2M 服务令牌；authz（ADR 0016）走 `local` 判定；tenant/audit/config（ADR 0016）仅验签 + tenant 注入；auth（ADR 0016）作为签发源保留 bootstrap header 信任；customer（ADR 0019）与 product（ADR 0020）走 claims 判定 + `svc:<domain>` M2M 服务令牌。
- auth 域已完成登录/刷新/登出/密钥轮转（ADR 0007），audit/config 已完成（ADR 0008），JWT 验签过滤器已落地（ADR 0009）：`allow-header=false` 时从 JWT 的 `tid` claim 建立 `TenantContext`，伪造 header 无法越权；bootstrap 认证端点仍信任 header（登录时无 token）。生产用 `--spring.profiles.active=prod`。
- authorization 授权域已完成（ADR 0010）：完整 RBAC 四表（V11/V12）、`@RequirePermission` 注解 + 拦截器，生产 JWT 模式下标注端点 deny-by-default（无权限 403）；dev header 模式不强制。授权管理端点不进 header 白名单，需 JWT 调用。ADR 0015 起拦截器支持 `local` / `claims` 双模式与可选 `AuthzPort`。
- order 首个业务域已完成（ADR 0011）：`st_order` + `st_order_item`（V13/V14）、金额由明细汇总、`CREATED -> PAID/CANCELLED` 状态流转、`@RequirePermission` 标注与审计事件，monolith 与 `xs-app-order`（18087）双装配。ADR 0015 后 `xs-app-order` 在 prod profile 下装配最小安全 bean 集（`JwtTenantFilter` + claims 模式拦截器 + `ServiceTokenIssuer`），全链路强制不再只限于 monolith。
- V1–V6 迁移脚本在基线阶段被直接修改过；上线后任何变更必须走新增迁移。

## License

Apache License 2.0（见 `LICENSE`）。
