# GlassPort 官网上线与发卡接入清单（Step 2）

`website/` 是纯静态站点（零构建依赖），包含中英双语落地页（`index.html`）、隐私政策（`privacy.html`）与买断退款条款（`terms.html`），可直接用于 **Cloudflare Pages** 免费托管以及 **Lemon Squeezy / Paddle / 面包多 / 爱发电 / Google Play** 商户审核。

---

## 1. 批量生成首批早鸟激活码（本地离线，零泄露风险）

在项目根目录执行（生成的文件位于已被 `.gitignore` 忽略的 `license-keys/` 目录）：

```bash
# 生成 500 枚早鸟买断码（国内面包多 / 爱发电导入用）
./tools/keygen.sh batch 500 GP26CN E license-keys/cn-early-500.txt

# 生成 500 枚早鸟买断码（海外 Lemon Squeezy 导入用）
./tools/keygen.sh batch 500 GP26GL E license-keys/global-early-500.txt
```

- **国内（面包多 / 爱发电）**：创建商品「GlassPort 永久买断（早鸟 ¥29）」，选择「卡密 / 激活码自动发货」，直接粘贴导入 `license-keys/cn-early-500.txt`。
- **海外（Lemon Squeezy / Paddle）**：创建一次性商品「GlassPort Lifetime License ($6.99 Early Bird)」，导入 `license-keys/global-early-500.txt` 或开启自定义 License 列表；商户审核页填你的官网 URL、`privacy.html` 与 `terms.html`。

---

## 2. 上传正式 APK 与填写收款链接

1. **托管 APK 下载直链**（二选一）：
   - 建一个**公开**的发布仓（如 `fanzhh/glassport-releases`，**不要放源码**），发布 `v0.1.0` Release 并上传 `app/build/outputs/apk/release/app-release.apk`（`5.2 MB`）；
   - 已直接托管在 Cloudflare Pages：`https://glassport.devlabsapp.com/downloads/glassport-0.1.0.apk`（`5.2 MB`，全球 CDN）。
2. **更新官网配置** `website/config.js`：
   - 填入 `apkUrl`、`buyCnUrl`（面包多/爱发电商品页）、`buyGlobalUrl`（Lemon Squeezy 结账页）。
3. **同步更新 App 内购码链接** `app/src/main/java/com/fanzhh/screenport/AppMeta.kt`：
   - 填入 `PURCHASE_URL_CN` 与 `PURCHASE_URL_GLOBAL`，重新运行 `./gradlew :app:assembleRelease` 即可让 App 内「买断」按钮直达收款页。

---

## 3. 1 分钟部署到 Cloudflare Pages（免费不限流量）

### 方式 A：CLI 一行部署（最快）

```bash
npx wrangler pages deploy website --project-name glassport
```

### 方式 B：Cloudflare Dashboard 直接拖拽

1. 打开 Cloudflare Dashboard → **Workers & Pages** → **Create** → **Pages** → **Upload assets**；
2. 项目名填 `glassport`，直接拖入整个 `website/` 文件夹；
3. 已绑定自定义域名 `https://glassport.devlabsapp.com/`，自动签发并续期 HTTPS 证书。

---

## 4. 冷启动发布文案模板（拿到链接后即可直接发）

### 国内（V2EX 分享创造 / 即刻 / 小红书 / 酷安）
> **标题**：做了一个 Mac 端零安装的 Android 远控工具 GlassPort：原生虚拟屏 + HiDPI 2x + 双向剪贴板
>
> **正文**：平时出门经常要拿安卓手机连家里的 Mac mini 看 AI 任务和终端，试了一圈要么要在 Mac 装常驻代理（还天天弹窗要年费），要么老 VNC 不支持虚拟屏和中文剪贴板。于是自己撸了一个直连 macOS 原生「屏幕共享」的 Android 客户端 **GlassPort**：
> - Mac 端零安装，直接走系统自带「屏幕共享」（Apple 账户 ARD 认证）
> - 支持 Apple 独立虚拟显示器 + Retina HiDPI 2x，直板手机也专门做了右侧一键放大 + 光标边缘跟随 + 底部紧凑半透明左右键
> - 局域网 / Tailscale 支持免 SSH 直连，主备地址自动切换、断线自动重连、中英双向剪贴板自动同步
> - 首次连上 Mac 起算 **14 天全功能免费试用**，早鸟一次性买断 ¥29（无订阅、离线激活），欢迎大家拍砖！

### 海外（Reddit `r/macmini` / `r/Tailscale` / `r/GalaxyFold` / X）
> **Title**: I built GlassPort — "Screens 5 for Android" with native macOS Virtual Display (HiDPI 2x), zero Mac server install & Tailscale direct mode
>
> **Body**: If you run a headless Mac mini over Tailscale and carry an Android phone/foldable, you know there hasn't been a clean Android client for Apple's native Screen Sharing (`RFB 003.889`). I built **GlassPort** (5.2 MB, local-first, zero cloud relay):
> - Native Apple Screen Sharing & Virtual Display with 2x Retina HiDPI (no daemon installed on Mac)
> - Phone-first touchpad mode, compact translucent L/R buttons (with hold-to-drag), and one-tap cursor-follow zoom
> - Direct LAN/Tailscale mode (no double SSH encryption), automatic primary/fallback failover, and two-way UTF-8 clipboard sync
> - 14-day full-feature free trial (starts on your first Mac connection), one-time $6.99 early-bird lifetime license (no subscriptions). Would love feedback!
