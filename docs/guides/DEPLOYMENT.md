# 多装配部署指导手册

本手册对应 `docs/spec/VISION.md` 的目标：**同一套 `api-* / module-* / starter-* / app-*` 模块，既能装配成单体，也能拆成独立微服务**。工程当前提供十一种可部署装配，差异只在装配范围与端口；业务代码与接口契约保持一致。

## 1. 前置条件

| 依赖 | 要求 | 说明 |
|---|---|---|
| JDK | 25 LTS | `resolve_java` 依次探测 `.tools/jdk25/bin/java`（扁平解压）、`.tools/jdk25/*/bin/java`（嵌套解压）、`JAVA_HOME`、`PATH`，逐个校验 major=25；JDK 20/21 不会被误用 |
| Maven | 3.9+ | 在 `PATH` 中 |
| curl / python3 | 任意稳定版 | 冒烟脚本解析 JSON 用 |
| 数据库 | 开发态 H2 内存库；生产态 PostgreSQL（真实验证环境 17.12，目标基线 19） | 见第 6 节 |

脚本统一入口 `scripts/deploy/`，均在工程根目录执行：

```bash
cd <repo>/xs-framework
bash scripts/deploy/<script>.sh <参数>
```

`common.sh` 里的 `ALL_MODES` 是十一种装配的唯一清单，`build / start / stop / status / smoke` 全部由它驱动；新增装配只需扩 `mode_config` 的一个 case 与 `ALL_MODES`。该脚本中的 `mode_config` 在 boot jar 缺失时返回 1 而非直接退出，`status` / `stop` 因此能优雅降级。

## 2. 十一种装配

| mode | artifact | 端口 | 装配范围 | 应用名 |
|---|---|---|---|---|
| `monolith` | `xs-app-monolith` | 18080 | 全部控制面 + 业务域（user/tenant/auth/audit/config/authz/order/customer/product/outbox） | `xs-monolith` |
| `user` | `xs-app-user` | 18081 | 仅 user 域 | `xs-user-service` |
| `tenant` | `xs-app-tenant` | 18082 | 仅 tenant 域 | `xs-tenant-service` |
| `auth` | `xs-app-auth` | 18083 | 仅 auth 域 | `xs-auth-service` |
| `audit` | `xs-app-audit` | 18084 | 仅 audit 域 | `xs-audit-service` |
| `config` | `xs-app-config` | 18085 | 仅 config 域 | `xs-config-service` |
| `authz` | `xs-app-authz` | 18086 | 仅 authz 域 | `xs-authz-service` |
| `order` | `xs-app-order` | 18087 | order 域 + 本地 outbox + 远程审计适配器 | `xs-order-service` |
| `console` | `xs-app-console` | 18088 | 控制面全域 + outbox 控制台端点 | `xs-console-service` |
| `customer` | `xs-app-customer` | 18089 | customer 域 + 本地 outbox + 远程审计适配器 | `xs-customer-service` |
| `product` | `xs-app-product` | 18090 | product 域 + 本地 outbox + 远程审计适配器 | `xs-product-service` |

单体聚合全部已落地域；单域服务各自只装配一个垂直切片；`console` 与 `order` / `customer` / `product` 是服务拆分的端点（第 7 节）。customer 独立装配的生产 profile 见 ADR 0019，product 见 ADR 0020。

## 3. 最小命令

```bash
# 一键示例：构建全部十个 boot jar → 启动三个基线装配 → 冒烟 → 停止
bash scripts/deploy/demo.sh

# 示例完成后保留进程在后台
bash scripts/deploy/demo.sh --keep-running

# 查看十一种装配的运行状态
bash scripts/deploy/status.sh
```

`demo.sh` 构建全部装配，但只启动 `monolith / user / tenant` 三个基线装配并逐个冒烟，输出三段 `smoke OK`；`console + order` 的远程拆分链路用独立的双进程冒烟验证（第 7 节）。

控制台 UI 由 `xs-app-console` 在 `/` 同源托管，单独启动即可访问：

