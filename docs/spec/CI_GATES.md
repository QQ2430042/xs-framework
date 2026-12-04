# CI 门禁规则

Version: 1.0.0
状态：accepted
适用仓库：`xs-framework`
唯一执行入口：`bash scripts/ci/verify.sh`
流水线定义：`.github/workflows/ci.yml`

## 1. 总则

1. 规格先于代码：用户用例（`docs/spec/<domain>/*.spec.md`）与接口契约（`docs/spec/openapi/*.yaml`）先改，代码后改。
2. 门禁只认机器可验证事实，不认口头说明；失败即阻断合并。
3. 依赖版本基线来自 `xs-dependencies`；任何第三方版本变化必须同步 `docs/ci/dependency-tree-baseline.txt` 并补 ADR。
4. 不允许通过 `skipTests`、`-Denforcer.skip`、`--no-verify` 绕过 P0 门禁。
5. 本地与 CI 使用同一脚本，避免“本地绿、线上红”。

## 2. 触发时机

| 事件 | 执行内容 |
|---|---|
| Pull Request（任意目标分支） | 全部 P0 门禁 |
| Push 到 `main` | 全部 P0 门禁 |
| `workflow_dispatch` | 全部 P0 门禁 |
| 依赖/流水线变更 | 全部 P0 门禁 + 人工复核 P1 报告 |

并发策略：同一 ref 的新 run 取消旧 run；`permissions: contents: read`。

## 3. P0 强门禁（必须绿）

| ID | 门禁 | 执行命令 | 失败条件 | 规则意图 |
|---|---|---|---|---|
| G01 | JDK 锁定 | Maven `requireJavaVersion [25,26)` | JDK 非 25，或 26+ 特性版 | 基线只跟 LTS，不让特性版污染生产口径 |
| G02 | Maven 与依赖收敛 | `requireMavenVersion [3.9,)` + `dependencyConvergence` | Maven < 3.9；同一 GA 出现多个版本 | 保证可重复构建，避免多版本共存 |
| G03 | 依赖基线与预发布版本 | `scripts/ci/check-dependencies.sh` | 依赖树与基线不一致；第三方出现 `SNAPSHOT/RC/M/alpha/beta` | 版本变更必须可审计；第三方只接 GA |
| G04 | 构建与测试 | `mvn -B -ntp clean verify` | 编译失败、单测失败、ArchUnit 4 条边界规则失败、H2/MockMvc 集成测试失败 | 验证代码、边界与垂直用例同时成立 |
| G05 | OpenAPI lint（全部规格 + 运行时） | Spectral 6.15.0 + `docs/ci/spectral.yaml` | 任一 authored spec 或运行时契约出现 error 级问题 | 所有契约都必须有 operationId、description、tags、4xx 响应 |
| G06 | 规格覆盖一致性 | `scripts/ci/check-openapi-coverage.sh` | 全部 authored spec 的并集与 committed runtime 的 path/method/operationId 不一致 | 规格与运行时契约不漂移；新域必须补 authored spec |
| G07 | 运行时契约漂移 | `scripts/ci/check-openapi-drift.sh` | 打包后的 jar 暴露的 OpenAPI 与 `docs/api/openapi.yaml` 不一致 | 防止改 Controller 不更新契约文件 |

### 3.1 规则细节

- **G01/G02** 写在根 `pom.xml` 的 `maven-enforcer-plugin` 中。`xs-dependencies` 是独立 BOM，不参与 enforcer CLI 调用；其余模块继承根 POM。
- **G03** 基线文件为 `docs/ci/dependency-tree-baseline.txt`。脚本把全部模块的 `dependency:tree` 汇总成 `.tools/dependency-tree/combined.txt`，统一换行后逐行 diff。
- **G04** 已覆盖的 ArchUnit 规则：`api` 纯 Java、`common` 无框架依赖、业务模块互不依赖、app 装配互不依赖。
- **G05** 同时 lint `docs/spec/openapi/*.yaml`（user / tenant / auth / audit / config / authz / order / outbox / customer / product 共 10 份 authored spec）与 `docs/api/openapi.yaml`。当前 error 规则：`operation-description`、`operation-operationId`、`operation-operationId-unique`、`operation-tags`、`operation-4xx-response`。Spectral 6.15 没有内置 4xx 规则，规则集用 `schema` 函数补齐。关闭 `oas3-api-servers`、`info-contact`、`info-license`、`operation-tag-defined`，因为领域规格不承载部署元信息。运行时契约通过 Controller 的 `@Operation(description=...)`、`@ApiResponses`、`@Parameter(description=...)` 与 app 入口的 `@OpenAPIDefinition(info=@Info(...))` 满足规则。
- **G06** 通过正则解析 YAML 的 `paths` 区块，不依赖 PyYAML；调用方式为 `check-openapi-coverage.sh <spec1> [spec2 ...] <runtime>`，最后一个参数是运行时契约，其余全部为 authored spec。脚本先做并集（跨 spec 的路径/操作重复会直接失败），再要求双向路径/方法集合一致、同名操作 `operationId` 相同。
- **G07** 随机可用端口启动 `xs-app-monolith-*-boot.jar`，优先使用 `JAVA_HOME/bin/java` 避免本机多 JDK 误启动，拉取 `/v3/api-docs.yaml`，把 server URL 端口归一化为 `PORT` 后 diff；启动失败会打印应用日志。

