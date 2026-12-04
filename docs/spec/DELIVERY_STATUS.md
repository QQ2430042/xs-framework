# 交付与 Git 同步状态（Delivery Status）

- 最后核对：2026-12-05
- 结论：主线 #17（ADR 0015）、#18（ADR 0016）、#19（ADR 0017）、#20（ADR 0018）及全部文档更新 **均已推送到 `origin/main`**。含 8 个功能域 commit、历史连接 merge `f6c20c5`、远程基线 `410f353` 的完整历史。#18 曾因 PAT 清理短暂本地待推，用户重新提供最小权限 classic PAT（`public_repo`）后，6 个 commit 于 2026-12-03 一次性 fast-forward 推送成功（`unpack ok` / `ok refs/heads/main`，带认证复核 `remote main = 81687fd`）。主线 **#19（ADR 0017，见 2.3 节）与 #20（ADR 0018，见 2.4 节）共 4 个 commit 于 2026-12-04 一次性 fast-forward 推送成功**（`ec526f4..a5b36bf`，GitHub API 复核 `remote main = a5b36bf`）；期间 git 网关多次 502，重试后第 2 次成功。主线 **#21「customer 客户域 + 跨域校验」（ADR 0019，见 2.5 节）与 #22「product 商品域 + 第二个跨域校验接缝」（ADR 0020，见 2.6 节）本地完成、待推送**。当前 sha 一律以 `git rev-parse main` 为准。
- 本文是「交付状态 / 历史如何接通 / 推送通道注意事项」的单一事实来源。功能能力本身见 `VISION.md` 与各 ADR。

## 1. 仓库与同步事实

| 项 | 值 | 来源 |
|---|---|---|
| origin | `https://github.com/QQ2430042/xs-framework.git` | `git remote -v` |
| 默认分支 / 本地分支 | `main` / `main`（已由 `master` 改名对齐） | `git branch -vv` |
| upstream | `origin/main`（已配置） | `git status -sb` |
| 远程 `main` HEAD | 与本地 `main` 一致，当前 sha 以 `git rev-parse main` 为准；本轮同步的历史连接点为 `f6c20c5`，其后另有文档状态刷新与 #17 的功能点提交 | 远程 refs + `git rev-parse main` |
| 推送前远程 HEAD | `410f3538…`（`XX`，2026-11-26，user/tenant 两域基线，22 个根条目） | GitHub API `branches/main` |
| 历史连接点 | merge commit `f6c20c5`，parents = `fe6f1f6`（本地功能链）+ `410f353`（远程基线） | `git log --graph` |
| 推送前备份 | `backup/pre-push-master` → `fe6f1f6` | `git branch` |
| 推送方式 | fast-forward，非 force；服务端返回 `unpack ok` / `ok refs/heads/main` | receive-pack 响应 |

## 2. 已推送的功能代码清单（8 个功能域）