```bash
bash scripts/deploy/start.sh console
# 浏览器打开 http://127.0.0.1:18088/
bash scripts/deploy/stop.sh console
```

## 4. 分步命令

### 4.1 构建

```bash
bash scripts/deploy/build.sh all        # 十个 boot jar 一次 reactor 构建
bash scripts/deploy/build.sh monolith   # 只构建单体（-am 会带上依赖模块）
bash scripts/deploy/build.sh order      # 只构建订单服务
```

产物为 `xs-app-<mode>/target/xs-app-<mode>-<version>-boot.jar`，是 Spring Boot repackage 后的可执行包。`build.sh` 把 `<mode>` 映射为 `xs-app-<mode>`，因此新增装配无需改构建脚本。

### 4.2 启动与停止

```bash
bash scripts/deploy/start.sh monolith                 # 18080
bash scripts/deploy/start.sh order                    # 18087
bash scripts/deploy/start.sh monolith --profile pg    # 切 PG profile
bash scripts/deploy/stop.sh order
bash scripts/deploy/stop.sh all                      # 清理全部十一种装配
```

- PID 写在 `.tools/deploy/<mode>.pid`，日志在 `.tools/deploy/<mode>.log`。
- `start.sh` 等待 `/v3/api-docs` 就绪（最多 60 秒）才返回，避免"启动即调用"的竞态。
- 端口可用环境变量覆盖：`MONOLITH_PORT` / `USER_PORT` / `TENANT_PORT` / `AUTH_PORT` / `AUDIT_PORT` / `CONFIG_PORT` / `AUTHZ_PORT` / `ORDER_PORT` / `CONSOLE_PORT` / `CUSTOMER_PORT` / `PRODUCT_PORT`。
- 租户感知缓存（ADR 0017）：`XS_CACHE_ENABLED=true` 开启 monolith 的 Caffeine 缓存（默认关闭）。开启后所有 `@Cacheable` 由 `TenantAwareKeyGenerator` 按 `tenantId` 隔离，无租户上下文调用抛 `TENANT_REQUIRED`；后台任务（如 relay discovery）不要使用 `@Cacheable`。
- `start.sh` 的第二个参数只识别 `--profile pg`；要传任意 Spring 参数（如 remote 模式开关），直接运行 boot jar（第 7 节）。

### 4.3 冒烟验证

```bash
bash scripts/deploy/smoke.sh monolith
bash scripts/deploy/smoke.sh user
bash scripts/deploy/smoke.sh tenant
bash scripts/deploy/smoke.sh all   # 要求十一种装配全部在跑，一般仅全量联调用
```

所有装配先验证 `GET /v3/api-docs` 返回 200；`monolith / user / tenant` 另有域端点探针：

- **user 域**：`POST /api/v1/users` 带 `X-Tenant-Id: tenant-1` 创建成功；`GET /api/v1/users/{userId}` 取回同一条；不带租户头创建返回 400（`TENANT_REQUIRED`）。
- **tenant 域**：`POST /api/v1/tenants` 无需租户头创建成功；`GET` 单条与列表可查；`PATCH .../status` 改为 `SUSPENDED` 生效。

其余装配当前只做 OpenAPI 守卫（域探针需要 JWT 与权限点 seeding）。**同一域在不同装配下的接口、状态码、响应结构完全一致**——这是"同包可拆"最直接的证据。

## 5. 安全模式

开发态默认 `xs.tenant.allow-header=true`，用 `X-Tenant-Id` 头模拟租户，**不可用于生产**。生产态用 `--spring.profiles.active=prod` 且 `xs.tenant.allow-header=false`，由 `JwtTenantFilter` 验签 JWT 并从 `tid` claim 建立 `TenantContext`，伪造 header 无法越权；bootstrap 认证端点（登录/刷新/登出/凭证/密钥）仍信任 header，因为此时还没有 token。带 `@RequirePermission` 的端点在 JWT 模式下 deny-by-default（无权限 403），dev header 模式不强制。

