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


def wait_find(label, seconds=5):
    deadline = time.monotonic() + seconds
    node = find(label)
    while node is None and time.monotonic() < deadline:
        time.sleep(0.2)
        node = find(label)
    return node


def tap(label, capture=False):
    for _ in range(4):
        screen = nodes()
        node = next((item for item in screen if label in (item.get("text"), item.get("content-desc"))), None)
        if node is not None:
            break
    assert node is not None, (label, [n.get("text") or n.get("content-desc") for n in screen])
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
    x, y = (left + right) // 2, (top + bottom) // 2
    if capture:
        return screenshot(after_tap=(x, y))
    adb("shell", "input", "tap", str(x), str(y))


def screenshot(after_tap=None):
    command = "screencap"
    if after_tap is not None:
        x, y = after_tap
        command = f"input tap {x} {y} && sleep 0.06 && screencap"
    raw = adb("exec-out", command, capture_output=True).stdout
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
    assert has_ring(screenshot(after_tap=(x, y)), x, y), "No left-click ring near the tapped point"
    time.sleep(0.5)
    assert not has_ring(screenshot(), x, y), "Left-click ring did not clear"
    assert has_ring(screenshot(after_tap=(x, y)), x, y), "Another tap at the same point did not replay the ring"
    tap("展开控制栏")
    tap("指针控制")
    assert has_ring(tap("右键", capture=True), x, y, right=True), "No right-click ring near the cursor"
    presses = [(mask, px, py) for mask, px, py in pointer_events if mask]
    assert [mask for mask, _, _ in presses] == [1, 1, 4], presses
    assert len({(px, py) for _, px, py in presses}) == 1, presses
    print("PASS: left/right click rings appear at the click, clear and replay; RFB receives both buttons", flush=True)


def has_text_marker(frame):
    width, height, pixels = frame
    i = ((height // 2) * width + width // 2) * 4
    red, green, blue = pixels[i:i + 3]
    return green > 180 and green - max(red, blue) > 100


def await_text_frame():
    deadline = time.monotonic() + 2
    while time.monotonic() < deadline:
        if has_text_marker(screenshot()):
            return
    raise AssertionError("The framebuffer did not show the host's update after text input")


def verify_viewport_pan(pointer_events):
    tap("展开控制栏")
    tap("指针控制")
    tap("直接操作模式")
    tap("缩放")
    for _ in range(6):
        tap("放大")
    tap("缩放")
    tap("收起控制栏")
    before = screenshot()
    assert has_text_marker(before), "Zoom should keep the desktop center in view"
    width, height, _ = before
    x = str(width // 3)
    event_start = len(pointer_events)
    adb("shell", "input", "swipe", x, str(height // 8), x, str(height * 7 // 8), "700")
    assert not has_text_marker(screenshot()), "Moving the cursor to the lower edge did not pan the desktop"
    assert any(y >= 590 for _, _, y in pointer_events[event_start:]), "Cursor did not reach the remote edge"
    assert all(mask == 0 for mask, _, _ in pointer_events[event_start:]), "Edge pan sent remote scroll events"
    print("PASS: zoomed desktop follows the touchpad cursor vertically without host scroll events", flush=True)


CHINESE_SAMPLE = "远程输入测试"


def verify_chinese_send(observed_input):
    tap("输入并发送到 Mac")
    adb("shell", "input", "keyevent", "KEYCODE_PASTE")
    assert find(CHINESE_SAMPLE) is not None, "Android editor did not receive the fixture's Chinese text"
    start = len(observed_input)
    tap("发送")
    deadline = time.monotonic() + 3
    while len(observed_input) < start + 5 and time.monotonic() < deadline:
        time.sleep(0.05)
    messages = observed_input[start:]
    assert messages[0] == ("clipboard", CHINESE_SAMPLE), messages
    keys = messages[1:]
    assert keys[1:3] == [(1, ord("v")), (0, ord("v"))], keys
    assert keys[0][0] == 1 and keys[3] == (0, keys[0][1]), keys
    assert find(CHINESE_SAMPLE) is None, "Sent Chinese draft should clear"
    print("PASS: Chinese text stays intact on the wire and paste follows the clipboard write", flush=True)


def verify_draft_recovery(connections, keypresses):
    baseline = len(keypresses)
    tap("展开控制栏")
    tap("系统键盘")
    adb("shell", "input", "text", "draft")
    connections[-1].shutdown(socket.SHUT_RDWR)
    assert wait_find("重试", 10) is not None, "Dropping the host connection did not surface the retry overlay"
    tap("重试")
    assert wait_find("展开控制栏", 20) is not None, "The session did not reconnect after retry"
    tap("展开控制栏")
    tap("系统键盘")
    assert find("draft") is not None, "The unsent draft was lost across the disconnect"
    tap("发送")
    deadline = time.monotonic() + 3
    while len(keypresses) < baseline + 5 and time.monotonic() < deadline:
        time.sleep(0.05)
    assert keypresses[baseline:] == list(map(ord, "draft")), keypresses[baseline:]
    deadline = time.monotonic() + 2
    while find("draft") is not None and time.monotonic() < deadline:
        time.sleep(0.05)
    assert find("draft") is None, "The draft field did not clear after the host accepted the text"
    print("PASS: drafts survive a dropped host, retry delivers them, and the field clears only after delivery", flush=True)


def serve(listener, keypresses, pointer_events, update_requests, observed_input, connections):
    while True:
        connection, _ = listener.accept()
        connections.append(connection)
        try:
            serve_connection(connection, keypresses, pointer_events, update_requests, observed_input)
        except OSError:
            pass
        finally:
            try:
                connection.close()
            except OSError:
                pass


def serve_connection(connection, keypresses, pointer_events, update_requests, observed_input):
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
                    observed_input.append((down, keysym))
                    if down:
                        keypresses.append(keysym)
                    elif keysym == ord("o"):
                        text_changed = True
                case 5:
                    pointer_events.append(struct.unpack(">BHH", request.read(5)))
                case 6:
                    length = struct.unpack(">3xI", request.read(7))[0]
                    observed_input.append(("clipboard", request.read(length).decode()))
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
        observed_input = []
        connections = []
        threading.Thread(target=serve, args=(listener, keypresses, pointer_events, update_requests, observed_input, connections), daemon=True).start()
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
            width, height, pixels = screenshot()
            letterbox = ((height // 8) * width + width // 2) * 4
            assert max(pixels[letterbox:letterbox + 3]) < 10, "Unused viewport area is too bright"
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
            tap("关闭")
            verify_viewport_pan(pointer_events)
            verify_draft_recovery(connections, keypresses)
        finally:
            adb("shell", "am", "force-stop", PACKAGE)
            adb("reverse", "--remove", target)


if __name__ == "__main__":
    main()
