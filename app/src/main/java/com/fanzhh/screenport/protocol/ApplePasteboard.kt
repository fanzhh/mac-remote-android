package com.fanzhh.screenport.protocol

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.DeflaterOutputStream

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
    val zlib = DeflaterOutputStream(compressed, true).use { encoder ->
        archive.writeTo(encoder)
        encoder.flush()
        compressed.toByteArray()
    }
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
