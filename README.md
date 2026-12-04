# B站 Mini

基于 Java 的小型在线视频分享平台，参考哔哩哔哩与 YouTube 的基础业务流程实现。项目采用前后端分离架构：Spring Boot 提供 RESTful API，Vue 3 提供用户界面。

## 已实现功能

- 用户注册、登录与 JWT 身份认证
- 视频上传、列表、综合搜索、分类筛选（分类与关键词可组合）、按时间/播放量排序与分页
- 视频在线播放、播放进度记录与断点续播
- 点赞、收藏、两级评论（顶层评论 + 展开式回复，可删除自己的评论）和播放量统计
- 视频标签：投稿与编辑时可选择最多 5 个标签，支持按标签关键词检索
- 综合搜索：标题、简介、作者昵称与已启用标签统一匹配
- 社区功能：公开用户主页（`/user/{id}`）、关注/粉丝列表、关注动态流（首页“关注”页签）
- 站内通知：关注、评论、回复、审核结果四类通知，导航栏未读徽标与通知中心（分页、单条已读、全部已读）
- 个人中心：修改头像/昵称/简介、修改密码，投稿/收藏/历史/关注/粉丝分页浏览
- 投稿审核流程：新视频进入待审核，作者与管理员可预览；管理员通过、下架、恢复，结果自动通知作者
- 作者可编辑或删除自己的视频，删除时同步清理评论、点赞、收藏、历史与本地文件
- 管理后台：数据概览、用户状态、视频审核与删除、评论隐藏与恢复，均支持分页
- 上传文件魔数校验（防止伪造扩展名）、按类型限制文件大小（视频 500MB / 封面 20MB / 头像 5MB）、上传进度显示
- 本地视频及封面文件存储
- 默认 H2 本地数据库，支持切换至 MySQL
- MockMvc 集成测试覆盖注册登录、资料修改、视频完整生命周期与社区功能（关注、通知、标签、两级回复、综合搜索）

## 目录结构

```text
vibe/
├── backend/          Spring Boot 后端
├── frontend/         Vue 3 前端
├── database/         MySQL 建表脚本
└── report/           课程报告初稿
```

## 运行环境

- JDK 17
- Maven 3.9+
- Node.js 20+
- npm 10+

## 启动后端

```powershell
cd backend
mvn spring-boot:run
```

后端默认地址为 `http://localhost:8080`，H2 控制台地址为 `http://localhost:8080/h2-console`。

首次启动会自动创建 7 个默认分类，并创建一个管理员账号：

- 用户名：`admin`
- 密码：`admin123`

> 生产环境请务必通过环境变量修改默认管理员密码与 JWT 密钥。启动日志不会输出管理员明文密码，只会提示使用默认密码或通过 `ADMIN_PASSWORD` 指定。
>
> 若未设置 `JWT_SECRET`（或仍为内置开发密钥 / 长度不足 32 字节），后端会在启动时随机生成签名密钥并打印警告。此时每次重启都会使已签发的令牌失效，需要重新登录；生产环境请显式配置固定密钥。

如果本机的 8080 端口已被其他程序占用，可临时指定其他端口：

```powershell
mvn spring-boot:run "-Dspring-boot.run.arguments=--server.port=2384"
```

此时启动前端前需指定后端地址：

```powershell
$env:VITE_BACKEND='http://localhost:2384'
npm run dev
```

H2 连接信息：

- JDBC URL：`jdbc:h2:file:./data/bilimini`
- 用户名：`sa`
- 密码：空

### 后端可配置项

以下环境变量均有开发环境默认值，生产部署时建议显式设置：

| 变量 | 说明 | 默认值 |
| --- | --- | --- |
| `JWT_SECRET` | JWT 签名密钥（未设置时随机生成并告警） | 内置开发密钥 |
| `JWT_EXPIRATION_HOURS` | 登录有效期（小时） | `168` |
| `UPLOAD_DIR` | 视频/封面/头像存储目录 | `./uploads` |
| `CORS_ALLOWED_ORIGINS` | 允许的前端来源，多个用逗号分隔 | `http://localhost:5173` |

> 除上表配置的来源外，后端始终额外放行 `http://localhost:*` 与 `http://127.0.0.1:*`，这样本机启动前端时即使 Vite 因端口占用回落到 5174 等端口也能正常调用接口；生产环境不受影响。
| `SEED_ADMIN` | 是否在启动时创建默认管理员 | `true` |
| `ADMIN_USERNAME` / `ADMIN_PASSWORD` | 默认管理员账号密码 | `admin` / `admin123` |


## 启动前端

```powershell
cd frontend
npm install
npm run dev
```

浏览器访问 `http://localhost:5173`。

## 管理后台

管理员登录后，侧边栏会显示“管理后台”，也可以直接访问 `http://localhost:5173/admin`。

审核流程：用户上传的视频初始状态为“待审核”，作者本人可以在个人中心预览，其他用户访问会得到 404；管理员在“视频”页点击“通过”后视频才会出现在首页，后续可“下架”或“恢复”。作者修改已发布视频的标题、简介或分类后，视频会重新回到“待审核”，需管理员再次通过；管理员编辑不触发重审。“用户”“视频”“评论”三个列表均支持分页。

