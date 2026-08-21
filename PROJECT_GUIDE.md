# 日报管理系统阅读指南（小白版）

这份文档的目标，是让第一次接触这个项目的人知道：项目由什么组成、程序从哪里启动、一个按钮点击后会经过哪些文件，以及以后应该怎样安全地添加功能。

项目目录是：

```text
D:\project\Report Management
```

项目里有一个容易忽略的命名：前端目录叫 `fronted`，不是常见的 `frontend`；后端目录叫 `backed`，不是 `backend`。

---

## 一、先记住系统的三层结构

这个项目可以先看成三层：

```text
浏览器
  ↓
Vue 前端（fronted）
  ↓ HTTP 请求
Spring Boot 后端（backed）
  ↓ JDBC / SQL
MySQL 数据库
```

AI 分析由 Java 后端直接请求 DeepSeek，不再依赖单独运行的 AI 服务：

```text
Spring Boot 后端 ──HTTPS──> DeepSeek API
```

各部分职责如下：

| 目录 | 作用 | 主要技术 |
| --- | --- | --- |
| `fronted` | 页面、表格、按钮、路由、请求后端 | Vue 3 + TypeScript + Vite |
| `backed` | 登录、权限、业务规则、数据库读写、接口 | Java 17 + Spring Boot + JDBC |
| `AiBacked` | 旧版独立 AI 服务代码，仅作参考；当前部署不需要启动 | Python + FastAPI |
| `document` | 设计文档、日报 Excel、数据库辅助 SQL | 文档/SQL |
| `deploy-*` | 某次打包出来的部署临时文件 | 历史产物，不是源码 |

阅读时不要一上来同时打开全部文件。先看一条完整链路，再扩展到其他功能。

---

## 二、第一次阅读前，先把项目跑起来

### 1. 启动前端开发服务

打开 PowerShell：

```powershell
cd "D:\project\Report Management\fronted"
npm install
npm run dev
```

终端通常会显示一个本地地址，例如：

```text
http://localhost:5173
```

前端开发服务器只负责页面。页面请求的 `/api/...` 还需要后端运行。

### 2. 启动 Java 后端

另开一个 PowerShell：

```powershell
cd "D:\project\Report Management\backed"
.\mvnw.cmd "-Dmaven.repo.local=C:\Users\Admin\.m2\repository" spring-boot:run
```

后端默认端口是 `8088`，配置在：

[application.properties](backed/src/main/resources/application.properties)

如果只想启动已经打好的 jar：

```powershell
cd "D:\project\Report Management\backed"
java -jar target\backed-0.0.1-SNAPSHOT.jar
```

### 3. 配置 DeepSeek（Java 后端直接调用）

在启动 Java 后端的同一个 PowerShell 窗口中配置密钥：

```powershell
$env:DEEPSEEK_API_KEY = "你的密钥"
$env:DEEPSEEK_MODEL = "deepseek-chat"
```

然后按上一步启动 Java 后端即可。当前版本不需要启动 `AiBacked`，也不需要开放
`8091` 端口；普通日报、业务、员工管理仍然不依赖 AI。

### 4. 推荐的阅读顺序

第一次阅读时，按下面顺序打开：

1. `fronted/src/router/index.ts`：看有哪些页面和角色权限。
2. `fronted/src/layouts/DashboardLayout.vue`：看左侧菜单如何根据角色变化。
3. `fronted/src/views/LoginView.vue`：看登录页面。
4. `fronted/src/services/auth.ts`：看登录和所有请求如何自动携带 token。
5. `fronted/src/views/ReportUploadView.vue`：看业务员如何填写、提交日报。
6. `backed/src/main/java/com/example/backed/auth/AuthController.java`：看登录接口。
7. `backed/src/main/java/com/example/backed/auth/AuthService.java`：看密码校验和登录态。
8. `backed/src/main/java/com/example/backed/sales/SalesReportController.java`：看业务员日报提交接口。
9. `backed/src/main/resources/db/schema.sql`：看数据库表结构。

