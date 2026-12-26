package com.fanzhh.screenport.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntSize
import com.fanzhh.screenport.AppMeta
import com.fanzhh.screenport.data.HostProfile
import com.fanzhh.screenport.data.SessionMode
import com.fanzhh.screenport.net.SshConnectionException
import com.fanzhh.screenport.protocol.RfbException
import com.fanzhh.screenport.protocol.KeyModifiers
import com.fanzhh.screenport.protocol.RfbPixelFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.EOFException
import java.io.IOException

class RemoteViewportTest {
    private val phone = IntSize(400, 800)
    private val desktop = IntSize(1600, 900)

    @Test
    fun mapsTouchesAgainstTheDrawnImageAndIgnoresLetterboxing() {
        val viewport = RemoteViewport(phone, desktop, 1f, Offset.Zero)
        assertEquals(Offset(0f, 287.5f), viewport.origin)
        assertEquals(Offset(800f, 450f), viewport.toRemote(Offset(200f, 400f)))
        assertNull(viewport.toRemote(Offset(200f, 250f)))
        assertNull(viewport.toRemote(Offset(400f, 400f)))
    }

    @Test
    fun clampsPanAndKeepsDraggingToTheEdgeOutsideTheImage() {
        val viewport = RemoteViewport(phone, desktop, 2f, Offset(500f, -500f))
        assertEquals(200f, viewport.pan.x, 0f)
        assertEquals(0f, viewport.pan.y, 0f)
        assertEquals(Offset(400f, 450f), viewport.toRemote(Offset(200f, 400f)))
        assertEquals(Offset(0f, 899f), viewport.toRemote(Offset(-50f, 800f), clamp = true))
    }

    @Test
    fun virtualColorDepthSteps32To16AndNeverRequestsUnsupported8Bit() {
        val adapter = VirtualColorDepthAdapter()
        val sec = 1_000_000_000L
        adapter.reset(0L)

        // Slow frames during warmup do not trigger a switch yet.
        assertNull(adapter.observe(2 * sec, 1_200_000_000L, RfbPixelFormat.TRUE_COLOR_32, atLowestResolution = true, atHighestResolution = false, lanHost = true))
        assertNull(adapter.observe(4 * sec, 1_200_000_000L, RfbPixelFormat.TRUE_COLOR_32, atLowestResolution = true, atHighestResolution = false, lanHost = true))
        assertNull(adapter.observe(6 * sec, 1_200_000_000L, RfbPixelFormat.TRUE_COLOR_32, atLowestResolution = true, atHighestResolution = false, lanHost = true))

        // Slow frames when NOT yet at lowest resolution defer to resolution scaling.
        assertNull(adapter.observe(9 * sec, 1_200_000_000L, RfbPixelFormat.TRUE_COLOR_32, atLowestResolution = false, atHighestResolution = false, lanHost = true))

        // Three sustained slow frames at lowest resolution step 32 -> 16 bit.
        assertNull(adapter.observe(12 * sec, 2_800_000_000L, RfbPixelFormat.TRUE_COLOR_32, atLowestResolution = true, atHighestResolution = false, lanHost = true))
        assertNull(adapter.observe(15 * sec, 2_700_000_000L, RfbPixelFormat.TRUE_COLOR_32, atLowestResolution = true, atHighestResolution = false, lanHost = true))
        assertEquals(
            RfbPixelFormat.RGB565_16,
            adapter.observe(18 * sec, 2_900_000_000L, RfbPixelFormat.TRUE_COLOR_32, atLowestResolution = true, atHighestResolution = false, lanHost = true),
        )

        // Already at 16-bit: never drops to 8-bit because macOS screensharingd rejects 8-bit.
        adapter.reset(20 * sec, warmupNanos = 0L)
        assertNull(adapter.observe(23 * sec, 2_800_000_000L, RfbPixelFormat.RGB565_16, atLowestResolution = true, atHighestResolution = false, lanHost = false))
        assertNull(adapter.observe(26 * sec, 2_800_000_000L, RfbPixelFormat.RGB565_16, atLowestResolution = true, atHighestResolution = false, lanHost = false))
        assertNull(adapter.observe(29 * sec, 2_800_000_000L, RfbPixelFormat.RGB565_16, atLowestResolution = true, atHighestResolution = false, lanHost = false))
    }

