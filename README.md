# xs-framework

基于 Spring Boot 4 / JDK 25 / JPA 的长期维护服务基座，采用 SDD（Spec-Driven Development）方式演进。同一套 `api-* / module-* / starter-* / app-*` 模块即可装配为**单体**，也可拆成**独立微服务**。

## 技术基线

| 项 | 版本 |
|---|---|
| JDK | 25（LTS） |
| Spring Boot | 4.2.0 |
| Spring Framework | 7.1.0 |
| Spring Cloud | 2026.0.0（BOM） |
| Hibernate ORM | 7.4.15.Final |
| PostgreSQL | 19（开发态 H2） |
| Flyway | 12.11.0 |

完整版本清单在 `xs-dependencies/pom.xml`；版本基线决策见 `docs/adr/0001-package-and-version-baseline.md`。

## 模块一览

- `xs-common-core` — 零框架内核：统一响应、错误码、租户上下文、ID 生成
- `xs-api-user` / `xs-api-tenant` / `xs-api-auth` / `xs-api-audit` / `xs-api-config` / `xs-api-authz` / `xs-api-order` — 领域端口与 DTO（纯 Java，无框架注解）
- `xs-starter-web` / `xs-starter-data` — Web / 数据横切（`BaseEntity` 租户私有、`GlobalEntity` 控制面全局）
- `xs-module-user` / `xs-module-tenant` / `xs-module-auth` / `xs-module-audit` / `xs-module-config` / `xs-module-authz` / `xs-module-order` — 领域垂直切片：Entity / Repository / Service / Controller + Flyway
- `xs-adapter-user-http` — HTTP 声明式远程适配器（`@HttpExchange` + `RestClient`），租户头透传
- `xs-app-monolith`（18080）、`xs-app-user`（18081）、`xs-app-tenant`（18082）、`xs-app-auth`（18083）、`xs-app-audit`（18084）、`xs-app-config`（18085）、`xs-app-authz`（18086）、`xs-app-order`（18087） — 八种装配
- `xs-tests/xs-arch-tests` / `xs-tests/xs-integration-tests` — ArchUnit 边界门禁 + HTTP 全链路测试

完整职责表：`docs/spec/MODULE_CATALOG.md`（初始基线快照；最新清单见 `docs/spec/VISION.md`）。

## 快速开始

```bash
# 门禁全套（enforcer → 依赖基线 → 编译测试 → OpenAPI lint/覆盖/漂移 → 密钥扫描）
bash scripts/ci/verify.sh

# 三种装配一键演示：构建 → 启动 → 冒烟 → 停止
bash scripts/deploy/demo.sh

# 手动启动单体并调用
bash scripts/deploy/start.sh monolith
curl -H 'X-Tenant-Id: tenant-1' -H 'Content-Type: application/json' \
  -d '{"username":"zhangsan","displayName":"张三"}' \
  http://127.0.0.1:18080/api/v1/users
bash scripts/deploy/stop.sh monolith
```

JDK 25 由部署脚本自动探测（`.tools/jdk25` → `JAVA_HOME` → `PATH`），无需手动设置。详细部署说明见 `docs/guides/DEPLOYMENT.md`。

## 远程适配器（微服务模式）

```bash
# 18081 以 remote 模式指向 18080，业务代码零改动
bash scripts/deploy/start.sh user -- \
  --xs.adapters.user.mode=remote \
  --xs.adapters.user.base-url=http://127.0.0.1:18080
```

远程调用、租户头传播与本地/远程 Bean 切换见 `docs/guides/HTTP_REMOTE_ADAPTER.md`。选型依据（不引入 gRPC）见 `docs/adr/0003-outbox-and-remote-adapters.md` 与 `docs/guides/PROTOCOL_BENCHMARK.md`。

## 架构与 SDD

- 架构总览：`docs/spec/ARCHITECTURE.md`
- 目标与已定口径：`docs/spec/VISION.md`、`docs/adr/0006-five-architecture-calibers.md`
- CI 门禁规则：`docs/spec/CI_GATES.md`
- GWT 用例：`docs/spec/user/create-user.spec.md`、`docs/spec/tenant/manage-tenant.spec.md`、`docs/spec/order/create-order.spec.md`
- authored OpenAPI：`docs/spec/openapi/`，运行时契约：`docs/api/openapi.{yaml,json}`

## 已知边界

- PG RLS 六路径（W04）、Docker 冒烟（W05）、OWASP 扫描（W03）需要 Docker + PG19 环境，当前未实测。
- auth 域已完成登录/刷新/登出/密钥轮转（ADR 0007），audit/config 已完成（ADR 0008），JWT 验签过滤器已落地（ADR 0009）：`allow-header=false` 时从 JWT 的 `tid` claim 建立 `TenantContext`，伪造 header 无法越权；bootstrap 认证端点仍信任 header（登录时无 token）。生产用 `--spring.profiles.active=prod`。独立装配（app-user/tenant/audit/config）仍为 header 模式，迁移到 JWT 属后续服务拆分工作。
- authorization 授权域已完成（ADR 0010）：完整 RBAC 四表（V11/V12）、`@RequirePermission` 注解 + 拦截器，生产 JWT 模式下标注端点 deny-by-default（无权限 403）；dev header 模式不强制。授权管理端点不进 header 白名单，需 JWT 调用。
- order 首个业务域已完成（ADR 0011）：`st_order` + `st_order_item`（V13/V14）、金额由明细汇总、`CREATED -> PAID/CANCELLED` 状态流转、`@RequirePermission` 标注与审计事件，monolith 与 `xs-app-order`（18087）双装配。独立服务仍为 dev header 模式（不装配 JWT 过滤器与授权拦截器），全链路强制只在 monolith 生产 profile 生效。
- V1–V6 迁移脚本在基线阶段被直接修改过；上线后任何变更必须走新增迁移。

## License

Apache License 2.0（见 `LICENSE`）。
