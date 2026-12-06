package com.fanzhh.screenport.protocol

import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Classic RFB VNC authentication: DES-ECB over the 16 byte challenge with a
 * bit-reversed, zero padded password key.
 */
object VncDes {
    fun encrypt(challenge: ByteArray, password: String): ByteArray {
        require(challenge.size == 16) { "challenge must be 16 bytes" }
        val passwordBytes = password.toByteArray(Charsets.ISO_8859_1)
        val key = ByteArray(8)
        for (i in 0 until 8) {
            val raw = if (i < passwordBytes.size) passwordBytes[i].toInt() and 0xFF else 0
            key[i] = reverseBits(raw).toByte()
        }
        val cipher = Cipher.getInstance("DES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "DES"))
        return cipher.doFinal(challenge)
    }

    fun reverseBits(value: Int): Int {
        var v = value and 0xFF
        var result = 0
        repeat(8) {
            result = (result shl 1) or (v and 1)
            v = v shr 1
        }
        return result
    }
}
