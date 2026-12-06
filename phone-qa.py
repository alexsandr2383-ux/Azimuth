#!/usr/bin/env python3
"""Phone QA helper for the Azimut Android app.

Wraps adb so a test agent can snapshot the screen, list controls, tap them by
text/content-description, and collect logcat + the app's own log for a bug report.

Usage (device is auto-detected; override with AZIMUT_SERIAL):
    python tools/phone-qa/phone_qa.py start
    python tools/phone-qa/phone_qa.py snap 01_map
    python tools/phone-qa/phone_qa.py list
    python tools/phone-qa/phone_qa.py tap "Меню"
    python tools/phone-qa/phone_qa.py tapxy 540 1200
    python tools/phone-qa/phone_qa.py back
    python tools/phone-qa/phone_qa.py log 80
    python tools/phone-qa/phone_qa.py state
    python tools/phone-qa/phone_qa.py clean

Artifacts go to build/phone-qa/ (screenshots, ui_*.xml, logcat_*.txt).
"""

import argparse
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")

PKG = "ru.azimut.app"
ADB = os.environ.get(
    "ADB",
    os.path.join(os.environ.get("LOCALAPPDATA", ""), "Android", "Sdk", "platform-tools", "adb.exe"),
)
ROOT = os.path.dirname(os.path.abspath(__file__))
OUT = os.environ.get("QA_OUT", os.path.join(ROOT, "build", "phone-qa"))
APP_LOG = "/sdcard/Android/data/ru.azimut.app/files/NavData/logs/azimut.log"


def serial() -> str:
    s = os.environ.get("AZIMUT_SERIAL")
    if s:
        return s
    out = subprocess.run([ADB, "devices"], capture_output=True).stdout.decode("utf-8", "replace")
    for line in out.splitlines()[1:]:
        if "\tdevice" in line:
            return line.split("\t")[0]
    sys.exit("no adb device: connect the phone or set AZIMUT_SERIAL")


def adb(*args: str, timeout: int = 60) -> subprocess.CompletedProcess:
    return subprocess.run(
        [ADB, "-s", serial(), *args], capture_output=True, timeout=timeout
    )


def shell(cmd: str, timeout: int = 60) -> str:
    return adb("shell", cmd, timeout=timeout).stdout.decode("utf-8", "replace")


def ensure_out() -> None:
    os.makedirs(OUT, exist_ok=True)


def app_pid() -> str:
    return shell(f"pidof {PKG}").strip()


def snapshot(name: str) -> None:
    ensure_out()
    safe = re.sub(r"[^A-Za-z0-9_.-]+", "_", name)
    png = os.path.join(OUT, safe + ".png")
    remote = f"/sdcard/qa_{safe}.png"
    shell(f"screencap -p {remote}")
    adb("pull", remote, png)
    shell(f"rm -f {remote}")

    xml_remote = f"/sdcard/qa_{safe}.xml"
    shell(f"uiautomator dump {xml_remote}")
    xml = os.path.join(OUT, safe + ".xml")
    adb("pull", xml_remote, xml)
    shell(f"rm -f {xml_remote}")

    log_path = os.path.join(OUT, safe + ".log")
    pid = app_pid()
    tail = shell(f"logcat -d -t 250 --pid={pid}") if pid else shell("logcat -d -t 250")
    with open(log_path, "w", encoding="utf-8") as f:
        f.write(tail)
    crashes = [ln for ln in tail.splitlines() if "FATAL EXCEPTION" in ln or "ANR in" in ln]
    print(f"snap {png}")
    print(f"log  {log_path} ({len(tail.splitlines())} lines)")
    if crashes:
        print("!! CRASH/ANR in log:")
        for ln in crashes:
            print("   " + ln)


def load_nodes(xml_path: str) -> list[dict]:
    try:
        tree = ET.parse(xml_path)
    except (OSError, ET.ParseError):
        return []
    nodes = []
    for el in tree.iter("node"):
        a = el.attrib
        if a.get("text") or a.get("content-desc") or a.get("clickable") == "true":
            nodes.append(
                {
                    "text": a.get("text", ""),
                    "desc": a.get("content-desc", ""),
                    "bounds": a.get("bounds", ""),
                    "clickable": a.get("clickable", "false") == "true",
                    "class": a.get("class", ""),
                }
            )
    return nodes


