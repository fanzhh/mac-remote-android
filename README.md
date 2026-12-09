<p align="center">
  <img src="assets/glassport-icon-512.png" alt="GlassPort" width="112" />
</p>

# GlassPort

**100% Free & Open Source (MIT)** Android client for macOS built-in Screen Sharing — zero Mac server install, default phone-fitted **Apple Virtual Display + Retina HiDPI 2x**, precision touchpad & mouse L/R icons, silent two-way clipboard, low-latency LAN/Tailscale direct mode, and **5-language UI (English, 中文, 日本語, 한국어, العربية RTL)**.

GlassPort 是一个完全免费、MIT 开源的 Android 控 Mac 客户端：直连 macOS 系统自带「屏幕共享」，Mac 端零安装，默认启用手机比例独立虚拟显示器与 Retina HiDPI 2x、触控板与底部鼠标左右键、无感双向剪贴板、免 SSH 直连（Tailscale/局域网）与 SSH 隧道、外接键盘、画中画及 5 国语言界面。

- Website / Download: https://glassport.devlabsapp.com/
- Package ID: `com.fanzhh.glassport`
- Version: `0.1.0` (`versionCode = 1`, see [CHANGELOG.md](CHANGELOG.md))
- License: **MIT License** (100% free & open source, no ads, no tracking)
- Author: `fanzhh@gmail.com`
- Support / Buy Me a Coffee (PayPal): [☕ Buy Me a Coffee via PayPal](https://www.paypal.com/cgi-bin/webscr?cmd=_xclick&business=fanzhh%40gmail.com&item_name=Buy+the+GlassPort+author+a+coffee&currency_code=USD&no_shipping=1) (`fanzhh@gmail.com`)
- Min Android: Android 8.0 (API 26), Target API 35
- Stack: Kotlin + Jetpack Compose (Material 3) + custom RFB client + sshj

## 功能

| 能力 | 状态 | 说明 |
| --- | --- | --- |
| macOS 屏幕共享（RFB/ARD） | 支持 | RFB 3.3 / 3.7 / 3.8；Raw、CopyRect、DesktopSize、ZRLE 编码 |
| Apple 账户认证 | 支持 | 安全类型 30（DH + MD5 + AES-128-ECB），与 libvncclient 的 `HandleARDAuth` 线格式一致 |
| VNC 密码认证 | 支持 | 经典 16 字节 DES challenge/response |
| 无认证 | 支持 | 仅限明确允许的服务器 |
| SSH 加密隧道 | 支持 | 密码 / 私钥认证，本地端口转发；主机指纹 TOFU 固定 |
| Bonjour 自动发现 | 支持 | `_rfb._tcp.`，也支持手动输入地址 / 端口；启动时不自动扫描 |
| 主机在线检测 | 支持 | 启动与手动刷新时并行 TCP 探测已存主机；不可达主机灰显，长按仍可打开配置 |
| 触控板模式 | 支持 | 单指移动光标、轻点左键、双指点按右键、双指滚动、捏合缩放 |
| 直接点按模式 | 支持 | 点击即远端点击，拖动即按下拖动；双指滚动 / 右键 |
| 屏幕适配 / 缩放平移 | 支持 | 适合屏幕、放大、缩小；画布内手势平移 |
| 屏幕键盘工具条 | 支持 | 调用系统输入法直接输入；键盘上方吸附条提供 ⌃⌥⌘⇧、Esc/Tab/方向/⌫/⏎、快捷键面板，可收起 |
| 中文输入通道 | 支持 | 默认经 SSH 会话写 Mac 剪贴板；可为每台主机改用屏幕共享连接内的 RFB 剪贴板（实验） |
| 外接硬件键盘 | 支持 | 完整键位映射、修饰键引用计数；不拦截系统级组合键 |
| 文本输入（含中文） | 支持 | 系统输入法确认的文本直接送入 Mac 焦点；中文与表情整段粘贴，按设置选择通道 |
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

前往 [Releases](../../releases) 下载最新签名 APK 安装，或使用 ADB：

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

### 从源码构建

要求：

- JDK 17 或更高（本项目在 JDK 21 下构建）
- Android SDK Platform 35、Build-Tools 35.0.0
- Gradle 由 wrapper 自动下载（8.10.2）

```bash
# 在项目根目录创建 local.properties，指向本机 SDK
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

### Release 正式签名配置

在项目根目录创建 `keystore.properties`（已被 `.gitignore` 忽略，切勿提交到仓库）：

```properties
storeFile=/absolute/path/to/glassport-release.jks
storePassword=your_store_password
keyAlias=glassport
keyPassword=your_key_password
```

也可通过环境变量 `GLASSPORT_KEYSTORE_PATH`、`GLASSPORT_KEYSTORE_PASSWORD`、`GLASSPORT_KEY_ALIAS`、`GLASSPORT_KEY_PASSWORD` 传入（GitHub Actions 自动发布支持在仓库 Secrets 中配置 `GLASSPORT_KEYSTORE_BASE64` 及上述三个密码/别名）。

产物：
- Release（R8 压缩优化）：`app/build/outputs/apk/release/app-release.apk`
- Debug：`app/build/outputs/apk/debug/app-debug.apk`

## 使用

1. 打开应用，首次进入“附近电脑”会请求“附近设备”（Android 13+）或“位置信息”（Android 12 及以下）权限，用于 Bonjour 发现。
2. 在列表中点选 Mac，或点“添加电脑”手动填写地址 / 端口。
3. 选择认证方式：
   - **自动**：有 Mac 用户名和密码时优先 Apple 认证（类型 30），否则尝试 VNC 密码；
   - **Mac 账户**：本地账户短名称 + 登录密码；
   - **VNC 密码**：仅密码；
   - **无认证**：服务器允许时。
4. 需要跨公网或不受信任网络时，打开 **SSH 隧道**，填写 SSH 主机 / 端口 / 用户，并选择密码或私钥（支持从文件导入）。
5. 连接后默认进入**触控板模式**，底部常驻半透明**鼠标左键 / 右键**（支持点按与按住拖拽），右侧常驻**系统键盘**按钮。展开右侧控制栏，可切换直接操作、观察模式、缩放、刷新或画中画。
6. 先移动光标或点选 Mac 上的编辑区，再点击右侧常驻的系统键盘图标打开输入法。输入法确认的文本会直接送入 Mac 当前焦点；键盘上方出现控制键吸附条（Esc/Tab/方向/⌫/⏎ 与 ⌃⌥⌘⇧），可随时收起。空草稿状态下直接按输入法退格/回车也可透传至 Mac。默认即时发送，点“暂存”可先编辑整段草稿，再点“发送”。键盘弹出时，远程画面保持原比例平移，把最后一次点按的位置放到可视区中央；收起键盘后恢复。断线或发送失败时草稿会保留，重连后可继续编辑或发送。中文与表情默认经独立带外 SSH 剪贴板通道发送，也可在电脑配置的“中文输入通道”中改用 RFB 剪贴板（实验）。

### 手机显示与连接速率

远程画面会等比适配手机窗口。屏幕上的接收速率显示会话正在接收的数据量，静止画面下可能接近零。标准屏幕共享沿用 Mac 帧缓冲尺寸，手机端缩放只影响显示。

**Mac 虚拟显示器（实验）**可单独调整远程会话的渲染尺寸与 Retina HiDPI 2x 清晰度，Mac 实体屏幕保留当前显示模式。使用 Mac 登录账户连接即可在电脑配置中独立开启虚拟显示器：局域网或 Tailscale（已 WireGuard 加密）下可关闭 SSH 免双重加密直连以进一步降低延迟；公网裸连请同时开启 SSH 隧道。默认从最低带宽档起步，并根据活跃画面在多档间动态调整，也支持在「显示与清晰度」弹窗中切换 **Retina HiDPI 2x** 与 **默认阅读放大倍率（1.0x / 1.6x / 2.0x）** 以改善直板手机文字密集问题。实际尺寸以 Mac 的协商结果为准。

### 网络与多地址

同一台 Mac 可以保存多条记录：在家里填局域网地址（如 `192.168.1.20:5900`），外出时填 Tailscale 地址（如 `100.x.y.z:5900`）或公网转发地址。应用在启动和手动刷新时会并行探测已存主机的端口，局域网地址约 0.8 秒、其他地址约 2.5 秒超时，并在主机行标出“在线 / 离线”。离线主机灰显、点击不会发起连接，长按仍可打开配置查看或修改；点在线的那条记录即可。

选择哪个地址由你决定，应用不会自动改写主机配置，也不会在启动时做 Bonjour 扫描。若手机与 Mac 之间只能经 Tailscale DERP 中继（没有直连路径），SSH 每次往返可能需要数秒甚至十几秒，画面帧间隔也会明显变长；这属于网络路径问题，不是应用逻辑。尽量让两端走同一局域网或有直连打洞的路径，延迟会显著下降。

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

Copyright © 2026 fanzhh（`fanzhh@gmail.com`）。保留所有权利，详见 [LICENSE](LICENSE)。macOS、Apple Remote Desktop 为 Apple Inc. 的商标。
