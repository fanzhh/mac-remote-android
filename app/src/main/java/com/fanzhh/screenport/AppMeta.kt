package com.fanzhh.screenport

data class ChangelogRelease(
    val version: String,
    val date: String,
    val highlights: List<String>,
)

object AppMeta {
    const val APP_NAME = "GlassPort"
    const val VERSION_NAME = "0.1.0"
    const val WEBSITE_URL = "https://glassport.devlabsapp.com"
    const val AUTHOR_EMAIL = "fanzhh@gmail.com"
    const val EARLY_BIRD_PRICE_CN = "¥29"
    const val REGULAR_PRICE_CN = "¥49"
    const val EARLY_BIRD_PRICE_GLOBAL = "\$6.99"
    const val REGULAR_PRICE_GLOBAL = "\$9.99"
    /** Fill with your Mianbaoduo / Afdian checkout URL when ready. */
    const val PURCHASE_URL_CN = ""
    /** Fill with your Lemon Squeezy / Paddle checkout URL when ready. */
    const val PURCHASE_URL_GLOBAL = ""

    val CHANGELOG: List<ChangelogRelease> = listOf(
        ChangelogRelease(
            version = "0.1.0",
            date = "2026-12-09",
            highlights = listOf(
                "正式更名为 GlassPort（包名 com.fanzhh.glassport），启用全新磨砂玻璃传送门自适应图标",
                "支持 14 天全功能免费试用（首次成功连接 Mac 起算）与一次性永久买断离线激活（Ed25519 签名校验）",
                "默认启用 Mac 独立虚拟显示器（适配手机比例，主机不支持时自动回退物理屏，会话内支持一键切换）",
                "默认交互为触控板模式，支持长按 0.35 秒震动拖拽与按住左键拖拽光标变化，底部常驻紧凑半透明左右键",
                "支持同步 Mac 真实光标形状（RichCursor），检测到文本光标单击时自动弹出系统键盘（可关闭）",
                "极简重设计：添加主机高级选项默认折叠，会话右侧控制栏精简至 5 颗无重复按钮",
                "直板手机阅读优化：支持虚拟屏 Retina HiDPI 2x 清晰模式，以及按主机记忆的默认放大倍率（1.0x / 1.6x / 2.0x）与光标边缘跟随平移",
                "虚拟显示器支持免 SSH 直连（适配局域网与 Tailscale 链路，消除双重加密），英文即输即发 0ms 防抖、Conscrypt 硬件加密优先与 SSH 256KB 防拥塞窗口",
                "全链路双向剪贴板同步：切回前台与连接即自动同步手机 → Mac，后台轮询与快捷操作自动同步 Mac → 手机，基于时间戳状态机彻底避免互相覆盖",
                "新增空草稿退格/回车直通、按主机记忆偏好、断线自动重连、主/备地址自动优选、32/16 位色自适应与 R8 Release 优化构建",
            ),
        ),
    )
}