| # | Commit | 日期 | 功能域 / ADR | 主要交付 | 规模 |
|---|---|---|---|---|---|
| 1 | `1a105ca` | 12-01 | auth 认证域（ADR 0007） | `xs-api-auth` / `xs-module-auth` / `xs-app-auth`；PBKDF2、HS256 JWT、refresh rotation + replay 检测、登出吊销（`REQUIRES_NEW`）、`kid` 轮转、Flyway V5/V6 | 44 files / +2344 |
| 2 | `824176b` | 12-01 | audit + config 控制面域（ADR 0008） | `st_audit_event`（append-only, GlobalEntity）、`st_config_item`（租户私有）、4 个 api/module、2 个 app 装配、Flyway V7–V10、写路径审计埋点 | 58 files / +2639 |
| 3 | `4f97677` | 12-01 | JWT 验签过滤器 + 生产租户上下文（ADR 0009） | `JwtTenantFilter`、`allow-header=false` 时从 `tid` claim 建 `TenantContext`、prod profile | 6 files / +331 |
| 4 | `66c1941` | 12-01 | authorization / RBAC（ADR 0010） | 完整 RBAC 四表（V11/V12）、`@RequirePermission` + 拦截器、annotated 端点 deny-by-default | 51 files / +2146 |
| 5 | `b404fa9` | 12-01 | order 首个业务域（ADR 0011） | `st_order` + `st_order_item`（V13/V14）、金额汇总、`CREATED → PAID/CANCELLED`、双装配 | 36 files / +1864 |
| 6 | `1af0f66` | 12-02 | outbox + 远程适配器 + 服务拆分（ADR 0012） | `xs-starter-outbox` / `xs-api-outbox` / `xs-adapter-audit-http` / `xs-app-console`、V15/V16 + sentinel RLS policy、状态机与 relay、`xs-app-order` remote 模式、九装配部署脚本、真实 PG17.12 六路径验证 | 70 files / +5790 / −215 |
| 7 | `81631e5` | 12-02 | observability + 控制台 UI（ADR 0013） | `TraceContext` / `TraceIdFilter` / MDC / `ApiResponse.traceId` / 跨服务传播 / relay 显式上下文 / 九装配日志 pattern / 同源静态 UI | 29 files / +1111 / −24 |
| 8 | `dfd6192` | 12-02 | 控制面生产化（ADR 0014） | console `application-prod.yml`、`PermissionPointSeeder`（7 权限点幂等 seed）、401/403 JSON 补 `traceId`、静态 UI JWT 白名单 + Bearer Token 输入 | 14 files / +427 / −17 |

合计 8 个功能 commit：**308 files changed（含跨 commit 重复文件）、+16652 / −304**（按各 commit shortstat 累加）。相对基线的净差异为 **228 files / +16751 / −403**，工作树 314 个 tracked 文件、19 个新增顶层模块目录（`xs-api-{auth,audit,config,authz,order,outbox}`、`xs-module-*`、`xs-app-*`、`xs-adapter-audit-http`、`xs-starter-outbox`）。

**#17 增量**：另有 4 个按功能点推送的提交（见 2.1 节），不计入上述 8 个功能域的历史统计。

**同时在线的还有**：基线导入 `e57bd0d`、交付状态初版文档提交 `fe6f1f6`、历史连接 merge `f6c20c5`、以及本次状态刷新提交。上述 8 个功能 commit 的 sha 在推送后**完全不变**——接通历史采用 `-s ours` merge 而非 rebase，没有改写任何提交。

### 2.1 主线 #17：按功能点分批推送（ADR 0015）

用户在本轮确立纪律「有完成的功能点就推送 git」，因此主线 #17 不再攒到最后一次性推送，而是每完成一个 FP 立即提交并推送，且每次都以带认证 git refs 复核远程 `main`。

| 功能点 | Commit | 内容 | 验证 |
|---|---|---|---|
| FP1 | `f077fb0` | JWT 自包含权限快照（`perms` claim）、`local` / `claims` 双判定模式、`GrantedPermissionsPort` 纯 Java 端口 | 4 个快照单测 + 1 个 claims 集成用例，全量 61 tests |
| FP2 | `dc1caaf` | M2M 服务令牌（`ServiceTokenSupplier` / `ServiceTokenIssuer`）+ 两个远程适配器生产模式传播 | 6 个服务令牌传播用例，全量 67 tests |
| FP3 | `ef5dc77` | order 生产化装配（`OrderProductionSecurityConfiguration` + `application-prod.yml`）、可选 `AuthzPort`、双进程 prod 端到端冒烟 | 6 个可选端口单测，全量 73 tests，`ORDER_PROD_SMOKE_OK` |
| FP4 | 本文所在提交（sha 以 `git rev-parse main` 为准） | ADR 0015、GWT 规格、README / VISION / DEPLOYMENT / 本文写回、完整门禁 8/8 | `bash scripts/ci/verify.sh` 全绿 |

