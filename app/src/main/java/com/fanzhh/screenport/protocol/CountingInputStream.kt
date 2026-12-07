package com.fanzhh.screenport.protocol

import java.io.InputStream
import java.util.concurrent.atomic.AtomicLong

/** Counts bytes pulled from the socket so the UI can show throughput. */
class CountingInputStream(private val delegate: InputStream) : InputStream() {
    val bytesRead = AtomicLong(0)

    override fun read(): Int {
        val b = delegate.read()
        if (b >= 0) bytesRead.incrementAndGet()
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = delegate.read(b, off, len)
        if (n > 0) bytesRead.addAndGet(n.toLong())
        return n
    }

    override fun skip(n: Long): Long = delegate.skip(n).also { bytesRead.addAndGet(it) }

    override fun available(): Int = delegate.available()

    override fun close() = delegate.close()
}
