"""Windows foreground application and idle-time monitoring prototype.

The collector intentionally stores process/window metadata and durations. Screenshots
are optional evidence captures, disabled unless explicitly enabled in config.json.
It does not capture keystrokes, clipboard contents, audio, or chat DBs.
"""

from __future__ import annotations

import ctypes
import ctypes.wintypes as wintypes
import hashlib
import json
import os
import re
import subprocess
import sys
import time
import uuid
from collections import defaultdict
from dataclasses import dataclass
from datetime import datetime, time as dt_time
from pathlib import Path
from typing import Any


ROOT = Path(__file__).resolve().parent
CONFIG_PATH = ROOT / "config.json"
DATA_DIR = ROOT / "data"


# 作用：获取当前时间，并转换成带时区的 ISO 格式字符串，便于写入日志和数据库。
def now_iso() -> str:
    return datetime.now().astimezone().isoformat(timespec="seconds")


# 作用：读取 monitor_agent/config.json；第一次运行时生成配置模板并提示用户修改。
def load_config() -> dict[str, Any]:
    # 第一次启动时复制一份示例配置，避免把员工编号和设备编号直接写死在代码里。
    # 程序会主动退出，等你修改 config.json 后再启动，防止误用 demo 配置。
    if not CONFIG_PATH.exists():
        source = ROOT / "config.example.json"
        CONFIG_PATH.write_text(source.read_text(encoding="utf-8"), encoding="utf-8")
        print(f"已生成配置文件：{CONFIG_PATH}")
        raise SystemExit("请先按实际员工和设备修改 config.json，再重新运行。")
    return json.loads(CONFIG_PATH.read_text(encoding="utf-8"))


# 作用：把字符串转换成适合当作文件名的形式，避免特殊字符造成文件写入失败。
def safe_filename(value: str) -> str:
    return re.sub(r"[^A-Za-z0-9_.-]+", "_", value)


# 作用：使用 mss 截取当前桌面，优先覆盖多显示器和高 DPI 桌面环境。
def capture_with_mss(output_path: Path) -> None:
    from mss import MSS
    from PIL import Image

    with MSS() as screen:
        # monitors[0] 是覆盖全部显示器的虚拟屏幕；只有一个显示器时也同样可用。
        monitor = screen.monitors[0]
        shot = screen.grab(monitor)
        image = Image.frombytes("RGB", shot.size, shot.rgb)
        image.save(output_path, format="PNG")


# 作用：使用 Pillow 截取桌面，作为 mss 不可用时的兼容后备方案。
def capture_with_pillow(output_path: Path) -> None:
    from PIL import ImageGrab

    # all_screens=True 可以覆盖多显示器；旧版本 Pillow 不支持时退回默认参数。
    try:
        image = ImageGrab.grab(all_screens=True)
    except TypeError:
        image = ImageGrab.grab()
    image.save(output_path, format="PNG")


# 作用：在独立 Python 子进程中执行一次桌面截图，隔离原生截图库的崩溃风险。
def capture_worker(output_path: Path) -> None:
    output_path.parent.mkdir(parents=True, exist_ok=True)
    errors: list[str] = []

    # mss 通常更适合多显示器；失败后再尝试 Pillow，而不是让监控主循环退出。
    try:
        capture_with_mss(output_path)
        return
    except ImportError as exc:
        errors.append(f"mss/Pillow 未安装：{exc}")
    except Exception as exc:
        errors.append(f"mss 截图失败：{exc}")

    try:
        capture_with_pillow(output_path)
        return
    except ImportError as exc:
        errors.append(f"Pillow 未安装：{exc}")
    except Exception as exc:
        errors.append(f"Pillow 截图失败：{exc}")

    # 由父进程读取 stderr 并写入异常事件；这里返回明确的退出码，
    # 不再输出长 traceback，也不会影响父进程继续采集进程和时长。
    raise RuntimeError("；".join(errors) + "。请确认程序运行在已登录且未锁屏的 Windows 桌面会话中。")