上述 sha 在推送后均未改写；FP4 之后如有新提交，当前 HEAD 一律以 `git rev-parse main` 为准（避免文档自指过期）。

### 2.2 主线 #18：九装配生产化 + UI 登录（ADR 0016，已推送）

用户在本轮确认「全部 6 个装配一次到位 + UI 登录纳入本阶段」，并选择「继续做、统一推送」：因 PAT 已清理，FP1–FP6 每完成一个即本地 commit；用户重新提供最小权限 classic PAT 后，6 个 commit 已于 2026-12-03 一次性 fast-forward 推送至 `origin/main`，并用带认证 git refs 复核 `remote main = 81687fd`。

| 功能点 | Commit | 内容 | 验证 |
|---|---|---|---|
| FP1 | `d791d25` | auth 服务 prod profile（签发源 + bootstrap 白名单） | `AUTH_PROD_SMOKE_OK`：bootstrap login 签发 JWT、kid/tid 正确、非 bootstrap 路径 401 |
| FP2 | `654ec1f` | authz 生产化（三件套 + local RBAC） | 五服务 prod 冒烟含 authz：无 token 401 / 合法 JWT 200 |
| FP3 | `ceaaee7` | user 生产化（claims 模式 + ServiceTokenIssuer） | `USER_CLAIMS_SMOKE_OK`：403 → 授权后旧 token 仍 403 → 重新登录 200 |
| FP4 | `b1cd6a6` | tenant/audit/config 轻量生产化 + G03 基线 | 五服务 prod 冒烟全绿 |
| FP5 | `598d641` | console UI 内置登录页 + localStorage 持久化 | UI 测试 4/4（含登录面板断言）+ `PROD_SMOKE_OK` |
| FP6 | 本文所在提交（sha 以 `git rev-parse main` 为准） | ADR 0016、GWT 规格、README / VISION / DEPLOYMENT / 本文写回、完整门禁 8/8 | `bash scripts/ci/verify.sh` 全绿 |

全量测试 74 tests（70 integration + 4 ArchUnit）0 失败；G05/G06/G07 契约门禁不变（#18 未改 Controller / OpenAPI 路径）。推送前远程 `main` 为 `550d526`（#17 FP4），推送后 `550d526 → 81687fd`，`git rev-list --count origin/main..HEAD = 0`，本地与远程一致。随后文档提交 `ec526f4` 将 #18 标记已推送，同样已上线。

### 2.3 主线 #19：租户感知缓存隔离（ADR 0017，已推送）

用户确认下一步做「多租户 cache 隔离」，并锁定设计：Caffeine 进程内缓存 + `TenantAwareKeyGenerator`（key 前缀含 tenantId）+ 无上下文 fail-fast（不用 sentinel）。FP1–FP4 每完成一个即本地 commit，2026-12-04 与 #20 一并统一推送（`fe9fde2` / `ec1de33`）。

| 功能点 | Commit | 内容 | 验证 |
|---|---|---|---|
| FP1 | 本文提交前的 `xs-starter-cache` 提交（sha 以 `git log` 为准） | 新模块（xs-common-core + spring-boot-starter-cache + caffeine）、`TenantAwareKeyGenerator`、`CacheAutoConfiguration`（CachingConfigurer + Caffeine）、root pom / BOM、G03 基线 | 模块编译通过；Caffeine bean 经 `ApplicationContextRunner` 确认 |
| FP2 | 同上批次 | `TenantCacheIsolationTest` 6 用例（同租户命中/跨租户不串值/切回取回/fail-fast）+ integration-tests pom | 6/6 通过 |
| FP3 | 同上批次 | `xs-app-monolith` 装配 cache starter（默认关闭 `XS_CACHE_ENABLED=false`）+ 应用配置 | `CACHE_PROD_SMOKE_OK`：双 profile 启动 + `/api/v1/tenants` 200 |
| FP4 | 本文所在提交 | ADR 0017、GWT 规格、CI_GATES W04 更新、README / VISION / 本文写回、完整门禁 8/8 | `bash scripts/ci/verify.sh` 全绿 |