### 5.1 控制面生产 profile（`xs-app-console`，ADR 0014）

`xs-app-console` 提供 `application-prod.yml`：`allow-header=false` 强制从 Bearer JWT 建立租户上下文，静态 UI（`/`、`/index.html`、`/favicon.ico`）保持公开，但所有 `/api/v1/*` 一律要求 JWT；`xs.authz.seed-permissions` 默认开启，`PermissionPointSeeder` 在启动时幂等 seed 7 个全局权限点（真实 PG 上以 `SET LOCAL ROLE xs_console` 写入受 RLS 保护的字典）。prod profile **不**设置 `rls-enabled`，PG 的 RLS 包装由 `application-pg.yml` 负责，两者需同时激活——否则 H2 会被 `TenantRlsDataSource` 包装并在 `set_config` 上失败。

```bash
# start.sh 只识别 --profile pg；prod 需直接把 profile 传给 boot jar
export XS_AUTH_KEYS='prod-kid=<base64-secret>'
export XS_AUTH_BOOTSTRAP_KID='prod-kid'
.tools/jdk25/bin/java -jar xs-app-console/target/xs-app-console-*-boot.jar \
  --spring.profiles.active=prod --server.port=18088
# 浏览器打开 http://127.0.0.1:18088/，在页面 Bearer Token 输入框填入登录后取得的 accessToken
```

UI 新增 Bearer Token 输入框，填入后 API 自动附带 `Authorization` header。401（`JwtTenantFilter`）与 403（`AuthorizationInterceptor`）手写 JSON 均带 `traceId`，与 `ApiResponse` 对齐。真实 boot jar 端到端冒烟已验证：权限点 seeding（`inserted=7`）→ 静态页 200 且带 `X-Trace-Id` → 无 token 401 带 traceId → 登录取 JWT → 无权限 403 带 traceId → 经 JWT 保护的 authz 端点完成 role/permission/user 绑定 → 200 带 traceId。规格见 `docs/spec/authz/production-profile.spec.md`，设计见 `docs/adr/0014-control-plane-production-hardening.md`。

十一种装配现均提供生产 JWT profile；其余独立装配（`authz` / `user` / `tenant` / `audit` / `config` / `auth` / `customer` / `product`）的生产化见 5.1.2 节与 ADR 0016 / 0019 / 0020。详见 `docs/adr/0009-jwt-verification-filter.md`、`docs/adr/0010-authorization-rbac.md`、`docs/adr/0014-control-plane-production-hardening.md`、`docs/adr/0015-business-service-jwt-and-m2m-identity.md` 与 `docs/adr/0016-standalone-services-production-identity.md`。

### 5.1.1 业务服务生产 profile（`xs-app-order`，ADR 0015）

`xs-app-order` 的 `application-prod.yml` 设 `allow-header=false`、`xs.auth.signing-keys=${XS_AUTH_KEYS:}`、`xs.auth.service-subject=svc:order` 与 60 秒服务令牌 TTL；**不**设 `rls-enabled`（由 `application-pg.yml` 负责，PG 上需同时激活 `prod,pg`），**不**写 `xs.authz.enforcement`（claims 模式固定在装配类里，避免同一 classpath 上覆盖控制面的 `local` 默认值）。

由于 order 不拥有 authz 表，生产装配走 `OrderProductionSecurityConfiguration` 的「精确安全 bean 集」：只注册 `JwtSigner` / `SigningKeyProvider` / `JwtTenantFilter` / `ServiceTokenIssuer` / claims 模式 `AuthorizationInterceptor`，不整包扫描 `com.xsframework.module.auth` 与 `com.xsframework.module.authz`，避免把控制面实体、Repository 与 Controller 带进业务服务。权限判定读 JWT 里 HS256 签名的 `perms` 快照，零跨库；权限变更需重新登录或刷新才生效。`local` 模式仍供拥有授权库的装配使用，缺 `AuthzPort` 时直接 fail-fast 而非静默放行。

