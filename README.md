# ScreenPort

ScreenPort 是一个面向 Android 手机 / 平板的 macOS 远程桌面客户端：通过 macOS 自带的“屏幕共享”连接家中的 Mac，支持 Apple 账户认证、SSH 隧道、触控板 / 直接点按、外接键盘、剪贴板同步与画中画。

- 应用包名：`com.fanzhh.screenport`
- 版本：1.0.7（versionCode 8）
- 最低系统：Android 8.0（API 26），目标 API 35
- 技术栈：Kotlin + Jetpack Compose（Material 3）+ 自研 RFB 客户端 + sshj

## 功能

| 能力 | 状态 | 说明 |
| --- | --- | --- |
| macOS 屏幕共享（RFB/ARD） | 支持 | RFB 3.3 / 3.7 / 3.8；Raw、CopyRect、DesktopSize、ZRLE 编码 |
| Apple 账户认证 | 支持 | 安全类型 30（DH + MD5 + AES-128-ECB），与 libvncclient 的 `HandleARDAuth` 线格式一致 |
| VNC 密码认证 | 支持 | 经典 16 字节 DES challenge/response |
| 无认证 | 支持 | 仅限明确允许的服务器 |
| SSH 加密隧道 | 支持 | 密码 / 私钥认证，本地端口转发；主机指纹 TOFU 固定 |
| Bonjour 自动发现 | 支持 | `_rfb._tcp.`，也支持手动输入地址 / 端口 |
| 触控板模式 | 支持 | 单指移动光标、轻点左键、双指点按右键、双指滚动、捏合缩放 |
| 直接点按模式 | 支持 | 点击即远端点击，拖动即按下拖动；双指滚动 / 右键 |
| 屏幕适配 / 缩放平移 | 支持 | 适合屏幕、放大、缩小；画布内手势平移 |
| 屏幕键盘工具条 | 支持 | ⌃⌥⌘⇧ 粘滞、Esc/Tab/方向/⌫/⏎、F1–F12、快捷键面板 |
| 外接硬件键盘 | 支持 | 完整键位映射、修饰键引用计数；不拦截系统级组合键 |
| 文本输入（含中文） | 支持 | Mac 的 SSH 会话通过剪贴板发送文字，保持原文。直连 Mac 时可逐字键入英文 |
| 剪贴板同步 | 支持 | 文本双向同步，可在会话中或设置中开关 |
| 观察模式 | 支持 | 仅观看，不发送鼠标 / 键盘事件 |
| 画中画（PiP） | 支持 | 离开应用自动进入（可关闭），也可手动进入 |
| 保持屏幕常亮 / 沉浸式 | 支持 | 可在设置中开关 |
| 多主机配置管理 | 支持 | 名称、地址、端口、认证方式、SSH、观察模式 |
| 凭据加密存储 | 支持 | Android Keystore AES-GCM，`allowBackup=false` |

暂未实现：文件传输、云同步、快捷指令集成、Tailscale 目录、多显示器切换、音频、图片 / 文件剪贴板、外接鼠标按键与滚轮。

## macOS 准备

1. 打开 **系统设置 → 通用 → 共享 → 屏幕共享**，开启并用 ⓘ 选择允许访问的用户。
2. 使用“Mac 登录账户”认证时，用户名填该 Mac 的**本地账户短名称**，密码填登录密码。
3. 使用“VNC 密码”时，在屏幕共享设置的“电脑设置”中勾选“VNC 显示器可以使用密码控制”并设置密码。
4. 使用 SSH 隧道时，打开 **系统设置 → 通用 → 共享 → 远程登录**。
5. 确保 Mac 防火墙允许“屏幕共享”和“远程登录”，手机与 Mac 处于同一局域网（或可路由的网络）。

> macOS 的屏幕共享端口默认是 **5900/tcp**，SSH 默认是 **22/tcp**。

## 安装与构建

### 直接安装

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

或在手机上允许“安装未知来源应用”后点击 APK 安装。当前交付的是 debug 签名包，适合自用测试；上架或长期分发请自行配置 release 签名。

### 从源码构建

要求：

- JDK 17 或更高（本项目在 JDK 21 下构建）
- Android SDK Platform 35、Build-Tools 35.0.0
- Gradle 由 wrapper 自动下载（8.10.2）