全量测试 **80 tests**（76 integration + 4 ArchUnit）0 失败；G05/G06/G07 契约门禁不变（#19 未改 Controller / OpenAPI 路径），仍为 `8 specs / 28 paths / 36 operations`。G03 基线新增 `xs-starter-cache` 模块及其 Caffeine / Spring Cache 依赖树。

### 2.4 主线 #20：PG RLS 自动化隔离（ADR 0018，已推送）

用户选择「W04 六路径自动化固化」的「Testcontainers + PG17」方案：cache 路径已由 ADR 0017 的 6 用例覆盖，本阶段把剩下五条 DB 路径从手工 PG 脚本固化为 CI 自动化用例。FP1–FP3 本地提交，2026-12-04 与 #19 一并统一推送（`1098608` / `a5b36bf`）。

| 功能点 | Commit | 内容 | 验证 |
|---|---|---|---|
| FP1 | 本文提交前的 `TenantRlsIsolationTest` 提交（sha 以 `git log` 为准） | Testcontainers PG17-alpine + 双角色纪律（owner 跑 Flyway、普通角色跑 RLS 断言）+ 5 用例（迁移基线 / JdbcClient / native / WITH CHECK / batch sentinel）+ `testcontainers.properties` | 5/5 通过；无 Docker 环境 `disabledWithoutDocker=true` 自动跳过 |
| FP2 | 同上批次 | 9 个装配补 `flyway-database-postgresql`（Flyway 12 模块拆分的真实生产修复，G03 基线同步更新） | 真实 PG 迁移不再 `Unsupported Database: PostgreSQL 17.12` |
| FP3 | 本文所在提交 | ADR 0018、GWT 规格 `docs/spec/cache/pg-rls-isolation.spec.md`、CI_GATES / VISION / 本文写回、完整门禁 | `bash scripts/ci/verify.sh` 8/8 全绿，85 tests 0 失败 |

全量测试 **85 tests**（80 原有 + 5 新增；81 integration + 4 ArchUnit）0 失败；G05/G06/G07 契约门禁不变（#20 未改 Controller / OpenAPI 路径），仍为 `8 specs / 28 paths / 36 operations`。G03 基线新增 Testcontainers 依赖树与各装配的 `flyway-database-postgresql`。W04 仍为观察态：自动化跑在 PG17.12，PG19 复测为转阻断的剩余条件。

### 2.5 主线 #21：customer 客户域 + order 跨域校验（ADR 0019，本地提交待推送）

用户选择「补充业务功能」中的 **customer 客户域**，并锁定两项设计：客户建档即 ACTIVE；order 下单时通过 port 校验客户存在且 ACTIVE。按此前纪律 FP1–FP4 本地提交，待统一推送。

| 功能点 | 内容 | 验证 |
|---|---|---|
| FP1 | `xs-api-customer` / `xs-module-customer` / `xs-app-customer` 三模块（root pom + BOM 注册）；`st_customer` V17 common / V18 pg RLS；Entity/Repository/Service/Controller 六端点；app dev/H2 + pg + prod 三 profile | 三模块 BUILD SUCCESS |
| FP2 | monolith 装配 customer；`PermissionPointSeeder` 加 4 个 customer 权限点；新增 `CUSTOMER_LEVEL_INVALID` / `CUSTOMER_NOT_ACTIVE` 错误码；order 通过 `CustomerPort.requireActiveCustomer` 跨域校验（opt-in 开关 `xs.customer.order-validation-enabled`，默认 true） | 12 个既有 order/outbox 测试显式关开关后全绿 |
| FP3 | `CustomerApiIntegrationTest` 6 用例（生命周期/等级/租户隔离/outbox 事件）+ `OrderCustomerValidationIntegrationTest` 4 用例（ACTIVE 通过/不存在 404/DISABLED 400/租户隔离） | 10/10 通过；修复 `GlobalExceptionHandler` Bean Validation 500→400 |
| FP4 | `docs/spec/openapi/customer-api.yaml` + 运行时契约重生成；GWT `docs/spec/customer/create-customer.spec.md`；ADR 0019；README/VISION/CI_GATES/本文写回；G03 基线 +212 行 | `verify.sh` 8/8 全绿，95 tests 0 失败，G06 `9 specs / 33 paths / 42 operations`，G07 零漂移，W02 clean |

