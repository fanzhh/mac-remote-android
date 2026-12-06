package com.fanzhh.screenport.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
}