class WindowsForeground:
    """Windows 系统接口封装。

    这里不读取键盘内容，也不读取剪贴板，只使用 Windows 提供的窗口、进程
    和“最后一次输入时间”信息。这样可以知道员工当前正在使用什么程序，
    以及这个程序在前台停留了多久。
    """

    class LASTINPUTINFO(ctypes.Structure):
        _fields_ = [("cbSize", wintypes.UINT), ("dwTime", wintypes.DWORD)]

    PROCESS_QUERY_LIMITED_INFORMATION = 0x1000

    # 作用：初始化 Windows API 的 DLL 和函数参数类型，后续所有系统采集都使用这些接口。
    def __init__(self) -> None:
        if sys.platform != "win32":
            raise RuntimeError("此原型只能在 Windows 上运行")
        # user32 负责窗口和输入状态；kernel32 负责进程句柄和进程路径。
        self.user32 = ctypes.WinDLL("user32", use_last_error=True)
        self.kernel32 = ctypes.WinDLL("kernel32", use_last_error=True)
        self.user32.GetForegroundWindow.restype = wintypes.HWND
        self.user32.GetWindowTextLengthW.argtypes = [wintypes.HWND]
        self.user32.GetWindowTextW.argtypes = [wintypes.HWND, wintypes.LPWSTR, ctypes.c_int]
        self.user32.GetWindowThreadProcessId.argtypes = [wintypes.HWND, ctypes.POINTER(wintypes.DWORD)]
        self.user32.GetLastInputInfo.argtypes = [ctypes.POINTER(self.LASTINPUTINFO)]
        self.kernel32.GetTickCount64.restype = ctypes.c_ulonglong
        self.kernel32.OpenProcess.argtypes = [wintypes.DWORD, wintypes.BOOL, wintypes.DWORD]
        self.kernel32.OpenProcess.restype = wintypes.HANDLE
        self.kernel32.QueryFullProcessImageNameW.argtypes = [wintypes.HANDLE, wintypes.DWORD, wintypes.LPWSTR, ctypes.POINTER(wintypes.DWORD)]
        self.kernel32.CloseHandle.argtypes = [wintypes.HANDLE]

    # 作用：返回鼠标或键盘最后一次操作距现在的秒数，用于判断员工是否长时间离开电脑。
    def idle_seconds(self) -> float:
        # GetLastInputInfo 返回鼠标或键盘最后一次输入的系统时间。
        # 用当前系统 tick 减去它，就能估算员工多久没有操作电脑。
        info = self.LASTINPUTINFO(ctypes.sizeof(self.LASTINPUTINFO))
        if not self.user32.GetLastInputInfo(ctypes.byref(info)):
            return 0.0
        tick_ms = self.kernel32.GetTickCount64()
        return max(0.0, (tick_ms - info.dwTime) / 1000.0)

    # 作用：读取当前最前面的窗口，并返回窗口标题、进程 ID、进程名和程序路径。
    def foreground(self) -> dict[str, Any]:
        # GetForegroundWindow 只能返回当前最前面的窗口句柄，
        # 再通过 GetWindowThreadProcessId 找到这个窗口属于哪个进程。
        hwnd = self.user32.GetForegroundWindow()
        if not hwnd:
            return {"hwnd": 0, "pid": 0, "process": "", "path": "", "window_title": ""}
        title_length = self.user32.GetWindowTextLengthW(hwnd)
        title_buffer = ctypes.create_unicode_buffer(title_length + 1)
        self.user32.GetWindowTextW(hwnd, title_buffer, title_length + 1)
        pid = wintypes.DWORD(0)
        self.user32.GetWindowThreadProcessId(hwnd, ctypes.byref(pid))
        path = self.process_path(pid.value)
        return {
            "hwnd": int(hwnd),
            "pid": int(pid.value),
            "process": Path(path).name if path else "unknown",
            "path": path,
            "window_title": title_buffer.value[:300],
        }

    # 作用：根据 Windows 进程 ID 查询可执行文件的完整路径，例如 C:\\Games\\steam.exe。
    def process_path(self, pid: int) -> str:
        # 通过 PID 查询可执行文件路径，例如 C:\Games\Steam\steam.exe。
        # 某些系统进程没有权限读取路径，此时返回空字符串即可，不影响采集。
        if not pid:
            return ""
        handle = self.kernel32.OpenProcess(self.PROCESS_QUERY_LIMITED_INFORMATION, False, pid)
        if not handle:
            return ""
        try:
            size = wintypes.DWORD(32768)
            buffer = ctypes.create_unicode_buffer(size.value)
            if self.kernel32.QueryFullProcessImageNameW(handle, 0, buffer, ctypes.byref(size)):
                return buffer.value
            return ""
        finally:
            self.kernel32.CloseHandle(handle)