## 4. P1 观察项（暂不阻断）

| ID | 项目 | 当前状态 | 升级为 P0 的条件 |
|---|---|---|---|
| W01 | `requireUpperBoundDeps` | 关闭 | Boot 4.2 BOM 有意把 Jackson 3.1.8 / jackson-annotations 2.21 钉在 springdoc 请求版本之下；手工覆盖会违反版本纪律。待五步依赖核查出具结论后再开启 |
| W02 | Secret scan / gitleaks | 已接入观察模式（2026-11-25） | 正则扫描已进 `verify.sh` 但只报告不阻断；仓库接入远端并运行一周零误报后，用 `STRICT_SECRETS=true` 转阻断 |
| W03 | OWASP dependency-check | 未接入 | 建立 NVD 数据源与误报豁免流程后转阻断 |
| W04 | PostgreSQL RLS 六路径隔离测试 | 六条路径全部已固化为自动化：五条 DB 路径由 `TenantRlsIsolationTest` 在 Testcontainers PG17-alpine 上以普通角色实测（2026-12-03，ADR 0018，5 用例：迁移基线 / JdbcClient / native / WITH CHECK / batch sentinel），纳入 `mvn clean verify`；cache 路径由 `xs-starter-cache` 的 6 个自动化用例覆盖（ADR 0017）。无 Docker 环境自动跳过（`disabledWithoutDocker=true`），门禁保持全绿 | 有稳定 PG19 环境、六条路径在 PG19 上复跑后转阻断；当前自动化跑在 PG17.12 |
| W05 | Docker 镜像构建与启动冒烟 | 未接入 | 镜像产物纳入发布流程时转阻断 |
| W06 | 运行时 OpenAPI 也跑 Spectral | 已升级为 G05（2026-11-25） | 已满足：运行时契约补齐 description/4xx/参数描述后纳入强门禁 |

### 4.1 W02 扫描口径

`scripts/ci/check-secrets.sh` 默认观察模式，命中只打印不失败；`STRICT_SECRETS=true` 时命中即失败。当前 pattern：AWS Access Key ID、RSA/EC/OPENSSH/DSA 私钥头、GitHub token、Slack token、JWT 三段式，以及 `password / passwd / secret / api[._-]?key / access[._-]?token / client[._-]?secret` 后接 8 位以上引号值。扫描排除 `.tools`、`target`、`.git`、`node_modules`、`.idea` 与脚本自身；证据落在 `.tools/secret-scan/hits.txt`。

这是正则基线，不替代 gitleaks 的熵检测；转正前仍需引入正式 secret scanning 工具并跑一周零误报。

### 4.2 W04 实测记录（2026-12-02，PostgreSQL 17.12）

环境：`docker.m.daocloud.io/library/postgres:17-alpine`，容器 `xs-pg-verify`，宿主端口 `55432`。官方 `postgres:17-alpine` 拉取曾 TLS 超时，改用 daocloud 镜像源。

| 检查 | 结果 |
|---|---|
| V1–V16 全量迁移（按版本号排序） | `EXIT=0`，14 张表 / 15 条 policy，`st_outbox_event` 2 条 policy |
| DDL 兼容性 | 修复了 V7/V9 的 `CLOB` → `VARCHAR(8192)`（PG17 无 `clob` 类型），实体去掉 `@Lob` |
| REST 路径 | `pg-tenant-a` 创建订单成功；`pg-tenant-b` 读同一订单返回 404 `NOT_FOUND` |
| JPQL / `@TenantId` 路径 | `st_order` 表实际只有 `tenant_id=pg-tenant-a` 一行，跨租户查询不可见 |
| native / JdbcClient 路径 | 普通角色 `xs_tenant_app` 在 `app.tenant_id=tenant-a` / `tenant-b` 下各只看到本租户 1 行 outbox |
| WITH CHECK | `tenant-a` 连接写入 `tenant_id=tenant-b` 被 RLS 拒绝（`new row violates row-level security policy`） |
| batch job 路径 | relay 在 sentinel (`__none__`) 上下文发现全部 3 个待投递租户，`claimedCount=3 / publishedCount=3`；显式 `tenant_id` 谓词仍只返回单租户 |
| cache 路径 | 已实现并验证（2026-12-03，ADR 0017）：`xs-starter-cache` 的 `TenantAwareKeyGenerator` 把 `TenantContext.require()` 拼进 key（`tenantId|SimpleKey[...]`），无租户 fail-fast；6 个 `TenantCacheIsolationTest` 用例经 Spring Cache + Caffeine 验证同租户命中、跨租户不串值、切回原租户取回自身值、缺上下文抛 `TENANT_REQUIRED`；monolith 真实 boot jar 双 profile 冒烟 `CACHE_PROD_SMOKE_OK` |

