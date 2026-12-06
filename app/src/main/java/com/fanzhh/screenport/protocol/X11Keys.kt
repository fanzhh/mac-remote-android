package com.fanzhh.screenport.protocol

import android.view.KeyEvent

data class KeyModifiers(
    val shift: Boolean = false,
    val ctrl: Boolean = false,
    val alt: Boolean = false,
    val meta: Boolean = false,
) {
    val any: Boolean get() = shift || ctrl || alt || meta

    fun toggleShift() = copy(shift = !shift)
    fun toggleCtrl() = copy(ctrl = !ctrl)
    fun toggleAlt() = copy(alt = !alt)
    fun toggleMeta() = copy(meta = !meta)
}

/** Android key events -> X11 keysyms understood by macOS screen sharing. */
object X11Keys {
    const val BACKSPACE = 0xFF08
    const val TAB = 0xFF09
    const val RETURN = 0xFF0D
    const val ESCAPE = 0xFF1B
    const val INSERT = 0xFF63
    const val DELETE = 0xFFFF
    const val HOME = 0xFF50
    const val END = 0xFF57
    const val PAGE_UP = 0xFF55
    const val PAGE_DOWN = 0xFF56
    const val LEFT = 0xFF51
    const val UP = 0xFF52
    const val RIGHT = 0xFF53
    const val DOWN = 0xFF54
    const val SHIFT_L = 0xFFE1
    const val CONTROL_L = 0xFFE3
    const val ALT_L = 0xFFE9
    const val META_L = 0xFFEB
    const val SUPER_L = 0xFFEB
    const val F1 = 0xFFBE
    const val F2 = 0xFFBF
    const val F3 = 0xFFC0
    const val F4 = 0xFFC1
    const val F5 = 0xFFC2
    const val F6 = 0xFFC3
    const val F7 = 0xFFC4
    const val F8 = 0xFFC5
    const val F9 = 0xFFC6
    const val F10 = 0xFFC7
    const val F11 = 0xFFC8
    const val F12 = 0xFFC9

    private val specialKeys = mapOf(
        KeyEvent.KEYCODE_ESCAPE to ESCAPE,
        KeyEvent.KEYCODE_TAB to TAB,
        KeyEvent.KEYCODE_ENTER to RETURN,
        KeyEvent.KEYCODE_NUMPAD_ENTER to RETURN,
        KeyEvent.KEYCODE_DEL to BACKSPACE,
        KeyEvent.KEYCODE_FORWARD_DEL to DELETE,
        KeyEvent.KEYCODE_INSERT to INSERT,
        KeyEvent.KEYCODE_MOVE_HOME to HOME,
        KeyEvent.KEYCODE_MOVE_END to END,
        KeyEvent.KEYCODE_PAGE_UP to PAGE_UP,
        KeyEvent.KEYCODE_PAGE_DOWN to PAGE_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT to LEFT,
        KeyEvent.KEYCODE_DPAD_UP to UP,
        KeyEvent.KEYCODE_DPAD_RIGHT to RIGHT,
        KeyEvent.KEYCODE_DPAD_DOWN to DOWN,
        KeyEvent.KEYCODE_F1 to F1,
        KeyEvent.KEYCODE_F2 to F2,
        KeyEvent.KEYCODE_F3 to F3,
        KeyEvent.KEYCODE_F4 to F4,
        KeyEvent.KEYCODE_F5 to F5,
        KeyEvent.KEYCODE_F6 to F6,
        KeyEvent.KEYCODE_F7 to F7,
        KeyEvent.KEYCODE_F8 to F8,
        KeyEvent.KEYCODE_F9 to F9,
        KeyEvent.KEYCODE_F10 to F10,
        KeyEvent.KEYCODE_F11 to F11,
        KeyEvent.KEYCODE_F12 to F12,
    )

    fun keysymFor(event: KeyEvent): Int? {
        specialKeys[event.keyCode]?.let { return it }
        // Keep Shift for the character itself, but drop Ctrl/Alt/Meta so that
        // shortcuts such as Cmd+C still resolve to the letter "c".
        val characterMetaState = event.metaState and KeyEvent.META_SHIFT_MASK
        val unicode = try {
            event.getUnicodeChar(characterMetaState)
        } catch (_: Exception) {
            0
        }
        if (unicode == 0) return null
        return if (unicode in 0x20..0xFF) unicode else 0x01000000 or (unicode and 0x1FFFFF)
    }

    fun modifiersFor(event: KeyEvent): KeyModifiers {
        return KeyModifiers(
            shift = event.isShiftPressed,
            ctrl = event.isCtrlPressed,
            alt = event.isAltPressed,
            meta = event.isMetaPressed,
        )
    }

    fun modifierKeysyms(modifiers: KeyModifiers): List<Int> = buildList {
        if (modifiers.shift) add(SHIFT_L)
        if (modifiers.ctrl) add(CONTROL_L)
        if (modifiers.alt) add(ALT_L)
        if (modifiers.meta) add(META_L)
    }

    fun isModifierKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_SHIFT_LEFT ||
            keyCode == KeyEvent.KEYCODE_SHIFT_RIGHT ||
            keyCode == KeyEvent.KEYCODE_CTRL_LEFT ||
            keyCode == KeyEvent.KEYCODE_CTRL_RIGHT ||
            keyCode == KeyEvent.KEYCODE_ALT_LEFT ||
            keyCode == KeyEvent.KEYCODE_ALT_RIGHT ||
            keyCode == KeyEvent.KEYCODE_META_LEFT ||
            keyCode == KeyEvent.KEYCODE_META_RIGHT
    }
}
