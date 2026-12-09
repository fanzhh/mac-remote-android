# Changelog

All notable changes to **GlassPort** are documented in this file.

- Package ID: `com.fanzhh.glassport`
- Author: `fanzhh@gmail.com`
- License: MIT License (100% Free & Open Source)
- Support (PayPal): `fanzhh@gmail.com`

## [0.1.0] - 2026-12-09

> 首个公开发布版本 `0.1.0`（`versionCode = 1`，包名 `com.fanzhh.glassport`）。

### 品牌与发布工程
- 正式命名为 **GlassPort**，配备全新磨砂玻璃传送门 Android 自适应图标（`mipmap-mdpi`～`xxxhdpi` + `512px`/`1024px` 高清资源）。
- 正式启用包名 `com.fanzhh.glassport`、R8 Release 压缩与签名构建支持及 GitHub Actions 自动测试/发布工作流。
- 以 **MIT 协议完全免费开源**发布，移除试用限制与收费墙，在设置页内置自愿「请作者喝杯咖啡（PayPal）」支持与 GitHub 开源入口。
- 新增 5 国语言国际化支持（English / 中文 / 日本語 / 한국어 / العربية RTL），自动跟随系统并支持应用内即时切换。
- 设置页内置版本号、作者信息（`fanzhh@gmail.com`）与版本日志查看器。

### 交互与显示体验
- **新建 Mac 默认启用独立虚拟显示器**：自动匹配手机屏幕比例，老版本 macOS / 非 Mac 主机或纯 VNC 密码登录时自动无缝回退为镜像物理屏，并支持在会话内「显示与清晰度」面板一键切换虚拟屏 ↔ 物理屏。
- **默认触控板模式 + 拖拽视觉反馈**：支持单指长按 0.35 秒轻微震动锁定左键拖拽，也支持按住底部紧凑半透明左键拖拽；按住左键期间光标切换为醒目的带光环四向拖拽图标。
- **Mac 真实光标同步与智能弹键盘**：支持 RFB RichCursor（`-239`）同步 macOS 原生光标形状（窗口边缘缩放箭头、手形、文本 `I` 形光标），并在检测到文本光标单击时自动弹出系统键盘（设置中可随时开关）。
- **极简菜单重设计**：右侧控制栏精简为 5 颗无重复按钮（常驻控制/键盘/放大 + 展开显示/更多），直触模式收进「更多」菜单，添加主机页将备用地址/端口/VNC 密码/SSH/观察模式折叠至「高级选项」，移除多余调试选项。
- 直板手机防密集优化：
  - 虚拟显示器新增 **Retina HiDPI 2x** 清晰模式（遵循 macOS 仅支持 1x/2x 且逻辑 ≥ `800×600` 的协议规范，放大后字体锐利）。
  - 新增按主机记忆的 **阅读放大倍率（1.0x / 1.6x / 2.0x）**，配合触控板光标边缘自动跟随平移。
- 支持系统输入法在空草稿状态下直接透传退格键与回车键至远程 Mac。
- 新增按主机记住偏好设置（交互模式、画质档位、手动分辨率、HiDPI 2x、默认放大倍率）。
- 新增单主机主/备地址配置与自动优选（局域网主地址优先，不可达时自动切换备用地址如 Tailscale），以及断线静默自动重连（最多重试 3 次，保留输入草稿）。

### 双向剪贴板与性能稳定性
- **全链路双向剪贴板同步**：
  - 手机 → Mac：监听 `onWindowFocusChanged` 与连接完成事件，解决 Android 10+ 后台剪贴板读取限制；开启 SSH 时优先走独立带外 `pbcopy` 通道（完整支持中文与多行文本），未开 SSH 时自动走 RFB 剪贴板。
  - Mac → 手机：SSH 模式下复用带外常驻 `pbpaste` 通道定时拉取，免 SSH 虚拟屏模式下支持 Apple `0x0b`/`0x1f` 拉取与 `⌘C`/右键拷贝自动拉取，并在右侧剪贴板菜单提供手动同步与一键粘贴入口。
  - 引入基于 `ClipDescription.timestamp` 的独立双向状态机，彻底消除焦点切换导致的手机旧内容反手覆盖 Mac 剪贴板问题。
- **虚拟显示器支持免 SSH 直连**：在局域网或已自带 WireGuard 加密的 Tailscale 网络下，可关闭 SSH 隧道直连虚拟显示器，消除双重加密与 TCP-over-TCP 拥塞。
- **键鼠低延迟优化**：纯 ASCII 字符即输即发 0ms 防抖、中文 45ms 合并；SSH 优先 Conscrypt 硬件加密 AES-CTR/GCM、开启内外层 `TCP_NODELAY`、转发窗口收敛至 256 KB、粘贴通道独立带外化。
- **32 / 16 位色自适应**：虚拟显示器与标准共享均支持根据网络流畅度动态降/升色深，并严格遵守 macOS `screensharingd` 仅支持 16/32 位色的限制。