这条顺序能让你先理解“页面如何发请求”，再理解“后端如何处理请求”，最后理解“数据保存在哪里”。

---

## 三、前端应该怎样读

### 1. `fronted/src/main.ts` 是入口

这个文件做三件事：

```ts
import './assets/main.css'
import { createApp } from 'vue'
import App from './App.vue'
import router from './router'

createApp(App).use(router).mount('#app')
```

含义是：加载全局样式，创建 Vue 应用，加载路由，然后把应用挂到 `index.html` 的 `#app` 节点。

### 2. `App.vue` 是页面外壳

真正的业务页面不是写在 `App.vue` 里，而是通过路由加载。看到：

```vue
<RouterView />
```

就表示“当前路由对应的页面会显示在这里”。

### 3. `router/index.ts` 决定页面地址和权限

里面可以看到三组角色路由：

```text
/sales             业务员
/manager           经理
/general-manager   总经理
```

例如：

```text
/sales/upload-report       业务员上传日报
/sales/history-reports     业务员查看历史日报
/sales/business-management 业务员业务管理
/manager/department-reports 经理查看部门日报
/manager/business           经理查看部门业务
/general-manager/reports    总经理查看日报
/general-manager/business  总经理查看业务情况
```

路由中的：

```ts
meta: { roles: ['GENERAL_MANAGER'] }
```

表示只有总经理能访问。路由守卫还会检查有没有登录，没有登录会回到 `/login`。

### 4. `DashboardLayout.vue` 决定左侧菜单

这个文件中的 `menus` 会根据：

```ts
session.role
```

返回不同菜单。以后新增一个功能，通常要同时做两件事：

1. 在 `router/index.ts` 注册页面地址。
2. 在 `DashboardLayout.vue` 添加左侧菜单。

只改其中一个，常见结果是“页面文件存在，但菜单点不到”，或者“菜单显示了，但点击后没有路由”。

### 5. 一个页面文件通常分三部分

以 `BusinessManagementView.vue` 为例：

```vue
<script setup lang="ts">
  // 数据、请求、按钮方法
</script>

<template>
  <!-- 页面结构、表格、按钮 -->
</template>

<style scoped>
  /* 当前页面样式 */
</style>
```

阅读一个页面时，建议按这个顺序：

1. 先看 `interface`，知道后端返回什么字段。
2. 看 `ref` 和 `computed`，知道页面保存了哪些状态。
3. 找 `apiFetch(`，知道页面请求哪个后端地址。
4. 找按钮的 `@click`，知道用户操作会调用哪个函数。
5. 最后看模板和 CSS。

### 6. 前端请求统一从 `auth.ts` 发出

`fronted/src/services/auth.ts` 中的 `apiFetch()` 会自动：

1. 从 `sessionStorage` 读取登录信息。
2. 自动添加：

```text
Authorization: Bearer 登录后的 token
```

3. 处理非 2xx 错误并转成前端提示。

所以普通页面一般不要自己重复写 token 逻辑，直接使用：

```ts
const data = await apiFetch<ResponseType>('/api/某个接口')
```

---

## 四、后端应该怎样读

### 1. Java 后端启动入口

文件：

[BackedApplication.java](backed/src/main/java/com/example/backed/BackedApplication.java)

`@SpringBootApplication` 会自动扫描同一包下的 Controller、Service 和配置类。

### 2. Controller 是接口入口

Controller 的职责是：

1. 接收 HTTP 请求。
2. 读取请求参数、请求体和登录 token。
3. 检查权限。
4. 调用 Service 或直接执行查询。
5. 返回 JSON。

例如：

[SalesReportController.java](backed/src/main/java/com/example/backed/sales/SalesReportController.java)

负责业务员日报：

```text
POST /api/sales/reports       提交今日日报
GET  /api/sales/reports       查看某天日报
GET  /api/sales/reports/history 查看历史日报
```

