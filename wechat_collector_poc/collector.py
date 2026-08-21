from __future__ import annotations

import csv
import json
import re
import tkinter as tk
from dataclasses import asdict, dataclass
from datetime import date, datetime
from pathlib import Path
from tkinter import filedialog, messagebox, ttk


ROOT = Path(__file__).resolve().parent
DATA_DIR = ROOT / "data"
DATA_DIR.mkdir(exist_ok=True)


@dataclass
class ChatRecord:
    employee: str
    customer: str
    chat_date: str
    message_count: int
    outgoing_count: int
    incoming_count: int
    first_time: str
    last_time: str
    summary: str
    raw_text: str
    created_at: str


TIME_RE = re.compile(r"(?<!\d)(\d{1,2}:\d{2})(?!\d)")


def parse_clipboard(text: str) -> dict[str, object]:
    lines = [line.strip() for line in text.splitlines() if line.strip()]
    outgoing = sum("[我]" in line or "[本人]" in line for line in lines)
    incoming = sum("[客户]" in line or "[对方]" in line for line in lines)
    times = TIME_RE.findall(text)
    return {
        "message_count": len(lines),
        "outgoing_count": outgoing,
        "incoming_count": incoming,
        "first_time": times[0] if times else "",
        "last_time": times[-1] if times else "",
    }


