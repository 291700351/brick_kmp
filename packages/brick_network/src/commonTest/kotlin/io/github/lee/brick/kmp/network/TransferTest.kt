package io.github.lee.brick.kmp.network

import io.github.lee.brick.kmp.foundation.AppException
import io.github.lee.brick.kmp.network.transfer.TransferProgress
import io.github.lee.brick.kmp.network.transfer.download
import io.github.lee.brick.kmp.network.transfer.uploadMultipart
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondOk
import io.ktor.client.request.forms.formData
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class TransferTest {

    @Test
    fun `下载按块吐出并汇报进度`() = runTest {
        val payload = ByteArray(20_000) { (it % 251).toByte() }
        val engine = MockEngine {
            // MockEngine 不会替你补 Content-Length，显式给一个才验得了百分比
            respond(
                payload,
                headers = headersOf(
                    HttpHeaders.ContentType to listOf("application/octet-stream"),
                    HttpHeaders.ContentLength to listOf(payload.size.toString()),
                ),
            )
        }
        val client = createHttpClient(engine = engine)

        val chunks = mutableListOf<Int>()
        val received = ByteArray(payload.size)
        var offset = 0
        val progresses = mutableListOf<TransferProgress>()

        val total = client.download(
            url = "https://api.test/file.bin",
            sink = { buffer, length ->
                buffer.copyInto(received, offset, 0, length)
                offset += length
                chunks += length
            },
            onProgress = { progresses += it },
        )

        assertEquals(payload.size.toLong(), total)
        assertTrue(received.contentEquals(payload))
        assertTrue(chunks.size >= 2, "应当分多块吐出，实际 $chunks")
        assertEquals(payload.size.toLong(), progresses.last().total)
        assertEquals(1.0, progresses.last().fraction)
    }

    @Test
    fun `下载遇到非 2xx 抛 AppException`() = runTest {
        val engine = MockEngine { respond("boom", HttpStatusCode.InternalServerError) }
        val client = createHttpClient(engine = engine)

        val error = assertFailsWith<AppException> {
            client.download("https://api.test/file.bin", sink = { _, _ -> })
        }
        assertEquals(-500, error.code)
    }

    @Test
    fun `上传走 multipart 并返回响应体`() = runTest {
        val engine = MockEngine { request ->
            assertEquals("POST", request.method.value)
            assertContains(
                request.body.contentType?.toString() ?: "",
                "multipart/form-data",
            )
            respondOk("""{"id":"file-1"}""")
        }
        val client = createHttpClient(engine = engine)

        val body = client.uploadMultipart(
            url = "https://api.test/upload",
            formData = formData {
                append(
                    key = "file",
                    value = ByteArray(64) { 7 },
                    headers = Headers.build {
                        append(HttpHeaders.ContentDisposition, "filename=\"a.bin\"")
                    },
                )
            },
        )

        assertEquals("""{"id":"file-1"}""", body)
    }
}
