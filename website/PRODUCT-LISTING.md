# GlassPort 收款商品上架资料包（面包多 / 爱发电 / Lemon Squeezy）

> 状态（2026-12-09）：官网 `https://glassport.devlabsapp.com` 已上线，APK 直链可用；
> `buyCnUrl` / `buyGlobalUrl`（`website/config.js`）仍为空，等商品链接回填。
>
> **已定（2026-12-09 虎哥拍板）**：**先只做国内**（面包多 + 爱发电），Lemon Squeezy / Paddle 搁置。
> 平台账号均为零，第一步是注册（需手机号验证码，须虎哥本人操作）；注册登录后由 Alma 接手建品。
> 激活码已生成：`license-keys/cn-early-500.txt`（国内 500 枚）、`license-keys/global-early-500.txt`（海外 500 枚），均在 .gitignore 内，勿提交仓库。

---

## ⚠️ Lemon Squeezy 重大变化（建品前必读）

**Lemon Squeezy 已停止接受新注册，并将于 2027-03-31 关停**（官方文档站横幅原文："Lemon Squeezy is no longer accepting new sign-ups and will shut down on March 31, 2027"）。

- 若**已有账号**：仍可用到关停，但新数字商品生命周期只有 <15 个月，不建议投入。
- 若**没有账号**：无法注册，此路走不通。海外替代见文末「海外收款替代方案」。
- 另：Lemon Squeezy API 只有 Retrieve/List（无 create-product 端点），商品只能在网页后台手动建，无法脚本化。

---

## 一、商品文案（三平台通用，直接复制）

### 商品名（国内）
**GlassPort 永久买断（早鸟 ¥29）** — macOS 远程桌面 Android 客户端 · 激活码自动发货

### 商品简介（国内，约 300 字）

> GlassPort 是一个面向 Android 手机 / 平板的 macOS 远程桌面客户端：通过 macOS 自带的「屏幕共享」连接家中 Mac，**Mac 端零安装、无第三方服务端、无订阅**。
>
> - Apple 账户（ARD）与 VNC 密码双认证，SSH 隧道加密
> - 独立虚拟显示器 + Retina HiDPI 2x，直板手机右侧一键放大 + 光标边缘跟随
> - 触控板 / 直接点按双模式，外接键盘完整键位映射
> - 中英双向剪贴板同步、画中画、断线自动重连
> - 局域网 / Tailscale 免 SSH 直连
>
> **购买后获得 16 位永久激活码一枚**（一码一机，可离线激活）。首次连上 Mac 后享 14 天全功能免费试用；买断后终身免费更新。无广告、无订阅、无云端账号。
>
> 下载与文档：https://glassport.devlabsapp.com
> 退款条款：https://glassport.devlabsapp.com/terms.html
> 隐私政策：https://glassport.devlabsapp.com/privacy.html

### 商品名（海外）
**GlassPort Lifetime License (Early Bird $6.99)** — macOS Screen Sharing client for Android

### 商品简介（海外，EN）

> GlassPort is a macOS remote desktop client for Android phones/tablets. Connects to your Mac's built-in Screen Sharing — **zero install on the Mac, no third-party server, no subscription**.
>
> - Apple account (ARD) & VNC password auth, SSH tunnel support
> - Native Virtual Display + Retina HiDPI 2x, one-tap zoom with cursor-follow
> - Trackpad / direct-tap modes, full external keyboard mapping
> - Two-way clipboard sync (CJK input), Picture-in-Picture, auto-reconnect
> - Direct LAN/Tailscale mode — no double encryption
>
> **One license key per purchase** (offline activation, single device). 14-day full-feature free trial starts on your first Mac connection. Lifetime updates, no ads, no cloud account.
>
> Download & docs: https://glassport.devlabsapp.com
> Refund policy: https://glassport.devlabsapp.com/terms.html
> Privacy: https://glassport.devlabsapp.com/privacy.html

### 价格口径（与 `website/config.js` 一致）

| 市场 | 早鸟价（前 500 枚） | 常价 |
| --- | --- | --- |
| 国内 | ¥29 | ¥49 |
| 海外 | $6.99 | $9.99 |

### 发货 / 激活说明（买家必读，随商品附言）

> 付款后系统自动发出激活码。打开 GlassPort → 设置 → 输入激活码，离线即可完成买断。
> 换机可解绑重激活（每码限 1 台在线设备）。如遇问题邮件联系：fanzhh@gmail.com

---

## 二、面包多（mianbaoduo.com）上架步骤

前提：已有面包多商家账号并完成实名/收款配置。

1. 后台新建商品 → 类型选**虚拟商品 / 自动发货**。
2. 粘贴上文商品名与简介；价格 **¥29**（早鸟）。
3. 发货方式选**卡密自动发货**，批量导入 `license-keys/cn-early-500.txt`（500 枚，一行一码）。
4. 附言粘贴「发货 / 激活说明」。
5. 上架后取商品页 URL → 回填 `website/config.js` 的 `buyCnUrl` → 重新部署 Pages。

> 注：面包多若不支持批量卡密导入，则改用「付款后自动回复文本」形态发码，或改接第三方发卡平台（虎皮椒/独角数卡）。

## 三、爱发电（afdian.com）上架步骤

前提：已有爱发电创作者账号。

1. 创作者后台 → 商品管理 → 新建**实体/虚拟商品**。
2. 粘贴商品名与简介；价格 **¥29**。
3. 爱发电原生无批量卡密池；常用做法二选一：
   - **自动回复文案**里给「下载页 + 邮件领码」指引（买家发邮件、人工回码）；
   - 商品描述直接放激活码列表的**兑换链接**（需独角数卡等自建发卡承接，爱发电只做收款入口）。
4. 上架后取商品页 URL → 回填 `buyCnUrl`。

## 四、Lemon Squeezy（仅当已有账号）

1. Dashboard → Products → New product，名称用海外文案，价格 **$6.99**。
2. Product → License keys → 添加自定义 License keys，导入 `license-keys/global-early-500.txt`。
3. 取 checkout 链接 → 回填 `buyGlobalUrl`。

## 五、海外收款替代方案（Lemon Squeezy 无法注册时）

| 方案 | 性质 | 说明 |
| --- | --- | --- |
| **Paddle** | MoR（同 Lemon Squeezy） | DEPLOY.md 原备选；审核同样要看官网/terms/privacy，本站已备齐 |
| Gumroad | 平台抽成 | 上手最快，个人可注册，无中国内地结算，需外币收款渠道 |
| Stripe Payment Links | 自收款 | 需 Stripe 账号（内地身份难开）；配合手动/邮件发码 |
| 先只做国内 | — | 面包多+爱发电先跑通，海外等有外币收款渠道再上 |

---

## 六、商品图（可选，1200×630）

`assets/glassport-icon-512.png` 可直接当商品头图；如需横幅图，用官网落地页截图或另行生成。
