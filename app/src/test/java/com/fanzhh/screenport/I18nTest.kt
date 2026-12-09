package com.fanzhh.screenport

import org.junit.Assert.assertEquals
import org.junit.Test

class I18nTest {
    @Test
    fun languageTagMappingCoversSupportedLocalesAndFallback() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(""))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("system"))
        assertEquals(AppLanguage.EN, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.ZH, AppLanguage.fromTag("zh"))
        assertEquals(AppLanguage.JA, AppLanguage.fromTag("ja"))
        assertEquals(AppLanguage.KO, AppLanguage.fromTag("ko"))
        assertEquals(AppLanguage.AR, AppLanguage.fromTag("ar"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("fr"))
    }

    @Test
    fun fallbackFormattingWorksWithoutAndroidContext() {
        assertEquals("Hello", I18n.t(0, "Hello"))
        assertEquals("Reconnecting (2/4)…", I18n.t(0, "Reconnecting (%1\$d/%2\$d)…", 2, 4))
    }
}
