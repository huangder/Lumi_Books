package com.huangder.lumibooks.data.sync

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.security.MessageDigest

class WebdavClientDownloadTest {
    @Test
    fun downloadToFileStreamsProgressAndComputesChecksum() = runTest {
        val content = ByteArray(96 * 1024) { index -> (index % 251).toByte() }
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(Buffer().write(content))
                .throttleBody(8 * 1024, 1, java.util.concurrent.TimeUnit.MILLISECONDS)
        )
        server.start()
        val directory = Files.createTempDirectory("webdav-download-test").toFile()
        val destination = directory.resolve("book.part")
        val progress = mutableListOf<Pair<Long, Long>>()

        try {
            val result = WebdavClient().downloadToFile(
                url = server.url("/books/book.epub").toString(),
                destination = destination,
                username = "user",
                password = "password",
                expectedSize = content.size.toLong()
            ) { bytesRead, totalBytes ->
                progress += bytesRead to totalBytes
            }

            assertArrayEquals(content, destination.readBytes())
            assertEquals(content.size.toLong(), result.bytesWritten)
            assertEquals(content.size.toLong(), result.totalBytes)
            assertEquals(sha256(content), result.sha256)
            assertTrue(progress.size > 1)
            assertTrue(progress.zipWithNext().all { (left, right) -> left.first <= right.first })
            assertEquals(content.size.toLong() to content.size.toLong(), progress.last())
        } finally {
            server.shutdown()
            destination.delete()
            directory.delete()
        }
    }

    @Test
    fun downloadStateClampsPercentageToValidRange() {
        assertEquals(0f, BookDownloadState.Downloading(10, 0).progress)
        assertEquals(0.5f, BookDownloadState.Downloading(50, 100).progress)
        assertEquals(1f, BookDownloadState.Downloading(150, 100).progress)
    }

    @Test
    fun moveUsesWebdavDestinationAndOverwriteHeaders() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(201))
        server.start()
        try {
            val source = server.url("/library/manifest.json.next").toString()
            val destination = server.url("/library/manifest.json").toString()

            WebdavClient().move(source, destination, "user", "password")

            val request = server.takeRequest()
            assertEquals("MOVE", request.method)
            assertEquals(destination, request.getHeader("Destination"))
            assertEquals("T", request.getHeader("Overwrite"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun conditionalUploadUsesEtagAndReturnsUpdatedEtag() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(204).setHeader("ETag", "\"v2\""))
        server.start()
        try {
            val result = WebdavClient().uploadConditional(
                server.url("/state-v1/state.json").toString(),
                "state".toByteArray(),
                "user",
                "password",
                "\"v1\"",
                "application/json"
            )

            val request = server.takeRequest()
            assertEquals("PUT", request.method)
            assertEquals("\"v1\"", request.getHeader("If-Match"))
            assertEquals(null, request.getHeader("If-None-Match"))
            assertEquals("\"v2\"", result)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun firstConditionalUploadRequiresMissingRemoteResource() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(201))
        server.start()
        try {
            WebdavClient().uploadConditional(
                server.url("/state-v1/state.json").toString(),
                ByteArray(0),
                "user",
                "password",
                etag = null
            )

            assertEquals("*", server.takeRequest().getHeader("If-None-Match"))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun serviceUnavailableWithImmediateRetryHeaderIsNotReplayed() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(503).setHeader("Retry-After", "0"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("must not be requested"))
        server.start()
        try {
            val error = runCatching {
                WebdavClient().download(
                    server.url("/books/book.epub").toString(),
                    "user",
                    "password"
                )
            }.exceptionOrNull() as WebdavException

            assertEquals(503, error.statusCode)
            assertEquals(WebdavErrorKind.SERVICE_UNAVAILABLE, error.kind)
            assertEquals(1, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun responseBodyDisconnectRemainsAClassifiedNetworkFailure() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("incomplete response body")
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY)
        )
        server.start()
        try {
            val error = runCatching {
                WebdavClient().download(
                    server.url("/books/book.epub").toString(),
                    "user",
                    "password"
                )
            }.exceptionOrNull() as WebdavException

            assertEquals(WebdavErrorKind.NETWORK, error.kind)
            assertEquals(null, error.statusCode)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun ensureDirectoryCachesVerifiedPathsAndClearsOn404Put() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(201))
        server.enqueue(MockResponse().setResponseCode(201))
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setResponseCode(201))
        server.enqueue(MockResponse().setResponseCode(201))
        server.start()
        try {
            val client = WebdavClient()
            val base = server.url("/").toString()
            client.ensureDirectory(base, "user", "password", "LumiBooks/data")
            client.ensureDirectory(base, "user", "password", "LumiBooks/data")
            assertEquals(2, server.requestCount)

            runCatching {
                client.upload(server.url("/LumiBooks/data/book.json").toString(), byteArrayOf(1), "user", "password")
            }
            client.ensureDirectory(base, "user", "password", "LumiBooks/data")
            assertEquals(5, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun ensureDirectoryCacheClearsOnUploadStream409AndDirectoryDelete() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(201)) // MKCOL LumiBooks
        server.enqueue(MockResponse().setResponseCode(201)) // MKCOL LumiBooks/books
        server.enqueue(MockResponse().setResponseCode(409)) // PUT_STREAM missing parent
        server.enqueue(MockResponse().setResponseCode(201)) // MKCOL LumiBooks
        server.enqueue(MockResponse().setResponseCode(201)) // MKCOL LumiBooks/books
        server.enqueue(MockResponse().setResponseCode(204)) // DELETE LumiBooks/books
        server.enqueue(MockResponse().setResponseCode(201)) // MKCOL LumiBooks/books
        server.start()
        try {
            val client = WebdavClient()
            val base = server.url("/").toString()
            client.ensureDirectory(base, "user", "password", "LumiBooks/books")
            assertEquals(2, server.requestCount)

            runCatching {
                client.uploadStream(
                    url = server.url("/LumiBooks/books/book.epub").toString(),
                    contentLength = 4L,
                    inputStreamProvider = { byteArrayOf(1, 2, 3, 4).inputStream() },
                    username = "user",
                    password = "password"
                )
            }
            client.ensureDirectory(base, "user", "password", "LumiBooks/books")
            assertEquals(5, server.requestCount)

            client.delete(server.url("/LumiBooks/books").toString(), "user", "password")
            client.ensureDirectory(base, "user", "password", "LumiBooks/books")
            assertEquals(7, server.requestCount)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun downloadParsesServerRateLimitErrorCode() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(503)
                .setBody("<d:error xmlns:d=\"DAV:\"><s:exception>TrafficRateExhausted</s:exception></d:error>")
        )
        server.start()
        try {
            val error = runCatching {
                WebdavClient().download(server.url("/books/book.epub").toString(), "user", "password")
            }.exceptionOrNull() as WebdavException

            assertEquals(503, error.statusCode)
            assertEquals(WebdavFailureClassifier.QUOTA_SERVER_CODE, error.serverCode)
        } finally {
            server.shutdown()
        }
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { "%02x".format(it) }
}