全量测试 **95 tests**（91 integration + 4 ArchUnit）0 失败；G05/G06/G07 契约门禁更新为 `9 specs / 33 paths / 42 operations` 并全绿。W04 仍为观察态（PG19 复测为转阻断剩余条件）；W03（OWASP，用户明确暂缓）、W05（Docker 冒烟）、真实 outbox broker 仍未接入。

### 2.6 主线 #22：product 商品域 + 第二个跨域校验接缝（ADR 0020，本地提交待推送）

用户在 47 项既定任务全部完成后选择「继续开发新业务域」。按 VISION 规划（order / product / billing）自主决断做 **product 商品域**，并让 order 下单时同样校验商品，形成与 customer 对称的第二个跨域接缝（仍只走 `api-*`）。沿用 ADR 0019 的纵切模板，无新增边界问题，故在用户「过程中不需确认」的授权下自主推进，FP1–FP4 本地提交，待统一推送。

| 功能点 | 内容 | 验证 |
|---|---|---|
| FP1 | `xs-api-product` / `xs-module-product` / `xs-app-product` 三模块（root pom + BOM 注册，product 独立装配端口 18090）；`st_product` V19 common / V20 pg RLS；Entity/Repository/Service/Controller 六端点（DRAFT 初始 + on-sale/off-sale/changePrice） | 37 模块 `mvn install -DskipTests` BUILD SUCCESS |
| FP2 | monolith 装配 product；`PermissionPointSeeder` 加 4 个 product 权限点；`ErrorCode` 加 5 个商品错误码；`CreateOrderCommand` / `CreateOrderRequest` 加可选 `orderProductId`；`OrderService` 经 `ProductPort.requireOnSaleProduct` 跨域校验（opt-in 开关 `xs.product.order-validation-enabled`，默认 true，空值跳过兼容既有调用） | 三模块编译通过，order 既有调用因空值跳过不受影响 |
| FP3 | `ProductApiIntegrationTest` 6 用例（DRAFT 初始/上下架守卫/改价/租户隔离/outbox 事件/校验）+ `OrderProductValidationIntegrationTest` 4 用例（ON_SALE 通过/不存在 404/DRAFT 400/租户隔离） | 10/10 通过 |
| FP4 | `docs/spec/openapi/product-api.yaml` + 运行时契约重生成；GWT `docs/spec/product/create-product.spec.md`；ADR 0020；README/VISION/CI_GATES/本文写回；G03 基线；verify.sh 纳入 PRODUCT_SPEC | `verify.sh` 8/8 全绿，105 tests 0 失败，G06 `10 specs / 38 paths / 48 operations`，G07 零漂移，W02 clean |

全量测试 **105 tests**（101 integration + 4 ArchUnit）0 失败；G05/G06/G07 契约门禁更新为 `10 specs / 38 paths / 48 operations` 并全绿。W04 仍为观察态（PG19 复测为转阻断剩余条件）；W03（OWASP，用户明确暂缓）、W05（Docker 冒烟）、真实 outbox broker 仍未接入。

## 3. 历史是如何接通的

