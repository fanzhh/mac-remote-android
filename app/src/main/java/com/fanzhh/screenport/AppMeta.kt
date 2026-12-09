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
    const val SUPPORT_URL = "https://glassport.devlabsapp.com/#support"
    const val GITHUB_URL = "https://github.com/fanzhh/mac-remote-android"
    const val AUTHOR_EMAIL = "fanzhh@gmail.com"
    /** Flip to true later when ready to surface voluntary support links. */
    const val SHOW_SUPPORT = false
    const val KOFI_URL = "https://ko-fi.com/taikouli"
    const val KOFI_DISPLAY = "ko-fi.com/taikouli"
    const val PAYPAL_EMAIL = "fanzhh@gmail.com"

    val CHANGELOG: List<ChangelogRelease>
        get() = listOf(
            ChangelogRelease(
                version = "0.1.0",
                date = "2026-12-09",
                highlights = listOf(
                    I18n.t(R.string.cl_1, "Rebranded to GlassPort (com.fanzhh.glassport)"),
                    I18n.t(R.string.cl_2, "100% free & open source (GPLv3) with optional Buy Me a Coffee support"),
                    I18n.t(R.string.cl_3, "Phone-fitted Mac Virtual Display + Retina HiDPI 2x enabled by default"),
                    I18n.t(R.string.cl_4, "Touchpad mode with haptic drag, mouse icons & auto-keyboard"),
                    I18n.t(R.string.cl_5, "Full modifier combos, keyboard dock ⌘V/right-click & 5-language UI"),
                    I18n.t(R.string.cl_6, "Two-way clipboard, LAN/Tailscale direct mode & adaptive color depth"),
                ),
            ),
        )
}