```bash
# 两侧必须共用同一套 HS256 密钥（相同 kid 与 secret）
export XS_AUTH_KEYS='prod-kid=<base64-secret>'
export XS_AUTH_BOOTSTRAP_KID='prod-kid'
.tools/jdk25/bin/java -jar xs-app-console/target/xs-app-console-*-boot.jar \
  --spring.profiles.active=prod --server.port=18088
XS_CONSOLE_URL=http://127.0.0.1:18088 \
  .tools/jdk25/bin/java -jar xs-app-order/target/xs-app-order-*-boot.jar \
  --spring.profiles.active=prod --server.port=18087
# 真实 PostgreSQL 部署时把 --spring.profiles.active 改成 prod,pg
```

生产模式下两个远程适配器会为 order → console 的审计写入自动附加短 TTL、空 `perms`、`sub=svc:order` 的 M2M 服务令牌，用于通过 console 的 `JwtTenantFilter`；dev header 模式不注入任何 `Authorization` 头。真实双进程 boot jar 冒烟（`ORDER_PROD_SMOKE_OK`）已验证：无 token 401 带 traceId → 无权限 403 带 traceId → 授权后同一 token 仍 403 → 重新登录取新快照 → 200 带 traceId → 远程 `ORDER_CREATED` 审计与 `OUTBOX_RELAY` 异步事件均经 M2M 令牌落到 console。规格见 `docs/spec/authz/business-service-jwt.spec.md`，设计见 `docs/adr/0015-business-service-jwt-and-m2m-identity.md`。

### 5.1.2 其余独立装配生产 profile（`auth` / `authz` / `user` / `tenant` / `audit` / `config`，ADR 0016）

十个装配现均可 `--spring.profiles.active=prod` 启动，均设 `allow-header=false` 与 `xs.auth.signing-keys=${XS_AUTH_KEYS:}`，均**不**设 `rls-enabled`（PG 上用 `prod,pg` 同时激活）。按数据归属分三类：

| 装配 | 端口 | 鉴权策略 | 装配要点 |
|---|---|---|---|
| `auth` | 18083 | 签发源；bootstrap 端点信任 header | 整包扫描 auth module，prod 自动激活验签链；login/refresh/keys 等无需 token |
| `authz` | 18086 | `local` 实时判定（持有 RBAC 表） | 仅显式装配三件套；`AuthorizationInterceptor` 由 module.authz 扫描、走默认 local |
| `user` | 18081 | `claims` 快照判定（无 authz 库） | 最小安全装配 + ServiceTokenIssuer；`user:create` 读 JWT `perms` |
| `tenant` / `audit` / `config` | 18082 / 18084 / 18085 | 仅验签 + tenant 注入 | 无 `@RequirePermission`，不注册 RBAC 拦截器 |

除 `auth` 外，五个装配各有一个 `*ProductionSecurityConfiguration`（`allow-header=false` 门控），只注册 `JwtSigner` / `SigningKeyProvider` / `JwtTenantFilter`，**绝不整包扫描** `com.xsframework.module.auth`（避免带入 auth 的 Repository / Controller）。dev header 模式下这些 bean 全部不注册，行为不变。

console UI 新增内置登录页：填写用户名 / 密码 / 租户后 POST `/api/v1/auth/login`（bootstrap 端点，仅带 `X-Tenant-Id`），把 token 存入 `localStorage` 并自动回填 Bearer Token，刷新后恢复；可随时清除并恢复手动输入。控制面签发带 `perms` 快照的 JWT，因此 UI 可访问受权限保护的 API。

启动示例（各装配共用同一套 `XS_AUTH_KEYS`）：

```bash
export XS_AUTH_KEYS='prod-kid=<base64-secret>'
export XS_AUTH_BOOTSTRAP_KID='prod-kid'
.tools/jdk25/bin/java -jar xs-app-auth/target/xs-app-auth-*-boot.jar \
  --spring.profiles.active=prod --server.port=18083
.tools/jdk25/bin/java -jar xs-app-user/target/xs-app-user-*-boot.jar \
  --spring.profiles.active=prod --server.port=18081
# 其余装配同理；真实 PostgreSQL 上改用 prod,pg
```