    @Test
    fun virtualColorDepthRecoversFrom16BitTo32BitOnFastLan() {
        val adapter = VirtualColorDepthAdapter()
        val sec = 1_000_000_000L
        adapter.reset(0L)

        var time = 10 * sec
        repeat(19) {
            time += 100_000_000L
            assertNull(adapter.observe(time, 30_000_000L, RfbPixelFormat.RGB565_16, atLowestResolution = false, atHighestResolution = true, lanHost = true))
        }
        time += 100_000_000L
        assertEquals(
            RfbPixelFormat.TRUE_COLOR_32,
            adapter.observe(time, 30_000_000L, RfbPixelFormat.RGB565_16, atLowestResolution = false, atHighestResolution = true, lanHost = true),
        )
    }

    @Test
    fun imeSentinelForwardsBackspaceOnEmptyImmediateDraftWithoutBreakingComposition() {
        val idle = imeSentinelValue()
        val deleted = processImeEditorChange(idle, TextFieldValue("", TextRange(0)), holdDraft = false)
        assertTrue(deleted.sendBackspace)
        assertEquals(IME_SENTINEL, deleted.nextValue.text)

        val composing = TextFieldValue("${IME_SENTINEL}ni", TextRange(3), TextRange(1, 3))
        val backspaceInPinyin = processImeEditorChange(
            composing,
            TextFieldValue("${IME_SENTINEL}n", TextRange(2), TextRange(1, 2)),
            holdDraft = false,
        )
        assertFalse(backspaceInPinyin.sendBackspace)
        assertEquals("${IME_SENTINEL}n", backspaceInPinyin.nextValue.text)

        val replaced = processImeEditorChange(idle, TextFieldValue("你好", TextRange(2)), holdDraft = false)
        assertFalse(replaced.sendBackspace)
        assertEquals("你好", stripImeSentinel(replaced.nextValue.text))
        assertTrue(replaced.nextValue.text.startsWith(IME_SENTINEL))

        val held = processImeEditorChange(idle, TextFieldValue("", TextRange(0)), holdDraft = true)
        assertFalse(held.sendBackspace)
        assertEquals("", held.nextValue.text)
    }

    @Test
    fun autoReconnectAllowsTransientIoErrorsButRejectsAuthFailures() {
        assertTrue(isAutoReconnectable(null))
        assertTrue(isAutoReconnectable(EOFException("closed")))
        assertTrue(isAutoReconnectable(IOException("reset")))
        assertFalse(isAutoReconnectable(RfbException("认证失败")))
        assertFalse(isAutoReconnectable(SshConnectionException("SSH 认证被拒绝")))
        assertEquals(1_500L, reconnectDelayMillis(1))
        assertEquals(3_000L, reconnectDelayMillis(2))
        assertEquals(5_000L, reconnectDelayMillis(3))
    }

    @Test
    fun defaultsAndReleaseMetadataMatchSpec() {
        assertEquals(SessionMode.TOUCHPAD, HostProfile().preferredMode)
        assertEquals("GlassPort", AppMeta.APP_NAME)
        assertEquals("0.1.0", AppMeta.VERSION_NAME)
        assertEquals("fanzhh@gmail.com", AppMeta.AUTHOR_EMAIL)
        assertTrue(AppMeta.CHANGELOG.any { it.version == "0.1.0" && it.highlights.isNotEmpty() })
    }

    @Test
    fun hiDpiVirtualResolutionsStayEvenAndAboveAppleLogicalFloor() {
        val portrait = virtualResolutions(IntSize(1080, 2400), hiDpi = true)
        assertTrue(portrait.isNotEmpty())
        portrait.forEach { preset ->
            assertTrue(preset.hiDpi)
            assertEquals(0, preset.size.width % 2)
            assertEquals(0, preset.size.height % 2)
            assertTrue(preset.logicalSize.width >= 800)
            assertTrue(preset.logicalSize.height >= 600)
            assertTrue(preset.size.width <= 3840 && preset.size.height <= 3840)
        }

        val ultraTall = virtualResolutions(IntSize(1080, 2640), hiDpi = true)
        assertEquals(1, ultraTall.size)
        assertEquals(IntSize(1600, 3840), ultraTall.first().size)
        assertEquals(IntSize(800, 1920), ultraTall.first().logicalSize)

        val landscape = virtualResolutions(IntSize(2400, 1080), hiDpi = true)
        assertTrue(landscape.isNotEmpty())
        assertTrue(landscape.all { it.logicalSize.width >= 800 && it.logicalSize.height >= 600 })
    }

