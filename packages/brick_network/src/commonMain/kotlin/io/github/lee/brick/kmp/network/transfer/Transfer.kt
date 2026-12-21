package io.github.lee.brick.kmp.network.transfer

import io.github.lee.brick.kmp.network.requireHttpSuccess
import io.ktor.client.HttpClient
import io.ktor.client.plugins.onUpload
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.content.PartData
import io.ktor.http.contentLength
import io.ktor.utils.io.readAvailable

/**
 * 传输进度。
 *
 * `total` 可能是 `null`：服务端没给 `Content-Length`（chunked、边压边发）时，进度条只能做
 * "已传多少"的动画，做不了百分比——硬编一个 0 会让人以为卡死了。
 */
data class TransferProgress(
    val bytes: Long,
    val total: Long?,
) {
    /** 0..1，`total` 未知时返回 `null`。 */
    val fraction: Double?
        get() = total?.takeIf { it > 0 }?.let { (bytes.toDouble() / it).coerceIn(0.0, 1.0) }
}

/**
 * multipart 上传，带进度。返回响应体文本（大多数上传接口会回一个 id / url）。
 *
 * 为什么收 [PartData] 而不是 `File`：common 里没有文件抽象，各端传的东西不一样
 * （ByteArray / 平台文件 / NSData）。用 `formData { }` 让调用方决定从哪读，本模块只负责发。
 *
 * ```kotlin
 * val body = client.uploadMultipart(
 *     url = "$base/upload",
 *     formData = formData {
 *         append("file", bytes, Headers.build {
 *             append(HttpHeaders.ContentDisposition, "filename=\"a.png\"")
 *         })
 *     },
 * ) { p -> progress = p.fraction }
 * ```
 */
suspend fun HttpClient.uploadMultipart(
    url: String,
    formData: List<PartData>,
    onProgress: (TransferProgress) -> Unit = {},
    block: HttpRequestBuilder.() -> Unit = {},
): String {
    val response = submitFormWithBinaryData(url, formData) {
        block()
        onUpload { sent, total -> onProgress(TransferProgress(sent, total)) }
    }
    response.requireHttpSuccess()
    return response.bodyAsText()
}

/**
 * 流式下载，边收边吐给 [sink]。
 *
 * 为什么不返回 `ByteArray`：一个 300MB 的离线包全读进内存，Android 上就是 OOM。
 * 也不在这里建文件：common 没有文件 API，落盘交给调用方（`sink` 里写平台文件）。
 *
 * 返回值是实际收到的字节数，便于和 `Content-Length` 对账（对不上说明连接被中断）。
 *
 * `sink` 每块都会被调一次，块大小由引擎决定（通常 8KB~64KB），不是固定值——
 * 需要"整块"（比如按固定长度切包）的场景请自己在 sink 里缓冲。
 */
suspend fun HttpClient.download(
    url: String,
    sink: suspend (buffer: ByteArray, length: Int) -> Unit,
    onProgress: (TransferProgress) -> Unit = {},
    bufferSize: Int = DEFAULT_BUFFER_SIZE,
    block: HttpRequestBuilder.() -> Unit = {},
): Long {
    require(bufferSize in MIN_BUFFER..MAX_BUFFER) { "bufferSize 必须在 $MIN_BUFFER..$MAX_BUFFER 之间" }

    var received = 0L
    prepareGet(url) { block() }.execute { response ->
        response.requireHttpSuccess()
        val total = response.contentLength()
        val channel = response.bodyAsChannel()
        val buffer = ByteArray(bufferSize)
        while (true) {
            val read = channel.readAvailable(buffer, 0, buffer.size)
            if (read == -1) break
            if (read == 0) continue
            sink(buffer, read)
            received += read
            onProgress(TransferProgress(received, total))
        }
    }
    return received
}

/** 8KB：小到进度够细，大到不至于每收 1KB 就回调一次组帧。 */
private const val DEFAULT_BUFFER_SIZE = 8 * 1024

private const val MIN_BUFFER = 1024

private const val MAX_BUFFER = 1024 * 1024