真实 boot jar 冒烟已验证：`AUTH_PROD_SMOKE_OK`（bootstrap login 签发可验证 JWT、非 bootstrap 路径 401）、五服务「无 token 401 / 合法 JWT 200」、`USER_CLAIMS_SMOKE_OK`（console+user 双进程 claims 链：403 → 授权后旧 token 仍 403 → 重新登录 200）、UI 登录面板与 console `PROD_SMOKE_OK`。规格见 `docs/spec/authz/standalone-services-production.spec.md`，设计见 `docs/adr/0016-standalone-services-production-identity.md`。

### 5.2 链路关联（TraceId，ADR 0013）

每个请求由 `TraceIdFilter` 分配 `X-Trace-Id`：安全入站值（限 `[A-Za-z0-9_-]{1,64}`）复用，否则生成 32 位 hex；同时写入 SLF4J MDC、响应头与 `ApiResponse.traceId`，请求结束即清理。十个装配的日志行统一带 `trace=...`：

```bash
curl -i -H 'X-Tenant-Id: tenant-1' -H 'X-Trace-Id: my-trace-001' \
  http://127.0.0.1:18080/api/v1/tenants
```

两个 HTTP 远程适配器会一并传播 `X-Trace-Id`；`OutboxRelay` 的定时任务在无请求上下文时显式打开自己的 trace 上下文。因此一次拆分部署调用可用同一个 id 在 order 与 console 两侧检索日志，控制台 UI 的状态栏也会并排显示响应头与响应体的 traceId。当前只做链路关联，不含 Micrometer / OTel 指标与 tracing exporter。

## 6. 配置与数据库

### 6.1 开发态（默认）

十个 app 的 `application.yml` 使用 H2 内存库，`ddl-auto: validate`，Flyway 只跑 `classpath:db/migration/common`。`tenant` 域是控制面全局数据，其接口不需要也不校验租户头。

### 6.2 生产态（PostgreSQL RLS）

```bash
export DB_URL='jdbc:postgresql://<host>:5432/<db>'
export DB_USER='xs_app'
# DB_PASSWORD 由密钥管理注入，勿写入脚本或命令行历史
: "${DB_PASSWORD:?set DB_PASSWORD from your secret manager first}"
bash scripts/deploy/start.sh monolith --profile pg
```

`application-pg.yml` 的关键差异：

- datasource 走环境变量，应用角色不拥有表、无 `BYPASSRLS`；
- Flyway locations 增加 `classpath:db/migration/pg`：V1–V16 共 15 条 RLS policy；
- `xs.tenant.rls-enabled=true`：取连接时执行 `set_config('app.tenant_id', ?, false)`；
- `xs.tenant.allow-header=false`：不再信任客户端传来的租户头。

`st_tenant` 等控制面全局表不受租户 RLS 限制（ADR 0006）；`xs_console` 角色用于全局表访问与 relay 的 sentinel 跨租户发现，部署时需把该角色授予管理台登录角色。

**真实 PG 验证结果**：PostgreSQL 17.12 上 V1–V16 全量迁移成功（14 张表 / 15 条 policy），REST、JPQL、native query、JdbcClient、batch job 五条路径验证通过——跨租户读 404、`WITH CHECK` 拒绝越权写、sentinel 上下文下 relay 跨租户发现并投递 3 行；**cache 路径由 `xs-starter-cache` 的 `TenantAwareKeyGenerator` 实现并经 6 个自动化用例 + monolith boot jar 冒烟验证（ADR 0017）**。五条 DB 路径现已由 `TenantRlsIsolationTest`（Testcontainers PG17-alpine + 普通角色 RLS 断言）固化为 5 个自动化用例并纳入 `mvn clean verify`（ADR 0018），至此六路径均有自动化用例。实现期修复了 Flyway 12 数据库支持模块拆分导致的真实 PG 迁移失败——所有装配（现为 11 个）均已带 `flyway-database-postgresql`。文档目标版本仍写 PG19，待 PG19 镜像可用后对六路径复测才转阻断。详见 `docs/spec/CI_GATES.md` W04。

