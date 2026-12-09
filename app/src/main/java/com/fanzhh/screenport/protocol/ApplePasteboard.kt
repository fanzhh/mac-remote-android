package com.fanzhh.screenport.protocol

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.util.zip.DataFormatException
import java.util.zip.DeflaterOutputStream
import java.util.zip.Inflater

/** Apple RFB 003.889 transfers pasteboard flavors in a zlib archive. */
internal fun applePasteboardMessage(text: String): ByteArray {
    val payload = text.toByteArray(Charsets.UTF_8)
    val flavor = "public.utf8-plain-text".toByteArray(Charsets.US_ASCII)
    val archive = ByteArrayOutputStream()
    DataOutputStream(archive).use { data ->
        data.writeInt(if (payload.isEmpty()) 0 else 1)
        if (payload.isNotEmpty()) {
            data.writeInt(flavor.size)
            data.write(flavor)
            data.writeInt(0) // reserved
            data.writeInt(0) // no flavor tags
            data.writeInt(payload.size)
            data.write(payload)
        }
    }

    val compressed = ByteArrayOutputStream()
    DeflaterOutputStream(compressed).use { encoder ->
        archive.writeTo(encoder)
    }
    val zlib = compressed.toByteArray()
    val packet = ByteArrayOutputStream(16 + zlib.size)
    DataOutputStream(packet).use { data ->
        data.writeInt(0x1f000000)
        data.writeInt(0) // session identifier unused by the server
        data.writeInt(archive.size())
        data.writeInt(zlib.size)
        data.write(zlib)
    }
    return packet.toByteArray()
}

/**
 * Extracts plain text from an Apple RFB 003.889 (`0x1f`) zlib pasteboard archive.
 * Returns null if the archive has no text flavors or is malformed/oversized.
 */
internal fun parseApplePasteboardArchive(
    zlibBytes: ByteArray,
    length: Int = zlibBytes.size,
    maxUncompressed: Int = 4 * 1024 * 1024,
): String? {
    if (length <= 0 || length > zlibBytes.size) return null
    val raw = inflateBounded(zlibBytes, length, maxUncompressed) ?: return null
    if (raw.isEmpty()) return ""
    val buf = ByteBuffer.wrap(raw)
    var utf16Fallback: String? = null
    while (buf.remaining() >= 4) {
        val flavorCount = buf.int
        if (flavorCount < 0 || flavorCount > 512) break
        repeat(flavorCount) {
            val nameBytes = readCountedBytes(buf) ?: return utf16Fallback
            if (buf.remaining() < 8) return utf16Fallback
            buf.int // reserved
            val tagCount = buf.int
            if (tagCount < 0 || tagCount > 512) return utf16Fallback
            repeat(tagCount) {
                readCountedBytes(buf) ?: return utf16Fallback // key
                readCountedBytes(buf) ?: return utf16Fallback // value
            }
            val dataBytes = readCountedBytes(buf) ?: return utf16Fallback
            if (dataBytes.isNotEmpty()) {
                val flavorName = String(nameBytes, Charsets.US_ASCII)
                when (flavorName) {
                    "public.utf8-plain-text" -> return String(dataBytes, Charsets.UTF_8)
                    "public.utf16-plain-text" -> if (utf16Fallback == null) {
                        utf16Fallback = String(dataBytes, Charsets.UTF_16LE)
                    }
                }
            }
        }
    }
    return utf16Fallback
}

private fun readCountedBytes(buf: ByteBuffer): ByteArray? {
    if (buf.remaining() < 4) return null
    val len = buf.int
    if (len < 0 || len > buf.remaining()) return null
    val out = ByteArray(len)
    buf.get(out)
    return out
}

private fun inflateBounded(input: ByteArray, length: Int, maxOut: Int): ByteArray? {
    val inflater = Inflater()
    try {
        inflater.setInput(input, 0, length)
        val out = ByteArrayOutputStream(minOf(length * 2, 65536))
        val chunk = ByteArray(16 * 1024)
        var total = 0
        while (!inflater.finished()) {
            val produced = try {
                inflater.inflate(chunk)
            } catch (_: DataFormatException) {
                return null
            }
            if (produced > 0) {
                total += produced
                if (total > maxOut) return null
                out.write(chunk, 0, produced)
            } else {
                if (inflater.needsInput() || inflater.needsDictionary()) break
            }
        }
        return out.toByteArray()
    } finally {
        inflater.end()
    }
}