```bash
# 在项目根目录创建 local.properties，指向本机 SDK
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

产物：`app/build/outputs/apk/debug/app-debug.apk`。

## 使用

1. 打开应用，首次进入“附近电脑”会请求“附近设备”（Android 13+）或“位置信息”（Android 12 及以下）权限，用于 Bonjour 发现。
2. 在列表中点选 Mac，或点“添加电脑”手动填写地址 / 端口。
3. 选择认证方式：
   - **自动**：有 Mac 用户名和密码时优先 Apple 认证（类型 30），否则尝试 VNC 密码；
   - **Mac 账户**：本地账户短名称 + 登录密码；
   - **VNC 密码**：仅密码；
   - **无认证**：服务器允许时。
4. 需要跨公网或不受信任网络时，打开 **SSH 隧道**，填写 SSH 主机 / 端口 / 用户，并选择密码或私钥（支持从文件导入）。
5. 连接后默认直接点按。展开右侧控制栏，可切换触控板、观察模式、缩放、刷新或画中画。
6. 先点选 Mac 上的编辑区，再从右侧控制栏打开键盘。点“输入文字”调出系统输入法，点“发送”提交到 Mac。拖动面板顶端手柄可调整位置，点调节图标可设置透明度。系统输入法弹出时，远程画面缩放到剩余可见区域。

### 让 Mac 分辨率跟随手机

**Mac 虚拟显示器（实验）**：在电脑配置中启用 SSH 隧道及此开关，使用 Mac 登录账户连接。ScreenPort 会通过 Apple 的屏幕共享协议请求一个虚拟显示器，随后根据手机窗口宽高发送调整请求。无需安装 `displayplacer`。此模式需要支持虚拟显示器的 Apple 芯片 Mac，兼容性取决于 macOS 版本和主机接受的尺寸。重连前可在电脑配置中关闭此开关，恢复标准连接。

**调整实体显示器**：

1. 在 Mac 上运行 `brew install displayplacer`，并打开 **系统设置 → 通用 → 共享 → 远程登录**。
2. 在 ScreenPort 的电脑配置中启用 **SSH 隧道**，使用已登录 Mac 桌面的账户连接。
3. 连接后，打开右上角会话菜单，勾选 **Mac 分辨率跟随手机**。应用会根据手机窗口的大小和比例，从 Mac 当前显示器支持的模式中选择分辨率，手机旋转后会重新匹配。

此功能适用于单显示器的 Mac。宽高比受 Mac 显示器支持的模式限制，例如没有竖屏模式的显示器仍会使用可用分辨率。ScreenPort 会在第一次调整前记录 Mac 的显示模式，并在会话断开时自动恢复。网络突然中断时，Mac 会在检测到 SSH 连接结束后恢复。

### 手势

| 手势 | 触控板模式 | 直接操作模式 |
| --- | --- | --- |
| 单指移动 | 移动远端光标 | — |
| 单指轻点 | 左键单击 | 在点击位置左键单击 |
| 单指拖动 | — | 按下并拖动 |
| 双指轻点 | 右键单击 | 右键单击 |
| 双指滑动 | 适合屏幕时发送纵向滚轮，放大时平移画面 | 适合屏幕时发送纵向滚轮，放大时平移画面 |
| 双指捏合 | 缩放画面 | 缩放画面 |

## 安全说明

- 主机密码、SSH 密码、私钥和口令均通过 Android Keystore 中的 AES-GCM 密钥加密后写入本地配置；应用禁用了系统备份。
- SSH 主机密钥采用 **TOFU（首次使用即信任）**：首次连接记录 SHA-256 指纹，之后不匹配会中止连接。若确实重装了 Mac，请在主页删除该电脑后重新添加，以重新信任新指纹。
- 标准 RFB 协议本身不加密画面与输入（VNC 密码认证也只保护握手）。在公共 Wi-Fi 或公网上请务必开启 SSH 隧道。
- Apple 认证（类型 30）保护凭据传输，但不加密后续会话，同样建议配合 SSH。

## 已知限制

- 每个会话显示一个桌面。Mac 虚拟显示器为实验功能。
- 未实现文件传输、云同步、快捷指令、Tailscale 目录。
- 剪贴板仅同步文本，不同步图片或文件。
- 无音频。
- 未处理外接鼠标的按键 / 滚轮事件（外接键盘可用）。
- 1.0.7 已在 Android 真机上验证通过 SSH 连接两台启用 Mac 登录账户认证的主机。
- 画中画行为受 Android 系统版本与厂商定制影响。
- 不支持自签名 TLS / 网关中转（本实现直接连接 RFB 或通过 SSH 隧道）。

## 项目结构

```
app/src/main/java/com/fanzhh/screenport/
├── MainActivity.kt            # 入口、画中画生命周期
├── data/                      # 主机配置、Keystore 加密存储
├── net/                       # RFB / SSH 传输、Bonjour 发现
├── protocol/                  # RFB 客户端、ZRLE、VNC DES、X11 keysym
└── ui/                        # Compose：主页、编辑器、会话、设置
```

协议测试位于 `app/src/test/java/com/fanzhh/screenport/protocol/`，覆盖：

- RFB 3.8 握手 / 认证 / SetPixelFormat / 帧更新（含 Raw、CopyRect、DesktopSize）
- Apple ARD 认证（DH、MD5、AES-128-ECB、用户名密码布局）
- ZRLE solid / raw / packed palette / plain RLE / palette RLE
- VNC DES challenge/response
- X11 keysym 映射

## 参考

- RFC 6143 — The Remote Framebuffer Protocol: https://www.rfc-editor.org/rfc/rfc6143.html
- LibVNC `HandleARDAuth`（Apple 认证线格式）: https://github.com/LibVNC/libvncserver/blob/master/src/libvncclient/rfbclient.c
- LibVNC DH / MD5 / AES 实现: https://github.com/LibVNC/libvncserver/blob/master/src/common/crypto_openssl.c
- sshj（SSH 客户端）: https://github.com/hierynomus/sshj
- Android Network Service Discovery: https://developer.android.com/develop/connectivity/wifi/use-nsd
- Android 13 附近 Wi-Fi 设备权限: https://developer.android.com/about/versions/13/features/nearby-wifi-devices-permission

## 许可

本项目为个人远程访问自用实现。macOS、Apple Remote Desktop 为 Apple Inc. 的商标。