### 6.3 容器镜像

十一个 app 各带 Dockerfile，基于 `eclipse-temurin:25-jre`，镜像内端口与裸机一致：

```bash
cd xs-app-monolith && docker build -t xs/monolith:0.1.0 .
cd ../xs-app-order  && docker build -t xs/order-service:0.1.0 .
cd ../xs-app-console && docker build -t xs/console-service:0.1.0 .
```

Docker 镜像构建与 compose 编排（W05）尚未接入 CI。

## 7. 远程适配器与服务拆分

### 7.1 UserPort 远程模式

`xs-app-user` 可切换为 HTTP 远程模式：本进程不再写库，而是把 `UserPort` 调用通过 HTTP 委托给上游服务，租户头由 `TenantHeaderInterceptor` 透传。

```bash
# 上游：单体（含本地 UserPort）
bash scripts/deploy/start.sh monolith

# 下游：用户服务切到 remote，直接给 boot jar 传参
.tools/jdk25/bin/java -jar xs-app-user/target/xs-app-user-*-boot.jar \
  --server.port=18081 \
  --xs.adapters.user.mode=remote \
  --xs.adapters.user.base-url=http://127.0.0.1:18080

# 调用下游，数据落在上游；租户头被透传
curl -X POST http://127.0.0.1:18081/api/v1/users \
  -H 'Content-Type: application/json' -H 'X-Tenant-Id: tenant-remote' \
  -d '{"username":"adapter-user","displayName":"Adapter"}'
```

详见 `docs/guides/HTTP_REMOTE_ADAPTER.md` 与 `docs/adr/0003-outbox-and-remote-adapters.md`。默认 `mode=local` 时使用本地 `UserService`，两者互斥。

### 7.2 console + order 拆分链路（ADR 0012）

```
xs-app-console (18088)                xs-app-order (18087)
  控制面全域 + outbox 控制台端点   <---    order 域 + 本地 outbox + 定时 relay
  AuditController / audit 表            AuditPort = xs-adapter-audit-http (HTTP)
                                        OutboxDeliveryPort = remote-audit
```

`xs-app-order` 不装配 `xs-module-audit`，`AuditPort` 由 `xs-adapter-audit-http` 接管（`xs.adapters.audit.mode=remote`，`base-url` 默认 `http://127.0.0.1:18088`，可用 `XS_CONSOLE_URL` 覆盖）。订单写入时在同事务向 `st_outbox_event` 埋一条 `PENDING` 事件；`OutboxRelayScheduler` 每 3 秒驱动一次 `OutboxRelay`，状态机为 `PENDING → PUBLISHED`（失败退避重试，超过 `max-delivery-attempts` 转 `FAILED`，`FAILED` 可手动重投）。relay 每次显式打开租户上下文，不依赖 ThreadLocal 继承。

关键配置（`xs-app-order/src/main/resources/application.yml`）：

| 配置 | 默认 | 含义 |
|---|---|---|
| `xs.adapters.audit.mode` | `remote` | 切到 HTTP 远程 AuditPort |
| `xs.adapters.audit.base-url` | `${XS_CONSOLE_URL:http://127.0.0.1:18088}` | console 地址 |
| `xs.outbox.delivery-mode` | `remote-audit` | relay 成功后经 HTTP 落 console 审计 |
| `xs.outbox.relay-enabled` / `relay-interval-ms` | `true` / `3000` | 定时 relay 开关与周期 |
| `xs.outbox.max-delivery-attempts` / `retry-backoff-seconds` / `dispatch-batch-size` | `3` / `30` / `50` | 状态机退避与批量参数（`OutboxProperties`） |

双进程冒烟已验证：业务服务创建订单 → 审计经 HTTP 落 console → 本地 outbox `PENDING` → 自动 relay 转 `PUBLISHED` → 事件再次经 HTTP 落 console。

