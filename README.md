# rbac-center ｜ 统一认证与权限服务

[![CI](https://github.com/ypyang-code/rbac-center/actions/workflows/ci.yml/badge.svg)](https://github.com/ypyang-code/rbac-center/actions/workflows/ci.yml)

基于 Spring Boot 3 的 RBAC 权限中心：登录 / 双 Token / 强制下线 / 角色继承 / 注解鉴权 / 权限缓存。

个人项目，目标是能写进简历、能被面试官从接口一路追问到设计取舍。

## 技术栈

| 层次 | 选型 |
|---|---|
| 框架 | Spring Boot 3.2、Spring Security、Spring Validation |
| 数据 | MySQL 8、MyBatis-Plus 3.5、Flyway（版本化迁移） |
| 缓存 | Redis 7（refresh 轮换、jti 黑名单、失败计数、权限缓存） |
| 测试 | JUnit 5（20 个纯单测，不起 Spring 上下文） |
| 文档 | Knife4j / OpenAPI 3（启动后访问 `/doc.html`） |

## 架构

```mermaid
flowchart LR
  C[Client] -->|login / refresh| A[AuthController]
  A --> S[AuthService]
  S -->|BCrypt 校验| U[(MySQL: sys_user)]
  S -->|失败计数| R[(Redis)]
  S --> T[TokenService]
  T -->|access + refresh| C
  C -->|Bearer access| F[JwtAuthenticationFilter]
  F -->|校验签名 / 黑名单| J[JwtService]
  F -->|装载 LoginUser| P[PermissionService]
  P -->|权限缓存| R
  P -->|RBAC1 递归 CTE| U
```

## 运行效果

Knife4j 接口文档（启动后访问 `/doc.html`，可带 Bearer Token 在线调试全部接口）：

![Knife4j 接口文档](docs/images/knife4j-doc.png)

## 核心功能

- [x] 登录：BCrypt 校验、Redis 失败计数、5 次锁 15 分钟、用户不存在与密码错误同提示（防枚举）
- [x] 双 Token：access 30 分钟 / refresh 7 天，payload 仅 `sub/username/ver/type/jti/iat/exp`
- [x] refresh 一次性轮换 + 重放检测：旧 refresh 再次出现，撤销该用户全部 refresh
- [x] 登出：access 的 jti 进黑名单，同时撤销 refresh、移出在线列表
- [x] `GET /api/auth/me`：验证 access 链路
- [x] RBAC1 角色继承（邻接表 + 递归 CTE + 防环；单继承、层级 ≤10）
- [x] `@RequiresPermission` + AOP 统一鉴权
- [x] 权限缓存：Cache-Aside、空值缓存、随机 TTL、`SCAN` 主动失效、缓存不可用降级
- [x] 在线用户 / 强制下线（tokenVersion）
- [x] Knife4j 接口文档：`/doc.html`（OpenAPI 3，支持 Bearer Token 调试）
- [x] 单测 20 个（JWT、权限缓存、角色继承校验、角色树）
- [x] docker-compose 依赖编排（MySQL 3307 / Redis 6380、健康检查、数据卷）

## 快速开始

前置：JDK 17、Maven 3.9、MySQL 8、Redis 7。

```powershell
# 1. 建库
mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS rbac_center DEFAULT CHARSET utf8mb4;"

# 2. 本地配置（application-local.yml 已被 .gitignore 忽略）
Copy-Item src/main/resources/application-local.example.yml src/main/resources/application-local.yml
# 编辑 application-local.yml：填 MySQL 密码与 JWT secret

# 3. 以 local profile 启动
$env:SPRING_PROFILES_ACTIVE = "local"
mvn spring-boot:run
```

首次启动 Flyway 自动建表，并创建管理员 `admin / admin123`（日志有 WARN，登录后请尽快修改）。

接口文档：`http://127.0.0.1:9000/doc.html`（右上角 Authorize 填 access token 即可调试）。

如需容器化依赖（可选）：`docker compose up -d`，注意 compose 暴露的是 3307/6380，需要同步改 `DB_PORT` / `REDIS_PORT` 环境变量。

## 演示

5 分钟流程（详细讲稿见本地 `docs/05-演示脚本.md`）：

1. 登录 `admin/admin123` 拿双 Token，`GET /api/auth/me`；
2. 建资源 `system:role:list`、父角色 `ops_lead`、子角色 `ops_member`（`parentId` 指向父角色）；
3. 建用户 `demo` 只绑子角色 → `GET /api/roles` 200（继承），`GET /api/users` 403；
4. 清空父角色资源 → `demo` 立刻 403（缓存主动失效，不等 TTL），挂回 → 200；
5. `POST /api/users/{id}/kick` → `demo` 的旧 access 立即 401。

## 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/auth/login` | `{username,password}` → 双 Token |
| POST | `/api/auth/refresh` | `{refreshToken}` → 新双 Token（旧的立即失效） |
| POST | `/api/auth/logout` | `Authorization: Bearer <access>`，access 进黑名单、撤销 refresh |
| GET | `/api/auth/me` | 需要 access token |
| GET | `/api/users/online` | 在线用户列表（含最后登录时间），需 `system:user:list` |
| POST | `/api/users/{id}/kick` | 强制下线：tokenVersion +1，旧 token 立即 401，需 `system:user:kick` |
| GET | `/api/roles/tree` | 角色继承树（parentId 嵌套），需 `system:role:list` |
| CRUD | `/api/roles`、`/api/resources`、`/api/users` | 管理端增删改查；分配资源/角色走 `PUT /{id}/resources`、`PUT /{id}/roles` |

```powershell
$r = Invoke-RestMethod -Method Post -Uri http://127.0.0.1:9000/api/auth/login `
  -ContentType "application/json" -Body '{"username":"admin","password":"admin123"}'
$access = $r.data.accessToken
Invoke-RestMethod -Uri http://127.0.0.1:9000/api/auth/me -Headers @{ Authorization = "Bearer $access" }
```

统一响应：`{"code":0,"message":"ok","data":...}`；401 未认证、403 无权限、429 锁定中。

## 关键设计

- **token 只放 userId/username/jti/type，不放角色权限**：改权限后旧 token 立即按新权限判定，不需要等过期。
- **refresh 轮换 + 重放检测**：refresh 一次性使用；重放旧 refresh 时清空该用户全部 refresh，逼全端重登。
- **黑名单 vs tokenVersion**：黑名单管单个 token（登出、踢单个设备），tokenVersion 管该用户全部会话（改密、封号、强制下线）；过滤器每次请求比对 `ver`，踢人后旧 access 立即 401，不用等过期。
- **在线用户**：登录 `SADD rbac:online:users`，登出/踢人 `SREM`；配合 `sys_user.last_login_at` 展示最后活跃时间，不引入 WebSocket。
- **强制下线**：踢人只需让后续请求 401，不需要服务端推送；WebSocket 会引入连接、心跳、集群广播的额外复杂度，收益不成正比。
- **失败锁定**：Redis 计数 5 次 / 15 分钟，锁定期内直接 429，不查库，避免锁定期间的数据库压力。
- **RBAC1 单继承**：`sys_role.parent_id` 邻接表 + MySQL 8 递归 CTE（向上取祖先角色权限、向下取子孙角色用户做级联失效），写入时校验父角色存在、非自身、防环、层级 ≤10；不选闭包表——角色数量级小，闭包表的写入放大不值得。

## 目录结构

```
src/main/java/com/yy/rbac/
├── auth/          # 登录、刷新、登出、me
├── security/      # JWT、Token 生命周期、过滤器
├── permission/    # @RequiresPermission、AOP、权限缓存
├── role/          # 角色 CRUD 与角色-资源
├── resource/      # 资源树
├── user/          # 用户 CRUD、角色分配、在线用户
├── config/        # Security、MyBatis-Plus 配置
├── common/        # Result、异常、全局处理
└── system/        # 初始化数据
src/main/resources/
├── application.yml            # 公共配置，敏感项走环境变量
├── application-local.example.yml
└── db/migration/              # Flyway V1 / V2 / V3
```

## 开发记录

| 日期 | 内容 |
|---|---|
| 2026-11-15 | 工程骨架、Flyway V1/V2、登录、双 Token 轮换、黑名单、`/me`、5 个单测 |
| 2026-11-15 | RBAC0 用户/角色/资源 CRUD 与分配关系 |
| 2026-11-15 | `@RequiresPermission` + AOP 统一鉴权 |
| 2026-11-15 | 权限缓存 Cache-Aside + 失效联动 |
| 2026-11-15 | tokenVersion 强制下线、在线用户、V3 迁移 |
| 2026-11-15 | RBAC1 单继承：角色树、递归 CTE、防环、级联失效 |
| 2026-11-15 | P2 工程化：Knife4j 文档、20 个单测、compose 健康检查 |

## 提交与版本约定

- 一个提交 = 一个能编译、能跑、测试过的功能，不按天凑提交。
- 提交信息：`feat: / fix: / refactor: / test: / docs:` + 一句中文说明。
- Tag：`v0.1` 认证闭环 + RBAC0（11.28）、`v0.2` RBAC1（12.5）、`v0.5` 缓存 + 工程化（12.12）。
- 仓库当前为 private，12 月中旬投递前转 public，提交历史全部保留。

## 计划

- P1（11.15–11.28）：认证闭环 + RBAC0 增删改查 + 注解鉴权 + 权限缓存（已完成）
- P2（11.29–12.12）：RBAC1 单继承（已完成 11.15）+ 工程化（docker-compose、Knife4j、测试补齐）（已完成 11.15）
- P3（12.13–12.18）：README/演示脚本/30 问复盘

## 安全说明

仓库不含任何真实密码或密钥：`application.yml` 只保留环境变量占位符，本地值放在被忽略的 `application-local.yml`，`docker-compose.yml` 的 MySQL 密码从 `MYSQL_ROOT_PASSWORD` 读取。

## License

MIT