关键修正：V16 最初写了 `FOR SELECT TO xs_console USING (true)` 的跨租户发现策略，但 #14 的拓扑里 relay 跑在**业务服务**，其 login 不能持有 `xs_console` 角色（该角色连带放开全局租户 / 密钥 / 权限字典表）。改为仅当 `current_setting('app.tenant_id', true) = '__none__'`（即 `TenantIdResolver.SENTINEL`，无请求租户上下文）时生效的只读策略；`OutboxRelay.dispatch` 显式用 `TenantContext.call("__none__", ...)` 包住发现查询。修正前真实 PG 上 `claimedCount=1`（被请求租户收窄），修正后 `claimedCount=3`。

### 4.3 W04 自动化固化（2026-12-03，ADR 0018）

上述手工验证已固化为 CI 自动化用例，覆盖原本缺失的自动化部分：

| 项 | 实现 |
|---|---|
| 测试载体 | `TenantRlsIsolationTest`，`@Testcontainers` + `PostgreSQLContainer(daocloud postgres:17-alpine)`，`@DynamicPropertySource` 覆盖 H2 数据源，`xs.tenant.rls-enabled=true` |
| 角色纪律 | 应用 DataSource 用 owner（superuser）跑 Flyway V1–V16；隔离断言走普通角色 `xs_tenant_app`（`FORCE RLS` 对 superuser 无效），经生产 `TenantRlsDataSource` 绑定 `app.tenant_id` |
| 授权时序 | 普通角色建表后授权放在 `@BeforeEach`（Spring context 先于其加载并完成 Flyway），避免 `@BeforeAll` 时表不存在的空授权 |
| 五条 DB 路径用例 | 迁移基线（≥15 policy / ≥14 表）、JdbcClient 逐租户可见性、native 显式跨租户谓词返回 0、WITH CHECK 拒绝越权写并断言错误源自 RLS、batch sentinel 跨租户发现不泄漏到后续 scoped 读 |
| 生产缺陷修复 | Flyway 12 把数据库支持拆出 `flyway-core`；9 个装配原缺 `flyway-database-postgresql`，真实 PG 启动迁移报 `Unsupported Database: PostgreSQL 17.12`。本次为全部装配补 runtime 依赖（G03 基线同步更新） |
| 环境韧性 | `@Testcontainers(disabledWithoutDocker=true)`：无 Docker 时跳过而非失败；`testcontainers.properties` 把 ryuk 镜像映射到 daocloud 源，规避 docker.io TLS 超时 |
| 覆盖结果 | 全量 **85 tests**（80 原有 + 5 新增）0 失败；G05/G06/G07 不变（`8 specs / 28 paths / 36 operations`）；无 Docker 时 5 用例 skip，门禁仍绿 |

未完成项：W04 文档目标版本仍为 PG19，当前自动化跑在 PG17.12；六路径已全部自动化，待 PG19 镜像可用后复跑即可转阻断。手工脚本记录（4.2 节）保留作为历史佐证。

### 4.4 主线 #21 契约变化（ADR 0019，2026-12-05）

customer 业务域（第二个数据面纵切）纳入门禁，契约口径更新：

| 项 | 变化 |
|---|---|
| G03 基线 | 新增 `xs-api-customer` / `xs-module-customer` / `xs-app-customer` 三个模块依赖树（212 行） |
| G05 | `verify.sh` 的 lint 与 preflight 纳入 `docs/spec/openapi/customer-api.yaml`（6 个 operation） |
| G06 | 从 `8 specs / 28 paths / 36 operations` 增至 `9 specs / 33 paths / 42 operations`（customer 5 paths / 6 operations） |
| G07 | `docs/api/openapi.yaml` 重生成，含 customer 运行时契约；boot jar 抓 `/v3/api-docs.yaml` 比对零漂移 |
| G04 | 全量 **95 tests**（91 integration + 4 ArchUnit）0 失败：新增 `CustomerApiIntegrationTest` 6 用例 + `OrderCustomerValidationIntegrationTest` 4 用例 |