该拆分链路现在同时具备 dev header 与生产 JWT 两种运行方式：dev 模式见上；生产模式下 console 与 order 都激活 `prod`（真实 PostgreSQL 上再加 `pg`），两侧共用 `XS_AUTH_KEYS`，order 用 claims 模式判定权限、用 M2M 服务令牌完成远程写入，详见 5.1 / 5.1.1 节与 ADR 0014 / ADR 0015。`ORDER_PROD_SMOKE_OK` 已覆盖生产链路的 401 / 403 / 快照语义 / 200 与远程审计 + relay 投递。

## 8. 从单体切换到微服务

1. 确认新域已按 `MODULE_CATALOG.md` 建立 `api-*` / `module-*`，并在 `xs-dependencies` 与根 `pom.xml` 登记。
2. 新增 `xs-app-<domain>`：`@EntityScan` / `@EnableJpaRepositories` 收窄到本域，依赖本域模块，其他域调用改为实现 `api-*` 端口的远程适配器。
3. 扩 `scripts/deploy/common.sh` 的 `ALL_MODES` 与 `mode_config`（artifact 自动按 `xs-app-<mode>` 推导）。
4. `bash scripts/deploy/build.sh all` 重新构建；逐个 `start.sh <mode>` 启动，`status.sh` 确认端口无冲突。
5. 按需扩展 `smoke.sh` 的域探针；保持 `bash scripts/ci/verify.sh` 全绿（G05/G06/G07 会检查 OpenAPI 与运行时契约一致）。
6. 新增装配若引入新端点，必须同步 authored spec 与 `docs/api/openapi.{yaml,json}`，并重生成 G03 依赖基线。

## 9. 常见问题

| 现象 | 原因与处理 |
|---|---|
| `JDK 25 required, found major=20` | 脚本优先回退到 `.tools/jdk25`；若仍报错，说明便携 JDK 缺失或损坏，或目录结构与探测 glob 不匹配 |
| `boot jar not found` | 先执行 `build.sh <mode>`；或 `mvn -pl xs-app-<mode> -am clean package` |
| 端口被占用 | 用 `<MODE>_PORT` 环境变量覆盖（如 `ORDER_PORT=28087`），或 `stop.sh all` 清理旧进程 |
| `missing tenant returned 200` | `allow-header` 配置被改；检查 `application.yml`，生产态必须为 false |
| 启动后 `/v3/api-docs` 一直不通 | 看 `.tools/deploy/<mode>.log`；`start.sh` 在 `APPLICATION FAILED TO START` 时会直接打印日志尾部 |
| 生产态创建用户失败 | PG 未执行 RLS 脚本，或应用角色拥有表 / 带 `BYPASSRLS`；检查 `db/migration/pg/V2__user_rls.sql` |
| 生产态全局表查询为空 | 管理台登录角色没有被授予 `xs_console`；见 W04 |
| `smoke.sh all` 报服务未运行 | `all` 要求十个装配全部启动；演示请用 `demo.sh` 或逐个 `smoke.sh <mode>` |
| relay 在 PG 上只投递 1 行 | 旧版 relay 在请求租户上下文里做跨租户发现，被 RLS 收窄；现版本改用 sentinel 上下文，应重新构建后验证 |

## 10. 脚本清单

| 脚本 | 用途 |
|---|---|
| `common.sh` | 公共库：`ALL_MODES`、JDK 探测、jar 定位、端口等待、进程判定（仅被 source） |
| `build.sh` | 构建 boot jar，参数 `<mode>` / `all` |
| `start.sh` | 后台启动，参数 `<mode>` [`--profile pg`] |
| `stop.sh` | 停止，参数 `<mode>` / `all` |
| `smoke.sh` | 冒烟：OpenAPI + 装配内各域端点，参数 `<mode>` / `all` |
| `status.sh` | 查看十一种装配运行状态 |
| `demo.sh` | 一键示例：构建全部 → 启动三个基线 → 冒烟 → 停止，可选 `--keep-running` |