[ReportReviewController.java](backed/src/main/java/com/example/backed/reports/ReportReviewController.java)

负责经理和总经理查看员工日报、日期范围历史日报以及评价。

[BusinessOverviewController.java](backed/src/main/java/com/example/backed/business/BusinessOverviewController.java)

负责业务区间查询：

```text
GET /api/sales/business-overview
GET /api/manager/business
GET /api/general-manager/business
```

同一个 Controller 根据登录角色限制数据范围：业务员看自己，经理看所属部门，总经理看全员。

### 3. Service 是可复用的业务逻辑

文件：

[BusinessRecordService.java](backed/src/main/java/com/example/backed/sales/BusinessRecordService.java)

这个 Service 负责业务版本：

- 新增业务：生成新的 `business_key` 和第 1 个版本。
- 修改业务：保留旧版本，再写入新版本。
- 同一天再次修改：更新当天的修改版本。
- 标记完成：新增一个 `COMPLETE` 版本，不覆盖历史。
- 查询业务：只返回每个业务的最新版本。

以后要改“业务版本规则”，优先看这里，不要把相同逻辑复制到多个 Controller。

### 4. 登录和权限

登录链路是：

```text
LoginView.vue
  ↓ POST /api/auth/login
AuthController.java
  ↓
AuthService.authenticate()
  ↓ 查询 sys_user、校验 BCrypt 密码
返回 token + 用户信息
```

当前 token 保存在后端内存中，服务重启后原 token 会失效，需要重新登录。密码数据库中保存的是 BCrypt 哈希，不是明文。

权限判断通常写在 Controller 中：

```java
AppUser user = authService.requireUser(authorization);
```

然后根据：

```java
user.role()
```

判断业务员、经理、总经理。

---

## 五、数据库应该怎样读

数据库结构主要在：

[schema.sql](backed/src/main/resources/db/schema.sql)

### 1. 用户和部门

`sys_user`：

| 字段 | 含义 |
| --- | --- |
| `username` | 登录账号 |
| `password_hash` | BCrypt 密码 |
| `display_name` | 页面显示的真实姓名 |
| `role_code` | `SALESPERSON`、`MANAGER`、`GENERAL_MANAGER` |
| `department_id` | 所属部门 |
| `status` | 1 在职，0 离职 |
| `departed_at` | 离职时间 |

`department` 保存部门。员工离职不会物理删除，而是修改 `status`，这样历史日报和业务仍然能关联到原员工。

### 2. 日报表

`sales_daily_report` 保存业务员日报，主要包含：

- 电话沟通数量、时长、备注
- 客户微信沟通数量、时长、备注
- 客户拜访数量、时长、备注
- 查找名单数量、时长、备注
- 优秀的地方
- 需要改进的地方
- 重点服务客户 JSON
- `report_date` 日报日期

`manager_daily_report` 保存经理日报，经理表单结构与业务员略有不同。

### 3. 业务版本表

`sales_business_report` 保存业务项目的多个版本：

| 字段 | 含义 |
| --- | --- |
| `business_key` | 同一个项目所有版本共用的编号 |
| `version_no` | 版本号 |
| `previous_version_id` | 上一个版本 |
| `change_type` | `NEW`、`UPDATE`、`COMPLETE`、`REOPEN` |
| `report_date` | 当前版本写入日报的日期 |
| `is_completed` | 0 进行中，1 已完成 |
| `amount` | 业务金额 |
| `contribution_amount` | 贡献额 |

当前业务区间查询按项目第一个版本的日期筛选，再显示该项目最新版本。这样项目后来修改，不会改变它原本的创建日期归属。

### 4. 员工评价表

`employee_daily_evaluation` 保存某一天对某个员工的评价：

```text
EXCELLENT   优秀
QUALIFIED   合格
UNQUALIFIED 不合格
```

评价记录的唯一范围是“员工 + 日期”。经理和总经理写的是同一条评价，总经理拥有更高修改权限。

---