### 4.5 主线 #22 契约变化（ADR 0020，2026-12-05）

product 业务域（第三个数据面纵切）纳入门禁，契约口径更新：

| 项 | 变化 |
|---|---|
| G03 基线 | 新增 `xs-api-product` / `xs-module-product` / `xs-app-product` 三个模块依赖树（从 2439 行增至 2651 行） |
| G05 | `verify.sh` 的 lint 与 preflight 纳入 `docs/spec/openapi/product-api.yaml`（6 个 operation） |
| G06 | 从 `9 specs / 33 paths / 42 operations` 增至 `10 specs / 38 paths / 48 operations`（product 5 paths / 6 operations；`createOrder` operationId 不变，仅 JSON body 增可选 `orderProductId`） |
| G07 | `docs/api/openapi.yaml` / `.json` 重生成，含 product 运行时契约；boot jar 抓 `/v3/api-docs.yaml` 比对零漂移 |
| G04 | 全量 **105 tests**（101 integration + 4 ArchUnit）0 失败：新增 `ProductApiIntegrationTest` 6 用例 + `OrderProductValidationIntegrationTest` 4 用例 |

## 5. 变更流程

### 5.1 普通功能变更

1. 新增或更新 `docs/spec/<domain>/*.spec.md`（Given/When/Then）。
2. 更新 `docs/spec/openapi/<domain>-api.yaml`。
3. 实现代码与测试。
4. 若 Controller 暴露变化，启动应用并重新导出：
   - `docs/api/openapi.yaml`
   - `docs/api/openapi.json`
5. 本地执行 `bash scripts/ci/verify.sh`，全绿后提 PR。

### 5.2 依赖变更

1. 先在 `xs-dependencies/pom.xml` 修改版本，根因写入新 ADR。
2. 本地执行 `UPDATE_DEPENDENCY_BASELINE=true bash scripts/ci/check-dependencies.sh` 更新基线。
3. PR 中必须包含：ADR、`xs-dependencies/pom.xml`、基线文件、`dependency:tree` 关键差异说明。
4. CI 环境禁止更新基线；脚本会主动拒绝。

### 5.3 架构边界变更

1. 先更新 `docs/spec/ARCHITECTURE.md` 与对应 ADR。
2. 再改 ArchUnit 规则或代码。
3. G04 必须全绿；不得以“临时放宽切片规则”合并。

## 6. 豁免规则

- P0 默认不可跳过。确需临时豁免时：PR 带 `gate-waiver` 标签、关联 ADR（写明失效日期，最长 7 天）、由另一名维护者 approve。
- 流水线本身不读取标签自动放行；豁免通过分支保护里的必需检查例外人工执行，并在 ADR 中留痕。
- 到期未关闭的豁免视为架构债，下一迭代第一个 PR 必须清理。

## 7. 本地复现

```bash
export JAVA_HOME=<JDK 25 home>
export PATH="$JAVA_HOME/bin:$PATH"
cd <repo>/xs-framework
bash scripts/ci/verify.sh
```

单条门禁可单独执行：

```bash
mvn -B -ntp -pl '!xs-dependencies' enforcer:enforce@ci-enforcer
bash scripts/ci/check-dependencies.sh
mvn -B -ntp clean verify
npx --yes @stoplight/spectral-cli@6.15.0 lint \
  docs/spec/openapi/user-api.yaml docs/spec/openapi/tenant-api.yaml docs/api/openapi.yaml \
  --ruleset docs/ci/spectral.yaml --fail-severity=error
bash scripts/ci/check-openapi-coverage.sh \
  docs/spec/openapi/user-api.yaml docs/spec/openapi/tenant-api.yaml docs/api/openapi.yaml
bash scripts/ci/check-openapi-drift.sh
bash scripts/ci/check-secrets.sh                  # observation
STRICT_SECRETS=true bash scripts/ci/check-secrets.sh  # blocking
```

## 8. 失败定位

| 现象 | 首要检查 |
|---|---|
| G01 失败 | `JAVA_HOME` 是否指向 JDK 25；不要用 21/26/27 跑 |
| G02 失败 | `mvn -version`；依赖树中同名 GA 是否多版本 |
| G03 失败 | `.tools/dependency-tree/dependency-diff.txt`；是否漏更新基线 |
| G04 失败 | 对应模块 `target/surefire-reports`；ArchUnit 违规信息 |
| G05 失败 | Spectral 输出的 rule id 与 JSON pointer；区分是 authored spec 还是 `docs/api/openapi.yaml` |
| G06 失败 | authored spec 与 `docs/api/openapi.yaml` 的 path/method/operationId 差异 |
| G07 失败 | `.tools/openapi-drift/diff.txt`、`.tools/openapi-drift/app.log` |
