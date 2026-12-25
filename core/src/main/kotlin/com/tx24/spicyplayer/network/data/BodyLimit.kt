package com.tx24.spicyplayer.network.data

import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer

/**
 * Fails a response whose body runs past [maxBytes], counted after decompression. Lyrics and the
 * pages they're found on are far smaller, so anything bigger is a broken or hostile answer that
 * would otherwise be read into memory whole.
 */
class BodyLimit(private val maxBytes: Long = MAX_BYTES) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val body = response.body
        if (body.contentLength() > maxBytes) {
            response.close()
            throw tooLarge()
        }
        val limited = object : ForwardingSource(body.source()) {
            private var total = 0L
            override fun read(sink: Buffer, byteCount: Long): Long {
                val read = super.read(sink, byteCount)
                if (read > 0) total += read
                if (total > maxBytes) throw tooLarge()
                return read
            }
        }
        return response.newBuilder().body(limited.buffer().asResponseBody(body.contentType(), body.contentLength())).build()
    }

    private fun tooLarge() = IOException("Response over $maxBytes bytes")

    companion object {
        const val MAX_BYTES = 8L * 1024 * 1024
    }
}