@dataclass
class Session:
    # 一次连续的“前台使用会话”。例如从打开 Steam 到切换回 Excel，
    # 就是一条 session。累计时长按采样间隔逐次累加，避免重复计算。
    key: str
    category: str
    process: str
    path: str
    window_title: str
    started_at: str
    started_epoch: float
    accumulated_seconds: float = 0.0
    notified_suspect: bool = False


class Collector:
    # 作用：创建采集器，保存配置并初始化当前会话、每日统计和本地数据目录。
    def __init__(self, config: dict[str, Any]) -> None:
        self.config = config
        self.win = WindowsForeground()
        self.session: Session | None = None
        self.last_sample = time.monotonic()
        self.daily_seconds: dict[str, float] = defaultdict(float)
        self.events: list[dict[str, Any]] = []
        self.day = datetime.now().date().isoformat()
        self.screenshot_count = 0
        self.anomaly_count = 0
        self.session_count = 0
        self.idle_total_seconds = 0.0
        self.daily_summary_emitted = False
        DATA_DIR.mkdir(exist_ok=True)

    # 作用：返回两次采样之间等待的秒数，最小限制为 1 秒，避免轮询过于频繁。
    @property
    def interval(self) -> float:
        return max(1.0, float(self.config.get("poll_interval_seconds", 2)))

    # 作用：根据进程名和窗口标题，把当前程序归类为工作、游戏、购物、娱乐等类型。
    def category_for(self, process: str, window_title: str = "") -> str:
        # 软件分类来自 config.json，而不是写死在程序里。
        # 以后增加新软件只需要改配置并重启客户端，不需要改代码。
        process_lower = process.lower()
        title_lower = window_title.lower()
        # 先检查窗口标题。这样 Chrome/Edge 打开淘宝时，
        # 不会因为浏览器属于 work 白名单而被误算成普通工作时长。
        for category, keywords in self.config.get("window_keywords", {}).items():
            if any(str(keyword).lower() in title_lower for keyword in keywords):
                return category
        for category, names in self.config.get("applications", {}).items():
            if any(process_lower == str(name).lower() for name in names):
                return category
        return "unknown"

    # 作用：判断当前时间是否处于配置的工作时间内，非工作时间不触发工作异常规则。
    def in_work_hours(self) -> bool:
        # 只有在配置的工作时间内才触发“非工作行为”异常。
        # 例如晚上员工在家使用游戏，不会被算进工作时间异常。
        rules = self.config.get("work_hours", {})
        if not rules.get("enabled", True):
            return True
        current = datetime.now().time()
        start = dt_time.fromisoformat(str(rules.get("start", "09:00")))
        end = dt_time.fromisoformat(str(rules.get("end", "18:00")))
        return start <= current <= end

    # 作用：判断是否已经到达配置的下班时间，用于触发一次“今日汇总已就绪”事件。
    def after_workday_end(self) -> bool:
        rules = self.config.get("work_hours", {})
        if not rules.get("enabled", True):
            return False
        end = dt_time.fromisoformat(str(rules.get("end", "18:00")))
        return datetime.now().time() >= end

    # 作用：创建统一格式的事件对象，自动补充员工、设备、时间和采集器版本信息。
    def make_event(self, event_type: str, **extra: Any) -> dict[str, Any]:
        # 所有事件统一带上员工、设备、时间和采集器版本，
        # 后面接入 Java 后端时可以直接作为接口 JSON 上传。
        event = {
            "eventId": str(uuid.uuid4()),
            "employeeId": self.config.get("employee_id", "unknown"),
            "deviceId": self.config.get("device_id", "unknown"),
            "eventType": event_type,
            "occurredAt": now_iso(),
            "source": "windows-agent",
            "agentVersion": "0.1.0",
        }
        event.update(extra)
        return event

    # 作用：把一条事件追加到内存列表和当天的 JSONL 文件中，保证每行都是一条独立记录。
    def append_event(self, event: dict[str, Any]) -> None:
        # 使用 JSON Lines 格式：一行一条事件。
        # 即使电脑突然断电，之前已经写入的事件也不会影响后续数据读取。
        self.events.append(event)
        path = DATA_DIR / f"events-{self.day}.jsonl"
        with path.open("a", encoding="utf-8") as stream:
            stream.write(json.dumps(event, ensure_ascii=False) + "\n")

    # 作用：异常触发时按配置截取当前屏幕，并返回本地路径和文件哈希。
    def capture_screenshot(self, event_id: str) -> dict[str, Any] | None:
        evidence_config = self.config.get("evidence", {})
        if not evidence_config.get("screenshot_on_anomaly", False):
            return None
        max_per_day = int(evidence_config.get("max_screenshots_per_day", 20))
        if self.screenshot_count >= max_per_day:
            return {"status": "SKIPPED", "reason": "达到每日截图上限"}
        try:
            folder = DATA_DIR / "screenshots" / self.day
            folder.mkdir(parents=True, exist_ok=True)
            filename = f"{safe_filename(datetime.now().strftime('%H%M%S'))}_{event_id}.png"
            path = folder / filename
            completed = subprocess.run(
                [sys.executable, str(ROOT / "agent.py"), "--capture-worker", str(path)],
                capture_output=True,
                text=True,
                timeout=20,
                check=False,
            )
            if completed.returncode != 0 or not path.exists():
                detail = (completed.stderr or completed.stdout or "截图子进程未生成文件").strip()
                raise RuntimeError(detail)
            digest = hashlib.sha256(path.read_bytes()).hexdigest()
            self.screenshot_count += 1
            print(f"[取证] 已保存异常截图：{path}")
            return {"status": "SAVED", "path": str(path), "sha256": digest}
        except ImportError:
            result = {
                "status": "FAILED",
                "reason": f"当前解释器未安装 Pillow：{sys.executable}；请使用该解释器执行 -m pip install Pillow",
            }
            print(f"[取证失败] {result['reason']}")
            return result
        except Exception as exc:
            result = {
                "status": "FAILED",
                "reason": str(exc),
                "hint": "请确认程序运行在已登录且未锁屏的 Windows 桌面会话中；远程桌面断开后通常无法抓取桌面。",
            }
            print(f"[取证失败] {result['reason']}")
            return result

    # 作用：结束当前前台使用会话，并保存程序名称、窗口标题、开始时间和累计时长。
    def close_session(self, end_epoch: float, reason: str) -> None:
        # 当前台窗口改变、员工长时间无操作或客户端停止时，
        # 结束上一条会话并写入一条完整的前台使用记录。
        if not self.session:
            return
        # Active time is accumulated once per sample in ``sample``.  Do not
        # add end_epoch-started_epoch here or a session would be counted twice.
        event = self.make_event(
            "FOREGROUND_SESSION",
            application=self.session.process,
            category=self.session.category,
            windowTitle=self.session.window_title,
            path=self.session.path,
            startTime=self.session.started_at,
            endTime=now_iso(),
            durationSeconds=round(self.session.accumulated_seconds, 1),
            endReason=reason,
            workHours=self.in_work_hours(),
        )
        self.append_event(event)
        self.session_count += 1
        print(f"[结束] {self.session.process} | {self.session.category} | {self.session.accumulated_seconds:.0f} 秒 | {reason}")
        self.session = None

    # 作用：执行一次采样，识别当前窗口、更新时长、判断异常并写入心跳和汇总数据。
    def sample(self) -> None:
        # 这是采集器的核心循环，每隔 poll_interval_seconds 执行一次：
        # 1. 读取前台窗口和进程
        # 2. 判断是否空闲
        # 3. 继续当前会话或关闭旧会话、创建新会话
        # 4. 按异常规则判断是否需要生成异常事件
        # 5. 更新本地汇总文件
        current_epoch = time.time()
        delta = max(0.0, time.monotonic() - self.last_sample)
        self.last_sample = time.monotonic()
        if datetime.now().date().isoformat() != self.day:
            self.write_summary()
            self.day = datetime.now().date().isoformat()
            self.events.clear()
            self.daily_seconds.clear()
            self.screenshot_count = 0
            self.anomaly_count = 0
            self.session_count = 0
            self.idle_total_seconds = 0.0
            self.daily_summary_emitted = False

        # 当前前台窗口的进程名、路径和窗口标题都来自 Windows API。  获取窗口id和属于哪些进程
        foreground = self.win.foreground()
        idle = self.win.idle_seconds()
        process = foreground["process"]
        category = self.category_for(process, foreground["window_title"])
        # 员工长时间没有鼠标键盘操作时暂停计时，避免把离开电脑的时间
        # 错误算成游戏或其他软件的使用时长。
        paused = idle >= float(self.config.get("idle_pause_seconds", 120))
        key = f"{process.lower()}|{category}"

        if self.session and self.session.key == key and not paused:
            # 前台程序没有变化，说明仍在同一个使用会话中，
            # 只把本次采样间隔加入累计时长。
            self.session.accumulated_seconds += delta
            self.daily_seconds[key] += delta
            # 例如游戏前台连续超过 300 秒，才从普通记录升级为疑似异常。
            # “打开过一次”不会立即触发异常，减少误报。
            suspect_after = float(self.config.get("rules", {}).get("suspect_foreground_seconds", 300))
            if category in {"game", "shopping", "entertainment", "remote_control"} and self.session.accumulated_seconds >= suspect_after and not self.session.notified_suspect and self.in_work_hours():
                self.session.notified_suspect = True
                self.anomaly_count += 1
                print(f"[异常] {process} 前台已持续 {self.session.accumulated_seconds:.0f} 秒：疑似非工作行为")
                anomaly = self.make_event(
                    "ANOMALY_DETECTED",
                    severity="SUSPECTED",
                    application=process,
                    category=category,
                    windowTitle=foreground["window_title"],
                    durationSeconds=round(self.session.accumulated_seconds, 1),
                    reason=f"非工作软件前台持续超过 {int(suspect_after)} 秒",
                )
                evidence = self.capture_screenshot(anomaly["eventId"])
                if evidence:
                    anomaly["evidence"] = evidence
                self.append_event(anomaly)
                if evidence and evidence.get("status") == "FAILED":
                    # 截图失败只是证据缺失，不应中断进程识别和时长统计。
                    self.append_event(self.make_event(
                        "SCREENSHOT_FAILED",
                        relatedEventId=anomaly["eventId"],
                        application=process,
                        reason=evidence.get("reason", "未知截图错误"),
                    ))
        else:
            # 窗口切换、程序改变或进入空闲状态，都结束上一条会话。
            if self.session:
                self.close_session(current_epoch, "idle_or_window_changed")
            if process and not paused:
                self.session = Session(
                    key=key,
                    category=category,
                    process=process,
                    path=foreground["path"],
                    window_title=foreground["window_title"],
                    started_at=now_iso(),
                    started_epoch=current_epoch,
                )
                print(f"[前台] {process} | {category} | {foreground['window_title'][:80]}")

        if paused:
            # 空闲本身也记录下来，后面可以和日报、业绩做关联分析。
            self.idle_total_seconds += delta
            self.append_event(self.make_event("IDLE_SAMPLE", idleSeconds=round(idle, 1), foreground=foreground))

        # 每约 30 秒写一条心跳，用于判断客户端是否还在运行。
        if int(time.time()) % 30 < self.interval:
            self.append_event(self.make_event("HEARTBEAT", idleSeconds=round(idle, 1), foreground=foreground))

        self.write_summary()
        if self.after_workday_end() and not self.daily_summary_emitted:
            self.daily_summary_emitted = True
            summary_file = DATA_DIR / f"summary-{self.day}.json"
            self.append_event(self.make_event("DAILY_SUMMARY_READY", summaryFile=str(summary_file)))
            print(f"[汇总] 今日统计已生成：{summary_file}")

    # 作用：把当天各程序和各行为类别的累计时长写入 summary JSON 文件。
    def write_summary(self) -> None:
        # 汇总文件适合后台快速读取；详细过程仍保存在 events-日期.jsonl 中。
        review_seconds = float(self.config.get("rules", {}).get("review_daily_seconds", 1200))
        category_seconds: dict[str, float] = defaultdict(float)
        for key, seconds in self.daily_seconds.items():
            category_seconds[key.rsplit("|", 1)[-1]] += seconds
        non_work_categories = {"game", "shopping", "entertainment", "remote_control"}
        summary = {
            "employeeId": self.config.get("employee_id"),
            "deviceId": self.config.get("device_id"),
            "date": self.day,
            "generatedAt": now_iso(),
            "foregroundSecondsByApp": {key: round(value, 1) for key, value in sorted(self.daily_seconds.items())},
            "categorySeconds": {key: round(value, 1) for key, value in sorted(category_seconds.items())},
            "effectiveWorkSeconds": round(category_seconds.get("work", 0.0), 1),
            "gameSeconds": round(category_seconds.get("game", 0.0), 1),
            "nonWorkSeconds": round(sum(category_seconds.get(key, 0.0) for key in non_work_categories), 1),
            "reviewApps": [key for key, value in self.daily_seconds.items() if value >= review_seconds and any(tag in key for tag in non_work_categories)],
            "sessionCount": self.session_count,
            "anomalyCount": self.anomaly_count,
            "idleSeconds": round(self.idle_total_seconds, 1),
            "screenshotsSaved": self.screenshot_count,
        }
        (DATA_DIR / f"summary-{self.day}.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")

    # 作用：持续运行采集循环，直到用户按 Ctrl+C；停止前会先保存最后一条会话记录。
    def run(self) -> None:
        # 原型采用前台运行，方便测试时看到程序切换和异常提示。
        # 确认稳定后，再封装成 Windows 服务或开机自启动程序。
        print("Windows 异常行为检测原型已启动，按 Ctrl+C 停止。")
        print(f"Python：{sys.executable}")
        print(f"员工：{self.config.get('employee_id')} 设备：{self.config.get('device_id')}")
        print(f"数据目录：{DATA_DIR}")
        evidence = self.config.get("evidence", {})
        rules = self.config.get("rules", {})
        print(f"异常截图：{'已开启' if evidence.get('screenshot_on_anomaly', False) else '已关闭'}；触发阈值：{rules.get('suspect_foreground_seconds', 300)} 秒")
        try:
            while True:
                self.sample()
                time.sleep(self.interval)
        except KeyboardInterrupt:
            self.close_session(time.time(), "agent_stopped")
            self.write_summary()
            print("已停止，事件已保存到 data 目录。")