def bounds_center(b: str) -> tuple[int, int] | None:
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b or "")
    if not m:
        return None
    x1, y1, x2, y2 = map(int, m.groups())
    return (x1 + x2) // 2, (y1 + y2) // 2


def latest_xml() -> str:
    ensure_out()
    files = [f for f in os.listdir(OUT) if f.endswith(".xml")]
    if not files:
        latest = os.path.join(OUT, "current.xml")
        remote = "/sdcard/qa_current.xml"
        shell(f"uiautomator dump {remote}")
        adb("pull", remote, latest)
        shell(f"rm -f {remote}")
        return latest
    return os.path.join(OUT, max(files, key=lambda f: os.path.getmtime(os.path.join(OUT, f))))


def list_controls() -> None:
    path = latest_xml()
    nodes = load_nodes(path)
    for n in nodes:
        c = bounds_center(n["bounds"])
        pos = f"{c[0]},{c[1]}" if c else "?"
        click = "click" if n["clickable"] else "     "
        label = n["text"] or n["desc"]
        if not label and n["clickable"]:
            label = "<icon>"
        print(f"{click} {pos:>10}  text={label!r}")


def tap_text(query: str) -> None:
    nodes = load_nodes(latest_xml())
    q = query.strip().lower()
    exact = [n for n in nodes if n["text"].strip().lower() == q or n["desc"].strip().lower() == q]
    part = [
        n
        for n in nodes
        if q in n["text"].strip().lower() or q in n["desc"].strip().lower()
    ]
    for n in exact + part:
        c = bounds_center(n["bounds"])
        if c:
            adb("shell", f"input tap {c[0]} {c[1]}")
            time.sleep(0.7)
            print(f"tap {c[0]},{c[1]}  {n['text'] or n['desc']!r}")
            return
    sys.exit(f"control not found: {query!r}")


def main() -> None:
    p = argparse.ArgumentParser(description="Azimut phone QA helper")
    sub = p.add_subparsers(dest="cmd", required=True)
    s = sub.add_parser("snap")
    s.add_argument("name")
    sub.add_parser("list")
    t = sub.add_parser("tap")
    t.add_argument("text")
    xy = sub.add_parser("tapxy")
    xy.add_argument("x", type=int)
    xy.add_argument("y", type=int)
    sw = sub.add_parser("swipe")
    sw.add_argument("x1", type=int)
    sw.add_argument("y1", type=int)
    sw.add_argument("x2", type=int)
    sw.add_argument("y2", type=int)
    sw.add_argument("ms", type=int, nargs="?", default=400)
    sub.add_parser("back")
    sub.add_parser("home")
    sub.add_parser("start")
    sub.add_parser("stop")
    sub.add_parser("state")
    sub.add_parser("clean")
    lg = sub.add_parser("log")
    lg.add_argument("lines", type=int, nargs="?", default=60)

    a = p.parse_args()
    if a.cmd == "snap":
        snapshot(a.name)
    elif a.cmd == "list":
        list_controls()
    elif a.cmd == "tap":
        tap_text(a.text)
    elif a.cmd == "tapxy":
        adb("shell", f"input tap {a.x} {a.y}")
    elif a.cmd == "swipe":
        adb("shell", f"input swipe {a.x1} {a.y1} {a.x2} {a.y2} {a.ms}")
    elif a.cmd == "back":
        adb("shell", "input keyevent 4")
        time.sleep(0.5)
    elif a.cmd == "home":
        adb("shell", "input keyevent 3")
    elif a.cmd == "start":
        adb("shell", f"am force-stop {PKG}")
        adb("shell", f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1")
        time.sleep(8)
        print("started")
    elif a.cmd == "stop":
        adb("shell", f"am force-stop {PKG}")
        print("stopped")
    elif a.cmd == "state":
        out = shell("dumpsys activity activities | grep topResumedActivity")
        print(out.strip())
    elif a.cmd == "clean":
        shell("rm -f /sdcard/qa_*.png /sdcard/qa_*.xml")
        print("phone temp files removed")
    elif a.cmd == "log":
        print(shell(f"logcat -d -t {a.lines} --pid={app_pid()}"))
        print("--- azimut.log ---")
        print(shell(f"tail -n {a.lines} {APP_LOG}"))


if __name__ == "__main__":
    main()
