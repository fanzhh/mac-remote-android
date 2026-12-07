#!/usr/bin/env python3
"""Run against a disposable Android emulator with the debug APK installed.

Usage: python3 tests/session-ui-e2e.py emulator-5554
The fixture replaces only ScreenPort's data on the selected emulator.
"""

import json
import os
from pathlib import Path
import re
import socket
import struct
import subprocess
import sys
import threading
import time
import xml.etree.ElementTree as ET


PACKAGE = "com.fanzhh.screenport"
ADB = Path(os.environ.get("ANDROID_HOME", Path.home() / "Library/Android/sdk")) / "platform-tools/adb"
SERIAL = sys.argv[1] if len(sys.argv) == 2 else ""
if not re.fullmatch(r"emulator-\d+", SERIAL):
    sys.exit("Specify a disposable Android emulator serial (emulator-NNNN).")


def adb(*args, **kwargs):
    return subprocess.run([str(ADB), "-s", SERIAL, *args], check=True, timeout=15, **kwargs)


def nodes():
    dump = adb("exec-out", "uiautomator", "dump", "/dev/tty", capture_output=True).stdout.decode()
    return list(ET.fromstring(re.search(r"<hierarchy.*</hierarchy>", dump, re.S)[0]).iter("node"))


def find(label):
    return next((node for node in nodes() if label in (node.get("text"), node.get("content-desc"))), None)


def tap(label):
    for _ in range(4):
        screen = nodes()
        node = next((item for item in screen if label in (item.get("text"), item.get("content-desc"))), None)
        if node is not None:
            break
    assert node is not None, (label, [n.get("text") or n.get("content-desc") for n in screen])
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))


def screenshot():
    raw = adb("exec-out", "screencap", capture_output=True).stdout
    width, height, pixel_format = struct.unpack_from("<III", raw)
    assert pixel_format in (1, 2), f"Unexpected screenshot format: {pixel_format}"
    pixels = memoryview(raw)[-width * height * 4:]
    return width, height, pixels


def has_ring(frame, x, y, right=False):
    width, _, pixels = frame
    for row in range(y - 80, y + 81):
        for col in range(x - 80, x + 81):
            i = (row * width + col) * 4
            red, green, blue = pixels[i:i + 3]
            if right and red - blue > 65 and red - green > 30:
                return True
            if not right and blue - red > 65 and green - red > 45:
                return True
    return False


def verify_click_feedback(pointer_events):
    baseline = screenshot()
    x, y = baseline[0] * 2 // 5, baseline[1] // 2
    assert not has_ring(baseline, x, y)
    assert not has_ring(baseline, x, y, right=True)
    adb("shell", "input", "tap", str(x), str(y))
    assert has_ring(screenshot(), x, y), "No left-click ring near the tapped point"
    time.sleep(0.5)
    assert not has_ring(screenshot(), x, y), "Left-click ring did not clear"
    adb("shell", "input", "tap", str(x), str(y))
    assert has_ring(screenshot(), x, y), "Another tap at the same point did not replay the ring"
    tap("展开控制栏")
    tap("指针控制")
    tap("右键")
    assert has_ring(screenshot(), x, y, right=True), "No right-click ring near the cursor"
    presses = [(mask, px, py) for mask, px, py in pointer_events if mask]
    assert [mask for mask, _, _ in presses] == [1, 1, 4], presses
    assert len({(px, py) for _, px, py in presses}) == 1, presses
    print("PASS: left/right click rings appear at the click, clear and replay; RFB receives both buttons", flush=True)