## 六、完整看懂一个功能：以“提交业务员日报”为例

建议沿着下面这条线逐个打开文件：

```text
ReportUploadView.vue
  ↓ 点击“提交今日日报”
apiFetch('/api/sales/reports', { method: 'POST', body: ... })
  ↓
SalesReportController.submit()
  ↓ requireSalesperson() 检查登录角色
  ↓ validate() 检查日期和表单
  ↓ INSERT INTO sales_daily_report
  ↓ BusinessRecordService.saveUpdate()
  ↓ BusinessRecordService.appendNew()
  ↓
MySQL:
sales_daily_report
sales_business_report
```

阅读时可以对照以下问题：

1. 页面表单字段叫什么？
2. 请求 JSON 字段叫什么？
3. Controller 的请求对象字段叫什么？
4. SQL 的数据库字段叫什么？
5. 返回结果前端在哪里显示？

一个字段从页面到数据库，通常会经过这四种名字：页面变量、JSON 字段、Java record 字段、SQL 字段。修改字段时要四处一起检查。

---

## 七、以后添加一个新功能，推荐按这个顺序

假设要新增“查看客户跟进次数”：

### 第一步：先确定数据来源

确认已有表能不能支持。如果已有日报表字段足够，就先不要新建表；如果是独立实体，再设计新表和外键。

### 第二步：先写后端接口

在合适的包下新增 Controller，先定义：

- 请求方法：GET、POST、PATCH 或 DELETE
- URL
- 需要的角色
- 返回 JSON 结构
- 日期、用户范围和错误情况

### 第三步：用数据库查询验证接口逻辑

先在 MySQL 中单独执行 SQL，确认数量正确，再放进 Java。尤其是日期范围、部门权限、最新版本查询，一定要先验证。

### 第四步：再写前端页面

新增 Vue 页面时：

1. 定义接口返回的 TypeScript interface。
2. 定义 loading、error、空数据状态。
3. 用 `apiFetch()` 请求后端。
4. 在表格中展示数据。
5. 最后补按钮和样式。

### 第五步：注册路由和菜单

同时修改：

- `fronted/src/router/index.ts`
- `fronted/src/layouts/DashboardLayout.vue`

### 第六步：构建验证

```powershell
cd "D:\project\Report Management\fronted"
npm run build

cd "D:\project\Report Management\backed"
.\mvnw.cmd "-Dmaven.repo.local=C:\Users\Admin\.m2\repository" package "-Dmaven.test.skip=true"
```

Maven 偶尔会出现本地 jar 缓存瞬时占用，重试一次即可；如果第二次仍失败，再看具体 Java 编译错误。

---

## 八、测试数据和清理

测试数据脚本：

[seed_test_data.sql](backed/scripts/seed_test_data.sql)

它会追加带“测试-”前缀的客户和业务，方便在页面上区分。执行方式示例：

```powershell
& "D:\phpstudy_pro\Extensions\MySQL5.7.26\bin\mysql.exe" `
  --default-character-set=utf8mb4 -uroot -proot `
  -e "source D:/project/Report Management/backed/scripts/seed_test_data.sql"
```

删除测试业务前，先确认数据库和服务器环境，不要直接清空整张表。仅删除这批固定测试编号的业务可以使用：

```sql
DELETE FROM sales_business_report
WHERE business_key LIKE '10000000-0000-4000-8000-%';
```

测试日报如果需要清理，应根据 `report_date` 和测试员工范围核对后再删除；因为日报和业务可能已经被评价、统计或关联展示。

---

## 九、常见问题排查顺序

### 页面能打开，但数据不变

先按 F12 打开浏览器 Network：

1. 看请求 URL 是否带有 `startDate`、`endDate`。
2. 看响应 JSON 的日期是否正确。
3. 如果前端日期正确、响应数据不变，通常是服务器后端仍运行旧 jar。
4. 上传新 jar 并重启后端，不要只上传前端 dist。

### 页面显示 404

检查：