class CollectorApp:
    def __init__(self, root: tk.Tk) -> None:
        self.root = root
        self.root.title("普通微信跟进采集测试")
        self.root.geometry("920x700")
        self.root.minsize(760, 560)
        self.records: list[ChatRecord] = []
        self.last_stats: dict[str, object] = parse_clipboard("")

        self.employee = tk.StringVar()
        self.customer = tk.StringVar()
        self.chat_date = tk.StringVar(value=date.today().isoformat())
        self.summary = tk.StringVar()
        self.status = tk.StringVar(value="等待从剪贴板读取聊天内容")

        self._build_ui()

    def _build_ui(self) -> None:
        style = ttk.Style()
        try:
            style.theme_use("vista")
        except tk.TclError:
            pass

        container = ttk.Frame(self.root, padding=18)
        container.pack(fill="both", expand=True)

        ttk.Label(container, text="普通微信跟进采集测试", font=("Microsoft YaHei UI", 18, "bold")).pack(anchor="w")
        ttk.Label(
            container,
            text="请先在微信中人工选择并复制需要同步的聊天内容，本工具不会读取微信数据库。",
            foreground="#666666",
        ).pack(anchor="w", pady=(4, 14))

        form = ttk.LabelFrame(container, text="记录信息", padding=12)
        form.pack(fill="x")
        for column in range(6):
            form.columnconfigure(column, weight=1)

        ttk.Label(form, text="员工").grid(row=0, column=0, sticky="w")
        ttk.Entry(form, textvariable=self.employee).grid(row=1, column=0, columnspan=2, sticky="ew", padx=(0, 10))
        ttk.Label(form, text="客户/企业").grid(row=0, column=2, sticky="w")
        ttk.Entry(form, textvariable=self.customer).grid(row=1, column=2, columnspan=2, sticky="ew", padx=(0, 10))
        ttk.Label(form, text="聊天日期").grid(row=0, column=4, sticky="w")
        ttk.Entry(form, textvariable=self.chat_date).grid(row=1, column=4, sticky="ew", padx=(0, 10))
        ttk.Button(form, text="读取剪贴板", command=self.read_clipboard).grid(row=1, column=5, sticky="ew")

        ttk.Label(container, text="聊天内容（只处理你手动复制的内容）").pack(anchor="w", pady=(16, 4))
        text_frame = ttk.Frame(container)
        text_frame.pack(fill="both", expand=True)
        self.chat_text = tk.Text(text_frame, height=15, wrap="word", undo=True, font=("Consolas", 10))
        scrollbar = ttk.Scrollbar(text_frame, orient="vertical", command=self.chat_text.yview)
        self.chat_text.configure(yscrollcommand=scrollbar.set)
        self.chat_text.pack(side="left", fill="both", expand=True)
        scrollbar.pack(side="right", fill="y")

        summary_frame = ttk.Frame(container)
        summary_frame.pack(fill="x", pady=(10, 0))
        ttk.Label(summary_frame, text="跟进摘要").pack(side="left")
        ttk.Entry(summary_frame, textvariable=self.summary).pack(side="left", fill="x", expand=True, padx=(10, 0))

        stats = ttk.LabelFrame(container, text="当前统计", padding=10)
        stats.pack(fill="x", pady=(12, 0))
        self.stats_label = ttk.Label(stats, text="消息 0 条    我发送 0 条    客户发送 0 条    时间范围 —")
        self.stats_label.pack(anchor="w")

        actions = ttk.Frame(container)
        actions.pack(fill="x", pady=(14, 0))
        ttk.Button(actions, text="添加记录", command=self.add_record).pack(side="left")
        ttk.Button(actions, text="导出 JSON", command=self.export_json).pack(side="left", padx=8)
        ttk.Button(actions, text="导出 CSV", command=self.export_csv).pack(side="left")
        ttk.Label(actions, textvariable=self.status, foreground="#55708b").pack(side="right")

    def read_clipboard(self) -> None:
        try:
            text = self.root.clipboard_get()
        except tk.TclError:
            messagebox.showwarning("读取失败", "剪贴板没有可读取的文本，请先在微信中复制聊天内容。")
            return
        self.chat_text.delete("1.0", "end")
        self.chat_text.insert("1.0", text)
        self._refresh_stats(text)
        self.status.set("已读取剪贴板")

    def _refresh_stats(self, text: str) -> None:
        self.last_stats = parse_clipboard(text)
        self.stats_label.configure(
            text=(
                f"消息 {self.last_stats['message_count']} 条    "
                f"我发送 {self.last_stats['outgoing_count']} 条    "
                f"客户发送 {self.last_stats['incoming_count']} 条    "
                f"时间范围 {self.last_stats['first_time'] or '—'} - {self.last_stats['last_time'] or '—'}"
            )
        )

    def add_record(self) -> None:
        raw_text = self.chat_text.get("1.0", "end").strip()
        if not self.employee.get().strip() or not self.customer.get().strip():
            messagebox.showwarning("信息不完整", "请填写员工和客户/企业名称。")
            return
        if not raw_text:
            messagebox.showwarning("没有聊天内容", "请先复制聊天内容，或直接粘贴到文本框。")
            return
        self._refresh_stats(raw_text)
        record = ChatRecord(
            employee=self.employee.get().strip(),
            customer=self.customer.get().strip(),
            chat_date=self.chat_date.get().strip(),
            message_count=int(self.last_stats["message_count"]),
            outgoing_count=int(self.last_stats["outgoing_count"]),
            incoming_count=int(self.last_stats["incoming_count"]),
            first_time=str(self.last_stats["first_time"]),
            last_time=str(self.last_stats["last_time"]),
            summary=self.summary.get().strip(),
            raw_text=raw_text,
            created_at=datetime.now().isoformat(timespec="seconds"),
        )
        self.records.append(record)
        self.status.set(f"已添加 {len(self.records)} 条记录")
        messagebox.showinfo("已添加", "记录已暂存在内存中，导出后才会写入文件。")

    def export_json(self) -> None:
        if not self.records:
            messagebox.showwarning("没有记录", "请先添加至少一条记录。")
            return
        path = filedialog.asksaveasfilename(
            initialdir=str(DATA_DIR),
            initialfile=f"wechat_events_{datetime.now():%Y%m%d_%H%M%S}.json",
            defaultextension=".json",
            filetypes=[("JSON 文件", "*.json")],
        )
        if not path:
            return
        Path(path).write_text(json.dumps([asdict(item) for item in self.records], ensure_ascii=False, indent=2), encoding="utf-8")
        self.status.set(f"已导出 {len(self.records)} 条 JSON")

    def export_csv(self) -> None:
        if not self.records:
            messagebox.showwarning("没有记录", "请先添加至少一条记录。")
            return
        path = filedialog.asksaveasfilename(
            initialdir=str(DATA_DIR),
            initialfile=f"wechat_events_{datetime.now():%Y%m%d_%H%M%S}.csv",
            defaultextension=".csv",
            filetypes=[("CSV 文件", "*.csv")],
        )
        if not path:
            return
        rows = [asdict(item) for item in self.records]
        with Path(path).open("w", newline="", encoding="utf-8-sig") as handle:
            writer = csv.DictWriter(handle, fieldnames=list(rows[0]))
            writer.writeheader()
            writer.writerows(rows)
        self.status.set(f"已导出 {len(self.records)} 条 CSV")


if __name__ == "__main__":
    app_root = tk.Tk()
    CollectorApp(app_root)
    app_root.mainloop()