- 本地原为 `git init` 从 `codeload.github.com/.../main` 快照重建的**孤立根提交** `e57bd0d`，与远程 `410f353` **无共同祖先**；这不是「落后 N 个提交」，而是两棵独立历史树。
- 树比对：`git diff --name-only e57bd0d origin/main` = **0 个差异文件**（两棵树各 120 文件，完全一致）——远程基线内容已完整包含在本地。
- 直接 `git merge --allow-unrelated-histories` 会产生 **17 个 `add/add` 冲突**（`README.md`、`pom.xml`、各 ADR/spec/脚本）：无共同祖先时 Git 把「本地已演进的文件」与「远程旧基线同名文件」都当作双方新增。
- 采用 **`git merge -s ours --allow-unrelated-histories`**：只把 `410f353` 接为第二 parent，工作树 100% 保留本地内容；`git diff --quiet backup/pre-push-master HEAD` 验证合并前后工作树零变化。
- 结果：不改写任何本地 commit sha、不丢失远程 `410f353` 历史、push 为 fast-forward（**非 force**）。本地分支由 `master` 改名为 `main` 并跟踪 `origin/main`。

## 4. 推送通道说明（本沙箱环境特定，供复现）

- `git fetch` / `git ls-remote` / `git push` 经此代理时**间歇性返回 502**，写端点 `git-receive-pack` 尤其频繁；`api.github.com` 与 `github.com` 的 curl 访问则可用。
- 实际生效的做法：
  - git 客户端加 `-c http.userAgent=curl/8.5.0`（默认 `git/2.x` UA 会被代理挂起；**不要**叠加 `http.version=HTTP/1.1`，会触发 502）。
  - 认证区分：REST API 用 `Authorization: Bearer <PAT>`；**git 端点必须用 Basic** `x-access-token:<PAT>`，否则返回 `401 invalid credentials`。
  - 最终写入：`git pack-objects --stdout --revs` 生成 pack（首轮 245604 字节），curl 以 `Content-Type: application/x-git-receive-pack-request` POST 到 `/git-receive-pack`，服务端返回 `unpack ok` / `ok refs/heads/main`。#17 用可复用脚本固化该流程，带 6 次重试与认证 refs 复核：FP1 第 4 次成功、FP2/FP3 第 1 次成功。
- 以上仅为传输层绕行，**不改变仓库内容**；常规网络下直接 `git push origin main` 即可。
- 本次使用的 PAT 曾在会话中明文出现，且 scope 过大（含 `delete_repo`、`admin:*`），**应尽快 revoke 并改用最小权限 token 或 SSH key**。任何凭据都不应写入 `.git/config` 或提交进仓库（已核查 `.git/config` 无残留）。

## 5. 验证结果

- 远程 refs：早期两次推送复核到 `989fb3f…`；#17 的 FP1/FP2/FP3/FP4 每次推送均再次以带认证 `info/refs` 复核 `refs/heads/main` 与本地 HEAD 一致。当前值一律以 `git rev-parse main` 为准。
- 工作树：`git diff --quiet` 确认推送前后内容零变化。
- 本地 CI：`bash scripts/ci/verify.sh` **8/8 全绿**（74 tests 0 失败、G06 `8 specs / 28 paths / 36 operations`、G07 零漂移、W02 clean）；#17/#18 未改任何 Controller / OpenAPI 路径，契约门禁结果不变。
- 网页可核对：19 个新模块目录、ADR 0007–0015、`docs/spec/DELIVERY_STATUS.md` 均已出现。
- 真实双进程 prod 冒烟：`ORDER_PROD_SMOKE_OK`（console + order 两个 boot jar，401 / 403 / 快照语义 / 200 / 远程审计 / outbox relay M2M 令牌 / traceId 全链路）。

## 6. 与其他设计文档的关系

- `VISION.md` — 功能能力状态总表（本文只补「交付/同步状态」这一维度）。
- `README.md` — 入口处给出同步状态与本文链接。
- `CI_GATES.md` — 门禁规则；推送成功与否不改变 G01–G07 / W02 的定义。
- `DEPLOYMENT.md` / 各 ADR — 描述功能本身，不描述 git 同步状态。

## 7. 状态变更记录

