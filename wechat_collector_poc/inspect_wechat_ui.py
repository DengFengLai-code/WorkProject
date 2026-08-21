"""只检查微信窗口的控件树，不读取聊天数据库，也不复制聊天内容。"""

from __future__ import annotations

import json
from datetime import datetime
from pathlib import Path

from pywinauto import Desktop


ROOT = Path(__file__).resolve().parent
DATA_DIR = ROOT / "data"
DATA_DIR.mkdir(exist_ok=True)


def main() -> None:
    windows = []
    for window in Desktop(backend="uia").windows():
        title = window.window_text().strip()
        if title:
            windows.append(
                {
                    "title": title,
                    "class_name": window.class_name(),
                    "handle": window.handle,
                    "control_type": window.element_info.control_type,
                }
            )

    matches = [item for item in windows if "微信" in item["title"] or "WeChat" in item["title"]]
    if not matches:
        print("没有找到微信窗口，请先启动并登录电脑微信。")
        print("当前可见窗口：")
        for item in windows:
            print(f"- {item['title']} [{item['control_type']}] class={item['class_name']}")
        return

    print("找到微信窗口：")
    for index, item in enumerate(matches, start=1):
        print(f"{index}. {item['title']} handle={item['handle']} class={item['class_name']}")

    selected = matches[0]
    window = Desktop(backend="uia").window(handle=selected["handle"])
    output = DATA_DIR / f"wechat_controls_{datetime.now():%Y%m%d_%H%M%S}.txt"
    window.print_control_identifiers(depth=5, filename=str(output))

    (DATA_DIR / "wechat_windows.json").write_text(
        json.dumps(matches, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    print(f"控件树已保存到：{output}")


if __name__ == "__main__":
    main()