# 作用：单独测试当前 Windows 桌面截图接口，不需要等待异常阈值。
def capture_test(collector: Collector) -> None:
    result = collector.capture_screenshot(f"manual-{uuid.uuid4()}")
    print(json.dumps(result or {"status": "DISABLED", "reason": "配置未开启截图"}, ensure_ascii=False, indent=2))


# 作用：打印当前前台窗口和分类结果，帮助确认软件名称是否配置正确。
def diagnose(collector: Collector) -> None:
    foreground = collector.win.foreground()
    result = {
        **foreground,
        "category": collector.category_for(foreground["process"], foreground["window_title"]),
        "screenshotEnabled": collector.config.get("evidence", {}).get("screenshot_on_anomaly", False),
        "suspectForegroundSeconds": collector.config.get("rules", {}).get("suspect_foreground_seconds", 300),
    }
    print(json.dumps(result, ensure_ascii=False, indent=2))


# 作用：显示可用的命令行参数，方便第一次运行和排查截图问题。
def print_help() -> None:
    print(
        "用法：\n"
        "  agent.py                 启动持续监控\n"
        "  agent.py --diagnose     打印当前前台进程、窗口标题和分类\n"
        "  agent.py --capture-test  立即测试一次截图，不等待异常阈值\n"
        "  agent.py --help         显示此帮助"
    )


# 作用：程序入口，检查运行平台、读取配置并启动 Collector 主循环。
def main() -> None:
    if sys.platform != "win32":
        raise SystemExit("请在 Windows 员工电脑上运行此原型。")
    if "--help" in sys.argv or "-h" in sys.argv:
        print_help()
        return
    if "--capture-worker" in sys.argv:
        index = sys.argv.index("--capture-worker")
        if index + 1 >= len(sys.argv):
            raise SystemExit("--capture-worker 缺少输出文件路径")
        try:
            capture_worker(Path(sys.argv[index + 1]))
        except Exception as exc:
            # 截图子进程只返回简短错误；父进程会把它写入 SCREENSHOT_FAILED 事件，
            # 主监控循环仍然继续运行，不会因为桌面锁定或远程桌面断开而退出。
            print(f"截图失败：{exc}", file=sys.stderr)
            raise SystemExit(2)
        return
    collector = Collector(load_config())
    if "--capture-test" in sys.argv:
        capture_test(collector)
        return
    if "--diagnose" in sys.argv:
        diagnose(collector)
        return
    collector.run()


if __name__ == "__main__":
    main()
