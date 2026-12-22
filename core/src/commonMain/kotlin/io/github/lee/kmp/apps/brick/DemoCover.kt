package io.github.lee.kmp.apps.brick

/**
 * 演示用的封面图：**在代码里现拼一张 PNG**，仓库里不放任何二进制图片。
 *
 * 为什么不用占位资源或 base64 常量：
 * 1. 演示必须离线可用——`MockEngine` 不联网，真图就必须打包成 assets，五个平台（android / ios /
 *    jvm / js / wasmJs）各准备一份，还都得以二进制形式进仓库；
 * 2. base64 / 十六进制常量动辄几千字符，改不了、review 时看不见、出问题只能整段替换；
 * 3. 现拼的额外好处是**每个 id 出不同颜色的图**：列表里一眼能确认 12 张图各自加载成功，
 *    而且 URL 不同 = 磁盘缓存不同条目，"第二页回来命中缓存"这件事看得见。
 *
 * **为什么放在 `:core` 而不是各写一份**：同一张封面要由两个后端产生——app 里的 `MockEngine`
 * （离线演示）和 `:server`（真 HTTP）。两处各写一个编码器，颜色/尺寸迟早漂移，缓存命中也变得没法比。
 * 下沉到 `:core` 后，"两边的图字节一致"是可以被测试直接断言的。
 *
 * 实现上刻意只用 **stored（不压缩）deflate**：不需要实现 LZ77，几十行就写完，
 * 也不依赖任何编码库；代价是响应体大一点（约 40KB/张），在 mock 里完全无所谓。
 * CRC32 / adler32 都是定死的位运算，因此五个平台产出的字节完全一致，缓存行为也一样。
 */
object DemoCover {

    const val WIDTH: Int = 144
    const val HEIGHT: Int = 96

    /** 砖块的行高 / 列宽：让图看起来像块砖墙，顺带让 `ContentScale.Crop` 有可裁的边。 */
    private const val BRICK_H: Int = 24
    private const val BRICK_W: Int = 36

    /** 底色池：按 id 取一个，保证同一 id 每次颜色一样、不同 id 基本不同。 */
    private val PALETTE: IntArray = intArrayOf(
        0x3B82F6, // blue
        0x8B5CF6, // violet
        0xEC4899, // pink
        0xF59E0B, // amber
        0x10B981, // emerald
        0x06B6D4, // cyan
        0xEF4444, // red
        0x6366F1, // indigo
    )

    /** 生成一张 `WIDTH × HEIGHT` 的 8bit RGB PNG。 */
    fun png(id: String): ByteArray {
        val raw = scanlines(id)
        val zlib = zlibStored(raw)
        val ihdr = ByteArray(13).also {
            putInt(it, 0, WIDTH)
            putInt(it, 4, HEIGHT)
            it[8] = 8 // bit depth
            it[9] = 2 // color type: truecolor RGB
            it[10] = 0 // deflate
            it[11] = 0 // adaptive filtering
            it[12] = 0 // no interlace
        }

        val sink = Sink(PNG_SIGNATURE.size + (12 + 13) + (12 + zlib.size) + 12)
        sink.raw(PNG_SIGNATURE)
        sink.chunk("IHDR", ihdr)
        sink.chunk("IDAT", zlib)
        sink.chunk("IEND", EMPTY)
        return sink.take()
    }

    /**
     * 像素 → PNG 的扫描线格式：每行前置一个 filter 字节（0 = None）。
     *
     * 颜色 = 底色池里的一个色，按 y 做明暗渐变，再每隔 [BRICK_H] 行、每 [BRICK_W] 列画一道砖缝；
     * 奇偶行错开的砖缝让"多张不同的图"一眼能分辨，而不是一片纯色。
     */
    private fun scanlines(id: String): ByteArray {
        val seed = id.fold(0) { acc, c -> acc * 31 + c.code }
        val base = PALETTE[seed.mod(PALETTE.size)]
        val r0 = (base shr 16) and 0xFF
        val g0 = (base shr 8) and 0xFF
        val b0 = base and 0xFF

        val stride = 1 + WIDTH * 3
        val out = ByteArray(stride * HEIGHT)
        var pos = 0
        for (y in 0 until HEIGHT) {
            out[pos++] = 0 // filter: None
            val band = y / BRICK_H
            // 0.45 → 1.0 的竖向渐变：上暗下亮，圆角裁切后仍有层次
            val light = 0.45f + 0.55f * (y.toFloat() / HEIGHT)
            for (x in 0 until WIDTH) {
                val mortar = y % BRICK_H == 0 || (x + band * (BRICK_W / 2)) % BRICK_W == 0
                val k = if (mortar) light * 0.55f else light
                out[pos++] = (r0 * k).toInt().coerceIn(0, 255).toByte()
                out[pos++] = (g0 * k).toInt().coerceIn(0, 255).toByte()
                out[pos++] = (b0 * k).toInt().coerceIn(0, 255).toByte()
            }
        }
        return out
    }

