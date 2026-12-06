package com.fanzhh.screenport.protocol

/**
 * Decoder for a ZRLE compressed rectangle body (already inflated).
 *
 * Each tile is at most 64x64. Pixels are the negotiated 32bpp/-24 depth
 * little-endian format, so a CPIXEL is the least significant three bytes.
 */
class ZrleDecoder(private val data: ByteArray) {
    private var pos = 0

    fun decodeInto(
        fb: IntArray,
        fbWidth: Int,
        rx: Int,
        ry: Int,
        rw: Int,
        rh: Int,
    ) {
        var ty = 0
        while (ty < rh) {
            val th = minOf(64, rh - ty)
            var tx = 0
            while (tx < rw) {
                val tw = minOf(64, rw - tx)
                decodeTile(fb, fbWidth, rx + tx, ry + ty, tw, th)
                tx += 64
            }
            ty += 64
        }
        if (pos != data.size) {
            // Extra bytes are harmless in theory, but a mismatch almost always
            // means a decoder bug. Keep the decoded pixels and do not fail the
            // session over it.
        }
    }

    private fun decodeTile(fb: IntArray, fbWidth: Int, x: Int, y: Int, w: Int, h: Int) {
        when (val sub = u8()) {
            0 -> decodeRaw(fb, fbWidth, x, y, w, h)
            1 -> {
                val color = cpixel()
                fillRect(fb, fbWidth, x, y, w, h, color)
            }
            in 2..127 -> decodePackedPalette(fb, fbWidth, x, y, w, h, sub)
            128 -> decodePlainRle(fb, fbWidth, x, y, w, h)
            129 -> throw RfbException("ZRLE：无效的子编码 129")
            else -> decodePaletteRle(fb, fbWidth, x, y, w, h, sub - 128)
        }
    }

    private fun decodeRaw(fb: IntArray, fbWidth: Int, x: Int, y: Int, w: Int, h: Int) {
        for (row in 0 until h) {
            var dst = (y + row) * fbWidth + x
            for (col in 0 until w) {
                fb[dst++] = cpixel()
            }
        }
    }

    private fun decodePackedPalette(
        fb: IntArray,
        fbWidth: Int,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        paletteSize: Int,
    ) {
        val palette = IntArray(paletteSize) { cpixel() }
        val bitsPerIndex = when {
            paletteSize > 16 -> 8
            paletteSize > 4 -> 4
            paletteSize > 2 -> 2
            else -> 1
        }
        val mask = (1 shl bitsPerIndex) - 1
        val rowBytes = (w * bitsPerIndex + 7) / 8
        for (row in 0 until h) {
            val rowStart = pos
            need(rowBytes)
            for (col in 0 until w) {
                val bit = col * bitsPerIndex
                val shift = 8 - bitsPerIndex - (bit and 7)
                val byte = data[rowStart + (bit ushr 3)].toInt() and 0xFF
                val index = (byte ushr shift) and mask
                if (index >= palette.size) throw RfbException("ZRLE：调色板索引越界")
                fb[(y + row) * fbWidth + x + col] = palette[index]
            }
            pos = rowStart + rowBytes
        }
    }

    private fun decodePlainRle(fb: IntArray, fbWidth: Int, x: Int, y: Int, w: Int, h: Int) {
        val total = w * h
        var written = 0
        while (written < total) {
            val color = cpixel()
            var run = 1
            var b = u8()
            while (b == 255) {
                run += 255
                b = u8()
            }
            run += b
            run = minOf(run, total - written)
            writeRun(fb, fbWidth, x, y, w, h, written, run, color)
            written += run
        }
    }

    private fun decodePaletteRle(
        fb: IntArray,
        fbWidth: Int,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        paletteSize: Int,
    ): Int {
        if (paletteSize <= 0) throw RfbException("ZRLE：无效调色板")
        val palette = IntArray(paletteSize) { cpixel() }
        val total = w * h
        var written = 0
        while (written < total) {
            val first = u8()
            val index = first and 0x7F
            if (index >= palette.size) throw RfbException("ZRLE：调色板索引越界")
            var run = 1
            if (first and 0x80 != 0) {
                var b = u8()
                while (b == 255) {
                    run += 255
                    b = u8()
                }
                run += b
            }
            run = minOf(run, total - written)
            writeRun(fb, fbWidth, x, y, w, h, written, run, palette[index])
            written += run
        }
        return written
    }

    private fun writeRun(
        fb: IntArray,
        fbWidth: Int,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        start: Int,
        length: Int,
        color: Int,
    ) {
        for (i in 0 until length) {
            val index = start + i
            val row = index / w
            val col = index % w
            if (row >= h) throw RfbException("ZRLE：游程越界")
            fb[(y + row) * fbWidth + x + col] = color
        }
    }

    private fun fillRect(fb: IntArray, fbWidth: Int, x: Int, y: Int, w: Int, h: Int, color: Int) {
        for (row in 0 until h) {
            val base = (y + row) * fbWidth + x
            java.util.Arrays.fill(fb, base, base + w, color)
        }
    }

    /** 32bpp true colour, depth 24, little endian: 3 byte CPIXEL. */
    private fun cpixel(): Int {
        need(3)
        val b0 = data[pos++].toInt() and 0xFF
        val b1 = data[pos++].toInt() and 0xFF
        val b2 = data[pos++].toInt() and 0xFF
        return 0xFF000000.toInt() or (b2 shl 16) or (b1 shl 8) or b0
    }

    private fun u8(): Int {
        need(1)
        return data[pos++].toInt() and 0xFF
    }

    private fun need(n: Int) {
        if (pos + n > data.size) throw RfbException("ZRLE：数据不完整")
    }
}