def await_text_frame():
    deadline = time.monotonic() + 2
    while time.monotonic() < deadline:
        width, height, pixels = screenshot()
        i = ((height // 2) * width + width // 2) * 4
        red, green, blue = pixels[i:i + 3]
        if green > 180 and green - max(red, blue) > 100:
            return
    raise AssertionError("The framebuffer did not show the host's update after text input")


def serve(listener, keypresses, pointer_events, update_requests):
    connection, _ = listener.accept()
    with connection, connection.makefile("rb") as request:
        connection.sendall(b"RFB 003.008\n")
        assert request.read(12) == b"RFB 003.008\n"
        connection.sendall(b"\x01\x01")
        assert request.read(1) == b"\x01"
        connection.sendall(bytes(4))
        assert request.read(1)
        name = b"ScreenPort E2E"
        pixel_format = struct.pack(">BBBBHHHBBB3x", 32, 24, 0, 1, 255, 255, 255, 16, 8, 0)
        connection.sendall(struct.pack(">HH", 800, 600) + pixel_format + struct.pack(">I", len(name)) + name)
        incremental_pending = False
        text_changed = False
        while message := request.read(1):
            match message[0]:
                case 0:
                    request.read(19)
                case 2:
                    count = struct.unpack(">xH", request.read(3))[0]
                    request.read(count * 4)
                case 3:
                    incremental = bool(request.read(9)[0])
                    update_requests.append(incremental)
                    if incremental:
                        incremental_pending = True
                    else:
                        rect = struct.pack(">HHHHi", 0, 0, 800, 600, 0)
                        connection.sendall(b"\x00\x00\x00\x01" + rect + b"\x60\x70\x80\x00" * (800 * 600))
                case 4:
                    down, keysym = struct.unpack(">B2xI", request.read(7))
                    if down:
                        keypresses.append(keysym)
                    elif keysym == ord("o"):
                        text_changed = True
                case 5:
                    pointer_events.append(struct.unpack(">BHH", request.read(5)))
                case 6:
                    length = struct.unpack(">3xI", request.read(7))[0]
                    request.read(length)
                case unknown:
                    raise AssertionError(f"Unexpected RFB message {unknown}")
            if text_changed and incremental_pending:
                rect = struct.pack(">HHHHi", 350, 250, 100, 100, 0)
                connection.sendall(b"\x00\x00\x00\x01" + rect + b"\x4b\xe1\x28\x00" * (100 * 100))
                text_changed = False
                incremental_pending = False


def main():
    with socket.socket() as listener:
        listener.bind(("127.0.0.1", 0))
        listener.listen()
        port = listener.getsockname()[1]
        keypresses = []
        pointer_events = []
        update_requests = []
        threading.Thread(target=serve, args=(listener, keypresses, pointer_events, update_requests), daemon=True).start()
        target = f"tcp:{port}"
        adb("reverse", target, target)
        try:
            adb("shell", "am", "force-stop", PACKAGE)
            sdk = int(adb("shell", "getprop", "ro.build.version.sdk", capture_output=True).stdout)
            permission = "NEARBY_WIFI_DEVICES" if sdk >= 33 else "ACCESS_FINE_LOCATION"
            adb("shell", "pm", "grant", PACKAGE, f"android.permission.{permission}")
            host = {"id": "screenport-e2e", "name": "ScreenPort E2E", "host": "127.0.0.1", "port": port, "authMode": "NONE"}
            preferences = f'<map><string name="hosts_v1">{json.dumps([host])}</string><boolean name="clipboard_sync" value="false" /></map>'
            adb("shell", "run-as", PACKAGE, "mkdir", "-p", "shared_prefs")
            adb("shell", "-T", f"run-as {PACKAGE} sh -c 'cat > shared_prefs/screenport.xml'", input=preferences.encode())
            adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")
            assert find("扫描") is not None, "Startup should leave scanning off even when permission is granted"
            tap("扫描")
            tap("停止")
            assert find("扫描") is not None, "Manual discovery should stop on request"
            print("PASS: startup leaves discovery off and manual scanning still works", flush=True)
            tap("ScreenPort E2E")
            if find("连接") is not None:
                tap("连接")
            if find("Got it") is not None:
                tap("Got it")
            assert find("展开控制栏") is not None
            assert update_requests.count(False) == 1, "Unexpected full-frame polling during the session"
            assert True in update_requests, "The client did not request incremental framebuffer updates"
            verify_click_feedback(pointer_events)
            tap("展开控制栏")
            tap("系统键盘")
            assert find("输入并发送到 Mac") is not None
            ime = adb("shell", "dumpsys", "input_method", capture_output=True).stdout.decode()
            assert re.search(r"mInputShown=true", ime), "Android IME did not show"
            print("PASS: keyboard opens with an active text editor", flush=True)
            adb("shell", "input", "text", "hello")
            tap("发送")
            deadline = time.monotonic() + 3
            while len(keypresses) < 5 and time.monotonic() < deadline:
                time.sleep(0.05)
            assert keypresses == list(map(ord, "hello")), keypresses
            await_text_frame()
            assert update_requests.count(False) == 1, "Text update triggered an unnecessary full-frame request"
            print("PASS: text reaches the host and the client renders the incremental update", flush=True)
            tap("控制键")
            assert find("Esc") is not None, "Control keys are unreachable"
            tap("收起键盘")
            tap("展开控制栏")
            tap("更多")
            tap("分辨率")
            assert find("当前画面 800 × 600") is not None
            assert find("调整主机分辨率需要在连接配置中启用 SSH 隧道。") is not None
            assert find("Mac 分辨率跟随手机") is None
            print("PASS: resolution dialog shows actual size and direct-connection limitation", flush=True)
        finally:
            adb("shell", "am", "force-stop", PACKAGE)
            adb("reverse", "--remove", target)


if __name__ == "__main__":
    main()
