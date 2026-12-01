# 交付与 Git 同步状态（Delivery Status）

- 最后核对：2026-12-02
- 结论：**本地所有开发成果都只存在于本地 `master`，从未推送到 `origin`。** 远程 `main` 仍停留在 2026-11-26 的基线快照。
- 本文是「哪些功能没推送 / 为什么没推送 / 怎么安全地推」的单一事实来源。功能能力本身见 `VISION.md` 与各 ADR。

## 1. 仓库事实

| 项 | 值 | 来源 |
|---|---|---|
| origin | `https://github.com/QQ2430042/xs-framework.git` | `git remote -v` |
| 远程默认分支 | `main` | GitHub API `default_branch` |
| 远程 `main` HEAD | `410f3538f3883eeca5fc864943eb020556800d5b`（`XX`，2026-11-26T14:58:03Z，关中男人 / 2430042@qq.com） | GitHub API `branches/main` |
| 仓库 `pushed_at` | 2026-11-26T14:58:26Z | GitHub API `repos/...` |
| 远程根目录范围 | 22 项：`.codebuddy`、`.github`、`.gitignore`、`LICENSE`、`README.md`、`docs`、`pom.xml`、`scripts`、`xs-api-{user,tenant}`、`xs-module-{user,tenant}`、`xs-app-{monolith,user,tenant}`、`xs-common-core`、`xs-dependencies`、`xs-starter-{web,data}`、`xs-adapter-user-http`、`xs-tests` | GitHub API `contents/` |
| 本地分支 | `master`；**截至 `dfd6192` 共 9 个 commit**（1 基线导入 + 8 功能），之后的文档提交另计 | `git log` |
| upstream / remote-tracking | **均无**（`@{u}` 不存在、`git branch -r` 为空、无 `refs/remotes/`） | `git branch -vv` / `git status -sb` |
| `git ls-remote origin` | 超时（exit 124，git 协议网络受限）；API 通道可用 | 实测 |

> 远程基线确实存在且是完整代码（user/tenant 两域 + 通用骨架），**不是空仓库**。早期判断「`develop` 只有 README/LICENSE、`main` 才是完整基线」与此一致。

## 2. 远程基线 vs 本地

- 本地首个 commit `e57bd0d`（`chore: import snapshot from GitHub main`，120 files / +6663）是从 `codeload.github.com/.../main` 的 tar.gz 重建的**孤立根提交**：仓库曾 `git init`，**没有继承远程 `410f353` 及其父提交的历史**。
- 因此本地与远程 **没有共同祖先**。这不是「落后 N 个提交」，而是两棵独立的历史树。
- 相对基线的净差异（`git diff --shortstat e57bd0d HEAD`）：**228 files changed, +16751 / −403**；工作树共 314 个 tracked 文件。
- 新增的 19 个顶层模块目录（远程无、本地有）：
  `xs-api-{auth,audit,config,authz,order,outbox}`、`xs-module-{auth,audit,config,authz,order}`、
  `xs-app-{auth,audit,config,authz,order,console}`、`xs-adapter-audit-http`、`xs-starter-outbox`。

## 3. 未推送的功能代码清单（8 个功能域）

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

合计 8 个功能 commit：**308 files changed（含跨 commit 重复文件）、+16652 / −304**（按各 commit shortstat 累加）。

**同批未推送的还有**：基线导入 `e57bd0d`（非功能，内容≈远程 `main`）、以及本文自身的刷新提交（见第 7 节）。

## 4. 为什么一直没推送

1. **GitHub 不再接受账号密码 push**（2021 起），只认 Personal Access Token（classic，`repo` 权限）或 SSH Key。此前用 `2430042@qq.com` + 密码尝试被拒。
2. **该密码曾在会话中明文暴露**，应优先在 GitHub 账户设置中修改；不要再用它做任何自动化。
3. 本地从未配置 upstream，`git ls-remote` 走 git 协议又被网络限制（API 通道可用），因此也无从建立 remote-tracking 分支。
4. 除此之外还存在两个结构性障碍，见第 5 节——**即使现在有了 PAT，直接 `git push` 也会失败**。

## 5. 推送前必须处理的两个结构问题

| 问题 | 影响 | 处理方向（**均未执行，需先确认**） |
|---|---|---|
| 本地是 `git init` 重建的孤立历史，与远程 `410f353` **无共同祖先** | `git push origin master:main` 会因 non-fast-forward 被拒；GitHub PR 也无法跨无共同祖先的历史合并 | A（推荐）：以远程 `main` 为基准重建本地历史——`git fetch origin main`（或 API 下载快照提交）后用 `git merge --allow-unrelated-histories` 或 `git rebase` 接上共同祖先，再正常 push。B：确认远程 `main` 内容可完全丢弃后 `--force-with-lease` 覆盖（**会丢失远程 `410f353` 及其历史**）。 |
| 本地分支 `master` ≠ 远程默认分支 `main` | 直接 `git push` 会在远程新建 `master` 分支，而非更新 `main` | 显式指定 `master:main`，或先把本地分支改名为 `main`（`git branch -m main`）。 |

> 无论选 A 还是 B，推送前建议先 `git bundle create /tmp/xs-framework-backup.bundle --all` 或复制整个工作目录留底。方案 B 属于破坏性操作，必须经明确确认后才可执行。

## 6. 推送后的验证清单

```bash
git remote -v                       # 确认带凭据的 origin
git ls-remote origin refs/heads/main  # 应返回本地 HEAD 的 sha
git log --oneline -1                # 与上面的 sha 一致
bash scripts/ci/verify.sh           # 远程 CI 与本地 8/8 门禁一致
```

并到仓库网页确认 19 个新模块目录、8 个 ADR（0007–0014）、`docs/spec/DELIVERY_STATUS.md` 均已出现。

## 7. 与其他设计文档的关系

- `VISION.md` — 功能能力状态总表（本文只补「交付/同步状态」这一维度）。
- `README.md` — 入口处给出未推送提示与本文链接。
- `CI_GATES.md` — 门禁规则；推送成功与否不改变 G01–G07 / W02 的定义。
- `DEPLOYMENT.md` / 各 ADR — 描述功能本身，不描述 git 同步状态。

本文的刷新提交同样是**本地未推送**提交。第 1 节表格以 `dfd6192` 为界统计「功能代码」（9 个 commit），此后新增的纯文档提交不改变该口径；任何时候都以 `git log --oneline` 与第 3 节清单为准核对实际未推送范围。