- 2026-12-02 早间：本文初版记录「全部未推送，8 个功能 commit 仅在本地 `master`」，并列出阻塞原因与推送前的历史处理方案。
- 2026-12-02 中午：取得有效 PAT，接通孤立历史、分支改名 `main`、推送成功；本文改为「已推送」。后续以 `git log --oneline` 与 `git status -sb` 为准核对同步状态。
- 2026-12-02 下午：主线 #17 采用「每完成一个功能点即推送」纪律，FP1/FP2/FP3 分别以 `f077fb0` / `dc1caaf` / `ef5dc77` 推送并逐次复核远程 refs；FP4 文档与门禁写回后再次推送（见 2.1 节）。
- 2026-12-02 晚：主线 #18 因 PAT 已清理、沙箱无可用凭据，改按「继续做、统一推送」执行：FP1–FP6 本地提交（见 2.2 节），待用户提供新 token 后一次性推送并复核。
- 2026-12-03 00:05：用户提供新的最小权限 classic PAT（`public_repo`）；6 个 commit 通过 `git-receive-pack` 一次性 fast-forward 推送成功（前两次 try 502、第 3 次 http=200，返回 `unpack ok` / `ok refs/heads/main`），带认证 `info/refs` 复核 `remote main = 81687fd`；`push-main.sh` 自动更新 `origin/main` 与状态文件。
- 2026-12-03 00:13：文档提交 `ec526f4` 标记 #18 已推送，首轮 6 次 try 全 502、等待后重试第 5 次成功，`remote main = ec526f4`；随后按用户「先不推送了，继续干代码」清理全部临时凭据。
- 2026-12-03 00:25：主线 #19（ADR 0017 租户感知缓存隔离）启动，方向与设计经用户锁定（Caffeine + key 前缀 + fail-fast），FP1–FP4 本地完成、待统一推送。
- 2026-12-03 07:30：主线 #20（ADR 0018 PG RLS 自动化隔离）启动，用户在「W04 六路径固化」中选定「Testcontainers + PG17」方案。实现期暴露并修复真实生产缺陷——Flyway 12 拆分数据库支持模块，9 个装配缺 `flyway-database-postgresql` 导致真实 PG 迁移失败；以双角色纪律（superuser 迁移 / 普通角色断言）保证 `FORCE RLS` 断言有效。5 用例全绿，全量 85 tests 0 失败，8/8 门禁通过；本地提交待统一推送。
- 2026-12-04 23:35：用户提供 token，主线 #19（2 commit）+ #20（2 commit）共 4 个本地 commit 一次性 fast-forward 推送成功（`ec526f4..a5b36bf`）；`git ls-remote` 多次 502、GitHub API 复核 `remote main = a5b36bf`；推送走显式带认证 URL（`x-access-token`），未写入 remote 配置、无凭据残留；随后同步 README / VISION / DELIVERY_STATUS 的「已推送」状态。
- 2026-12-05 00:10：排除 W03（OWASP，用户明确不需要，NVD 无 key 首次同步 20-40 分钟），转向补充业务功能。用户选 customer 客户域，锁定「ACTIVE 初始」+「order 下单校验客户」。主线 #21（ADR 0019）FP1–FP4 完成：十种装配、10 个新测试、95 tests 全绿、8/8 门禁、G06 `9 specs / 33 paths / 42 operations`；顺带修复 `GlobalExceptionHandler` 的 Bean Validation 500→400 框架缺陷。用户授权「过程中不需再确认」，本阶段自主决断推进；本地提交待推送。
- 2026-12-05 06:10：47 项既定任务全部完成后，用户选择「继续开发新业务域」。按 VISION 规划自主决断做 product 商品域（第三个业务切片），沿用 ADR 0019 模板并新增 order→product 第二个跨域校验接缝。主线 #22（ADR 0020）FP1–FP4 完成：11 个装配模块、10 个新测试、105 tests 全绿、8/8 门禁、G06 `10 specs / 38 paths / 48 operations`；`CreateOrderCommand` 增可选 `orderProductId`（空值跳过兼容）。本地提交待推送。
