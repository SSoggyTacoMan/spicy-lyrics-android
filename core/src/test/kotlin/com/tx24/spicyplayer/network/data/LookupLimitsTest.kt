package com.tx24.spicyplayer.network.data

import java.io.File
import java.io.IOException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LookupLimitsTest {
    @get:Rule val folder = TemporaryFolder()

    private fun answering(body: String) = OkHttpClient.Builder()
        .addInterceptor(BodyLimit(maxBytes = 10))
        .addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("text/plain".toMediaType())).build()
        }.build()

    private fun read(body: String) =
        answering(body).newCall(Request.Builder().url("https://example.com/").build()).execute().use { it.body.string() }

    @Test fun aBodyWithinTheLimitReadsWhole() {
        assertEquals("0123456789", read("0123456789"))
    }

    @Test fun anOversizedBodyFailsTheRead() {
        assertThrows(IOException::class.java) { read("0123456789x") }
    }

    @Test fun oldFilesAndThenTheOldestPastTheCountAreDropped() {
        val now = 1_000_000_000L
        val ages = mapOf("expired" to 100_000L, "older" to 3_000L, "newer" to 2_000L, "newest" to 1_000L)
        ages.forEach { (name, age) -> folder.newFile(name).setLastModified(now - age) }
        pruneFiles(folder.root, maxAgeMs = 10_000, maxFiles = 2, now = now)
        assertEquals(setOf("newer", "newest"), folder.root.list()!!.toSet())
        pruneFiles(File(folder.root, "missing"), maxAgeMs = 1, maxFiles = 1, now = now)
    }
}