评论采用父子两级结构：隐藏父评论会连带隐藏其下回复，隐藏某条回复也会连带隐藏直接回复它的回复；回复处于隐藏状态时无法新增子回复，恢复回复前必须先恢复其父评论与被回复的评论。修改密码后旧令牌立即失效（令牌版本递增），前端会提示并跳转重新登录。

管理接口在后端逐项校验 `ADMIN` 角色；普通用户手工访问管理页面或调用 `/api/admin/**` 均无权操作。除默认 `admin` 账号外，需要将其他账号设为管理员时，可在 MySQL 中把对应 `sys_user.role` 更新为 `ADMIN`，然后刷新页面或重新登录。

## 社区功能

第二版新增的社区模块围绕“公开主页 + 关注 + 通知 + 标签”展开：

- **公开用户主页**：首页视频卡片的作者名、评论区头像与昵称均链接到 `/user/{id}`，主页展示粉丝/关注/视频数、加入时间与该用户已发布的视频列表；本人访问时可见“管理个人资料”入口。
- **关注与动态**：登录后在他人主页点击“关注”（不能关注自己）；个人中心新增“我的关注/我的粉丝”页签；首页新增“关注”页签，展示已关注作者的视频动态流。
- **两级评论**：视频页顶层评论下可展开回复，回复统一挂在同一楼层（与 B 站一致），并记录直接回复的评论用于显示与级联隐藏；对回复的回复在后端自动扁平化为顶层回复。评论计数包含回复。
- **站内通知**：关注、评论、回复、审核通过/下架四类事件自动通知对方（自己触发的不通知），导航栏铃铛实时显示未读数（30 秒轮询 + 页面切换刷新）；通知中心支持分页、点击跳转并自动已读、全部标记已读。通知写入采用独立事务，业务操作不因通知失败回滚。
- **视频标签**：上传/编辑视频时最多选 5 个启用中的标签（预置 12 个），标签使用计数自动维护；顶栏搜索为综合搜索，统一匹配标题、简介、作者昵称与启用中的标签名。

数据库层面新增 `user_follow`、`notification`、`video_tag`、`video_tag_relation` 四张表，`database/bili_mini.sql`（全新数据卷）与 `backend/src/main/resources/db/mysql-schema-update.sql`（存量数据卷幂等迁移）均已同步。

## 测试

```powershell
cd backend
mvn test
```

测试使用独立的内存 H2 数据库（`bilimini-test`）与临时上传目录，不会影响本地数据。

### E2E 测试（Playwright）

E2E 用例通过 Vite 代理访问后端，运行前先启动后端（默认 8080 端口）。首次运行还需安装 Chromium：

```powershell
cd frontend
npx playwright install chromium
npm run test:e2e
```

后端未启动时用例会自动跳过。管理端用例需设置环境变量 `E2E_ADMIN_USERNAME` / `E2E_ADMIN_PASSWORD` 后才会执行。


## 使用 Docker 启动 MySQL

项目根目录已经提供 `docker-compose.yml`。请先启动 Docker Desktop，确认界面显示 Docker Engine 正在运行，然后执行：

```powershell
docker compose up -d
docker compose ps
```

首次启动时，容器会自动执行 `database/bili_mini.sql` 创建数据库、数据表和初始分类。数据保存在 Docker 命名卷中，重启容器不会丢失。

如需修改端口或密码，可复制 `.env.example` 为 `.env` 后调整配置。

停止数据库：

```powershell
docker compose down
```

不要随意使用 `docker compose down -v`，该命令会删除数据库数据卷。

## 后端切换到 MySQL

启动 Docker 数据库后，使用 MySQL 配置运行后端：

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=mysql"
```

默认连接信息为 `localhost:3307/bili_mini`、用户 `bilimini`、密码 `bilimini_dev`。项目使用 3307 是为了避开电脑上可能已经安装并占用 3306 的 MySQL 服务。也可以通过 `DB_URL`、`DB_USERNAME` 和 `DB_PASSWORD` 环境变量覆盖。

Docker 初始化脚本（`database/bili_mini.sql`）只会在创建全新数据卷时执行。对于已存在的数据卷，后端启动时会执行幂等的增量迁移脚本 `backend/src/main/resources/db/mysql-schema-update.sql`（例如补齐 `sys_user.token_version`），无需手动改库；若后续版本新增字段，继续在该脚本中追加即可。

如果出现 `Access denied for user 'bilimini'@'localhost'`，先执行 `docker compose ps`。如果提示无法连接 Docker API，说明 Docker Desktop 尚未启动；如果容器正常但仍认证失败，检查 `.env` 中的密码是否与首次创建数据卷时使用的密码一致。

## 构建与部署

```powershell
cd frontend
npm run build
```

产物位于 `frontend/dist`。前端使用 history 路由，部署到 Nginx 等静态服务器时需要将未知路径回退到 `index.html`，例如：

```nginx
location / {
    try_files $uri $uri/ /index.html;
}
```

同时将 `/api` 与 `/uploads` 反向代理到后端，并把 `CORS_ALLOWED_ORIGINS` 设置为实际访问域名。后端上传目录（`UPLOAD_DIR`）需要持久化挂载。


## 课程报告

报告初稿位于 `report/课程报告初稿.md`，目前包含选题、需求分析、系统总体设计和数据库设计，可在开发过程中继续补充详细设计、系统实现、测试和总结。