1. 前端路由是否注册。
2. 后端 Controller 的 `@RequestMapping` 是否正确。
3. 浏览器请求路径是否和后端路径完全一致。
4. Nginx 是否把 `/api/` 转发到 Java 后端。

### 页面显示 401 或登录失效

后端 token 存在内存中。重启后端后，旧 token 全部失效，退出登录并重新登录即可。

### 页面显示 403

通常是角色权限不匹配：业务员、经理、总经理访问的 URL 不同。检查 `router/index.ts` 和后端 Controller 的角色判断。

### 页面显示 502 或 AI 分析失败

检查：

1. `DEEPSEEK_API_KEY` 是否在当前 Java 后端进程中配置。
2. 服务器是否可以访问 `https://api.deepseek.com`。
3. `DEEPSEEK_BASE_URL` 是否被错误地改成了不可访问的地址。
4. 普通日报功能正常但 AI 失败时，优先查看 Java 后端日志中的 DeepSeek 返回信息。

### 数据库连接失败

检查 [application.properties](backed/src/main/resources/application.properties)：

```properties
spring.datasource.url=jdbc:mysql://127.0.0.1:3306/daily_report_management
spring.datasource.username=${DB_USERNAME:root}
spring.datasource.password=${DB_PASSWORD:root}
```

生产环境建议通过环境变量提供 `DB_USERNAME` 和 `DB_PASSWORD`，不要把真实密码写进源码。

---

## 十、打包和部署时要记住什么

### 本地打包

先构建前端，再构建后端：

```powershell
cd "D:\project\Report Management\fronted"
npm run build

cd "D:\project\Report Management\backed"
.\mvnw.cmd "-Dmaven.repo.local=C:\Users\Admin\.m2\repository" package "-Dmaven.test.skip=true"
```

后端 Maven 配置会把 `fronted/dist` 一起复制到 jar 的静态资源目录，所以最终 jar 同时包含前端页面和后端接口。

### 服务器部署的核心顺序

```text
本地 npm run build
  ↓
本地 Maven package
  ↓
上传新的 app.jar
  ↓
备份服务器旧 jar
  ↓
停止旧 Java 进程
  ↓
启动新 jar / 重启 systemd 服务
  ↓
curl 检查 8088 健康状态
  ↓
浏览器强制刷新
```

如果服务器使用 Nginx，Nginx 通常只负责域名、HTTPS 和静态资源/反向代理；业务真正执行仍然在 Java 后端，AI 仍然是独立 Python 服务。

部署后看到旧页面或旧数据，先确认：

1. 新 jar 的修改时间和文件大小。
2. Java 进程的启动时间。
3. 8088 端口实际对应的 PID。
4. Nginx 的 `/api/` 是否代理到新后端。

---

## 十一、最适合新人的练习路线

不要一开始就改登录或数据库结构。建议按照以下小练习熟悉项目：

1. 把首页的一段文字改掉，运行前端看效果。
2. 在业务员菜单增加一个只读页面，先写静态数据。
3. 给这个页面增加一个 GET 后端接口，返回固定 JSON。
4. 把固定 JSON 改成读取 `sys_user`。
5. 再增加日期参数，练习 `startDate`、`endDate`。
6. 最后再写新增或修改数据库的 POST/PATCH 接口。

每完成一步都先构建、再继续下一步。遇到问题时，先确认问题属于哪一层：

```text
页面没有显示       → Vue 模板 / 响应字段 / CSS
请求没有发出       → 按钮事件 / 路由 / apiFetch
请求 404           → URL / Controller 映射
请求 401/403        → token / 角色权限
请求 500           → Java 代码 / SQL / 数据库
数据数量不正确     → SQL 条件 / 日期 / 版本逻辑
AI 单独失败        → Java 后端日志 / DEEPSEEK_API_KEY / DeepSeek 网络连通性
```

这张“分层排查表”比盲目修改代码更重要。先定位层，再打开对应目录，效率会高很多。