    /** zlib 容器 + 若干 stored 块（每块最多 [STORED_MAX] 字节）+ 尾部 adler32。 */
    private fun zlibStored(data: ByteArray): ByteArray {
        val blocks = (data.size + STORED_MAX - 1) / STORED_MAX
        val sink = Sink(2 + data.size + blocks * 5 + 4)
        sink.u8(0x78) // CMF: deflate, 32K window
        sink.u8(0x01) // FLG: 无字典、最快压缩级别（stored 时无意义，但校验位要对）
        var offset = 0
        while (offset < data.size) {
            val len = minOf(STORED_MAX, data.size - offset)
            val last = offset + len == data.size
            sink.u8(if (last) 0x01 else 0x00) // BFINAL + BTYPE=00(stored)
            // deflate 的块头是**小端**：PNG chunk 的长度字段是大端，两者别混
            sink.u16le(len)
            sink.u16le(len.inv() and 0xFFFF) // NLEN = ~LEN
            sink.raw(data, offset, len)
            offset += len
        }
        sink.u32(adler32(data))
        return sink.take()
    }

    private fun adler32(data: ByteArray): Int {
        var a = 1
        var b = 0
        for (byte in data) {
            a = (a + (byte.toInt() and 0xFF)) % ADLER_MOD
            b = (b + a) % ADLER_MOD
        }
        return (b shl 16) or a
    }

    /**
     * 定长输出的写入器：PNG 的每个块都要先写长度再写内容，一次性算好总长比 `ArrayList<Byte>` 省事。
     */
    private class Sink(size: Int) {
        private val bytes = ByteArray(size)
        private var pos = 0

        fun u8(value: Int) {
            bytes[pos++] = value.toByte()
        }

        fun u16(value: Int) {
            u8(value ushr 8)
            u8(value)
        }

        fun u16le(value: Int) {
            u8(value)
            u8(value ushr 8)
        }

        fun u32(value: Int) {
            u16(value ushr 16)
            u16(value and 0xFFFF)
        }

        fun raw(source: ByteArray) = raw(source, 0, source.size)

        fun raw(source: ByteArray, offset: Int, length: Int) {
            source.copyInto(bytes, pos, offset, offset + length)
            pos += length
        }

        /** PNG 块 = 长度(4) + 类型(4) + 数据 + CRC32(4)，CRC 覆盖类型和数据。 */
        fun chunk(type: String, data: ByteArray) {
            u32(data.size)
            val typeStart = pos
            for (c in type) u8(c.code)
            raw(data)
            u32(crc32(bytes, typeStart, pos))
        }

        fun take(): ByteArray = bytes.copyOf(pos)
    }

    private fun crc32(data: ByteArray, from: Int, until: Int): Int {
        var crc = -1
        for (i in from until until) {
            crc = crc xor (data[i].toInt() and 0xFF)
            repeat(8) { crc = if (crc and 1 != 0) (crc ushr 1) xor CRC_POLY else crc ushr 1 }
        }
        return crc.inv()
    }

    private fun putInt(target: ByteArray, offset: Int, value: Int) {
        target[offset] = (value ushr 24).toByte()
        target[offset + 1] = (value ushr 16).toByte()
        target[offset + 2] = (value ushr 8).toByte()
        target[offset + 3] = value.toByte()
    }

    private val EMPTY = ByteArray(0)

    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte(),
        0x0D.toByte(), 0x0A.toByte(), 0x1A.toByte(), 0x0A.toByte(),
    )

    /** stored 块的上限是 65535 字节；adler32 的模是固定的 65521（最大的 16 位质数）。 */
    private const val STORED_MAX: Int = 65535
    private const val ADLER_MOD: Int = 65521
    /** CRC32 的标准多项式（反射形式）。写成字面量再转，避免手抄补码写错一个位。 */
    private val CRC_POLY: Int = 0xEDB88320L.toInt()
}