    @Test
    fun immediateSendDelayIsZeroForAsciiAndShortForCjk() {
        assertEquals(0L, immediateSendDelayMillis("a"))
        assertEquals(0L, immediateSendDelayMillis("ls -la\n"))
        assertEquals(45L, immediateSendDelayMillis("你好"))
        assertEquals(45L, immediateSendDelayMillis("hello世界"))
    }

    @Test
    fun bidirectionalClipboardStateNeverClobbersRemoteCopyWithStalePhoneClip() {
        val state = ClipboardSyncState()
        val phoneClip = LocalClipSnapshot("PhoneText", timestamp = 1_000L)

        // Initial connect pushes phone clipboard once.
        assertTrue(state.shouldPushLocal(phoneClip, force = false))
        state.notePushedToRemote("PhoneText")
        assertFalse(state.shouldPushLocal(phoneClip, force = false))

        // User copies on Mac; suppose Android delays/blocks setPrimaryClip so local clip is still PhoneText.
        assertTrue(state.onRemoteReceived("MacText", force = false))
        state.confirmLocalWrite(actualAfterWrite = phoneClip, expectedText = "MacText")
        assertEquals("MacText", state.pendingLocalWrite)

        // Window focus regained (e.g. closing ShortcutsSheet/dialog): MUST NOT push stale PhoneText back to Mac!
        assertFalse(state.shouldPushLocal(phoneClip, force = false))

        // Once Android commits MacText, pending write clears and no echo push happens.
        val syncedClip = LocalClipSnapshot("MacText", timestamp = 2_000L)
        state.confirmLocalWrite(actualAfterWrite = syncedClip, expectedText = "MacText")
        assertEquals(null, state.pendingLocalWrite)
        assertFalse(state.shouldPushLocal(syncedClip, force = false))

        // User copies brand-new text on phone -> immediately pushes to Mac.
        val newPhoneClip = LocalClipSnapshot("NewFromPhone", timestamp = 3_000L)
        assertTrue(state.shouldPushLocal(newPhoneClip, force = false))
        state.notePushedToRemote("NewFromPhone")

        // User explicitly re-copies old text with a newer timestamp -> pushes again.
        val recopiedPhoneClip = LocalClipSnapshot("PhoneText", timestamp = 4_000L)
        assertTrue(state.shouldPushLocal(recopiedPhoneClip, force = false))
    }

    @Test
    fun hostProfileDefaultsToRetinaVirtualHiDpi() {
        assertTrue(com.fanzhh.screenport.data.HostProfile().preferredVirtualHiDpi)
    }

    @Test
    fun hiDpiAutoFallbackTriggersWhenMacReturnsLandscapeForPortraitRequest() {
        assertTrue(shouldFallbackFromHiDpi(IntSize(1600, 3752), hiDpi = true, actualWidth = 1920, actualHeight = 1080))
        assertTrue(shouldFallbackFromHiDpi(IntSize(1600, 3752), hiDpi = true, actualWidth = 1600, actualHeight = 1200))
        assertFalse(shouldFallbackFromHiDpi(IntSize(1600, 3752), hiDpi = true, actualWidth = 1600, actualHeight = 3752))
        assertFalse(shouldFallbackFromHiDpi(IntSize(1600, 3752), hiDpi = false, actualWidth = 1920, actualHeight = 1080))
    }

    @Test
    fun stickyModifiersMapSystemKeyboardCharsToShortcutKeysyms() {
        assertEquals('v'.code, resolveStickyShortcutKeysym('v', KeyModifiers(meta = true)))
        // Auto-capitalized first letter on Android keyboard still resolves to lowercase keysym
        assertEquals('v'.code, resolveStickyShortcutKeysym('V', KeyModifiers(meta = true)))
        assertEquals('c'.code, resolveStickyShortcutKeysym('C', KeyModifiers(ctrl = true)))
        assertEquals(' '.code, resolveStickyShortcutKeysym(' ', KeyModifiers(meta = true)))
        // Shift-only or no modifiers must NOT hijack normal typing
        assertEquals(null, resolveStickyShortcutKeysym('v', KeyModifiers()))
        assertEquals(null, resolveStickyShortcutKeysym('v', KeyModifiers(shift = true)))
        // Non-ASCII characters are ignored
        assertEquals(null, resolveStickyShortcutKeysym('中', KeyModifiers(meta = true)))
    }
}
