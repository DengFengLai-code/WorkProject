# 日报管理系统

当前版本已经完成数据库登录、业务员与经理固定日报表单、总经理按日期查看日报及近五天明细、追加式业务历史、业务完结管理、MySQL 持久化、角色工作台和首页业务排名图表。

## 目录

- `fronted`：Vue 3 + TypeScript + Vite 前端
- `backed`：Spring Boot 后端
- `document`：现有日报样表和数据库设计说明

## 初始账号

| 角色 | 账号（真实姓名） | 部门 | 初始密码 |
| --- | --- | --- | --- |
| 总经理 | `李永` | 公司直属 | `123456` |
| 经理 | `曹文彬` | 三部 | `123456` |
| 业务员 | `袁世景`、`姜维维`、`李泽宇`、`朱晨阳`、`夏鑫明` | 三部 | `123456` |
| 业务员 | `肖汇伟`、`戴奕新`、`邱礼君`、`伍笔予` | 一部 | `123456` |

账号已经保存在 MySQL 中，密码使用 BCrypt 哈希。系统首次启动会归档旧演示账号、创建上述真实姓名账号，并生成一批带“模拟”标记的日报和业务数据。

## 本地启动

先启动后端（端口 `8088`）：

```powershell
cd backed
.\mvnw.cmd spring-boot:run
```

再启动前端：

```powershell
cd fronted
npm install
npm run dev
```

开发环境中 `/api` 会自动代理到后端。默认连接 `127.0.0.1:3306/daily_report_management`，账号密码为 `root/root`；可通过 `DB_USERNAME`、`DB_PASSWORD` 环境变量覆盖。后端启动时会自动执行 `backed/src/main/resources/db/schema.sql`。

## 下一阶段

业务员日报包括四项工作量、重点服务客户、旧业务修改和新增业务。经理日报包括三项工作量、超过 10 分钟的重点服务客户和经理团队工作；两类日报同一天重复提交都会更新当天数据。总经理可按角色、姓名和日期筛选人员日报，点击人员查看以筛选日期为截止日的近五天工作量与合并备注。下一阶段可以继续完善总经理业务情况详情。

python端用下面的命令启动就好

```python
python -m uvicorn app.main:app --host 127.0.0.1 --port 8091  
```



```
ssh -i D:/server.pem root@111.229.148.227

cd /opt/report-management/backed

export DB_USERNAME=root
export DB_PASSWORD='root'

nohup java -jar app.jar \
  --server.address=127.0.0.1 \
  --server.port=8088 \
  > /var/log/report-backend.log 2>&1 &
```

```
cd /opt/report-management/AiBacked
source .venv/bin/activate

export DEEPSEEK_API_KEY='替换为新的DeepSeek密钥'

nohup python3 -m uvicorn app.main:app \
  --host 127.0.0.1 \
  --port 8091 \
  > /var/log/report-ai.log 2>&1 &
```
