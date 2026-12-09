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

    val CHANGELOG: List<ChangelogRelease>
        get() = listOf(
            ChangelogRelease(
                version = "0.1.0",
                date = "2026-12-09",
                highlights = listOf(
                    I18n.t(R.string.cl_1, "Rebranded to GlassPort (com.fanzhh.glassport)"),
                    I18n.t(R.string.cl_2, "14-day full-feature free trial & offline Ed25519 lifetime license"),
                    I18n.t(R.string.cl_3, "Phone-fitted Mac Virtual Display + Retina HiDPI 2x enabled by default"),
                    I18n.t(R.string.cl_4, "Touchpad mode with haptic drag, mouse icons & auto-keyboard"),
                    I18n.t(R.string.cl_5, "Full modifier combos, keyboard dock ⌘V/right-click & 5-language UI"),
                    I18n.t(R.string.cl_6, "Two-way clipboard, LAN/Tailscale direct mode & adaptive color depth"),
                ),
            ),
        )
}
