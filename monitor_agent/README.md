# Windows 异常行为检测原型

这是一个独立的本地采集原型，不会修改日报系统。它读取公司电脑的前台窗口、进程、窗口标题和空闲状态，统计实际前台时长，并把事件保存到 `data/` 目录。

## 运行

```powershell
cd "D:\project\Report Management\monitor_agent"
py -3 -m pip install -r requirements.txt
py -3 agent.py
```

排查时可以使用：

```powershell
py -3 agent.py --diagnose      # 查看当前前台进程、窗口标题和分类
py -3 agent.py --capture-test  # 立即测试一次截图
py -3 agent.py --help          # 查看命令说明
```

首次运行会生成 `config.json`。请先修改员工编号、设备编号、工作时间和软件分类，再重新启动。

## 关键配置

- `poll_interval_seconds`：采样间隔，默认 2 秒。
- `idle_pause_seconds`：鼠标键盘无操作多久后暂停计时，默认 120 秒。
- `work_hours`：只在该时间段内触发异常判断。
- `rules.suspect_foreground_seconds`：游戏、购物等程序连续前台多久后标记疑似异常。
- `rules.review_daily_seconds`：单日累计多久后列入人工复核。
- `applications`：按进程名分类，例如 `steam.exe`、`excel.exe`。
- `window_keywords`：按窗口标题分类。浏览器打开“淘宝”“天猫”等页面时，即使进程是 Chrome/Edge，也会被记为 `shopping`。
- `evidence.screenshot_on_anomaly`：是否在异常触发时截图，默认关闭。
- `evidence.max_screenshots_per_day`：每日截图上限，避免大量占用磁盘。

## 记录内容

每次从一个前台程序切换到另一个程序，会写入一条 `FOREGROUND_SESSION`，包含程序名、路径、窗口标题、开始时间、结束时间和持续秒数。因此淘宝窗口每次打开、切换离开，都会形成可追踪的访问记录。

每日汇总文件 `data/summary-YYYY-MM-DD.json` 包含：

- `effectiveWorkSeconds`：被归类为工作软件的实际前台时长；
- `gameSeconds`：游戏前台时长；
- `nonWorkSeconds`：游戏、购物、娱乐、远程控制合计时长；
- `categorySeconds`：各分类汇总；
- `reviewApps`：超过复核阈值的程序。

详细事件在 `data/events-YYYY-MM-DD.jsonl`。异常事件为 `ANOMALY_DETECTED`。
到达配置的下班时间后，程序还会写入一条 `DAILY_SUMMARY_READY`，方便后台或定时任务读取当天汇总。

## 截图取证

如需测试截图，先确认公司已告知员工并设置合适的保存权限，然后在 `config.json` 中改为：

```json
"evidence": {
  "screenshot_on_anomaly": true,
  "max_screenshots_per_day": 20
}
```

截图只保存在本机 `data/screenshots/日期/`，事件中记录文件路径和 SHA-256 哈希，不会自动上传。截图会在独立子进程中执行，优先使用 mss，失败后再尝试 Pillow，避免截图库异常影响监控主程序。截图失败会记录 `SCREENSHOT_FAILED` 事件，进程和时长统计仍会继续。启用截图时需要安装 Pillow 和 mss；不启用时仍可正常统计程序和时长。
当前版本以交互式桌面程序运行；如果以后封装成 Windows 服务，服务处于 Session 0 时可能无法抓取用户桌面截图，需要保留一个可见的桌面代理进程。
远程桌面窗口关闭、切换用户、锁屏或程序运行在非交互式会话时，Windows 通常会拒绝桌面截图；这属于系统限制，不是阈值判断失效。应先用 `--capture-test` 验证当前会话，再开启异常截图。

汇总文件另外包含 `sessionCount`、`anomalyCount`、`idleSeconds` 和 `screenshotsSaved`，便于临近下班时直接展示当天统计。

## 边界

原型不读取键盘内容、剪贴板、录音或聊天数据库，也不采集浏览器完整网址。窗口标题只能作为页面分类线索；正式接入后台前，应增加登录鉴权、传输加密、访问审计、保留期限和人工复核流程。
