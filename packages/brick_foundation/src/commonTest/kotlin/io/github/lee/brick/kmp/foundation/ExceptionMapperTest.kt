package io.github.lee.brick.kmp.foundation

import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ExceptionMapperTest {

    /** 已经收敛过的异常不能再包一层，否则 code 丢了，UI 拿不到 -401。 */
    @Test
    fun keepsAppExceptionAsIs() {
        val original = AppException(code = -401, msg = "登录已过期")
        assertSame(original, DefaultExceptionMapper.map(original))
    }

    @Test
    fun mapsSerializationException() {
        assertEquals(
            ErrorCode.SERIALIZATION,
            DefaultExceptionMapper.map(SerializationException("bad json")).code,
        )
    }

    /** common 里唯一能认出的跨平台网络异常，判定顺序必须在兜底之前。 */
    @Test
    fun mapsIoException() {
        assertEquals(ErrorCode.NETWORK, DefaultExceptionMapper.map(IOException("boom")).code)
    }

    /** 协程取消不是错误。吞成 Failure 会让 viewModelScope 的取消失效，页面退出后还在跑。 */
    @Test
    fun rethrowsCancellation() {
        assertFailsWith<CancellationException> {
            DefaultExceptionMapper.map(CancellationException("cancel"))
        }
    }

    @Test
    fun unknownKeepsMessage() {
        val e = DefaultExceptionMapper.map(IllegalStateException("boom"))
        assertEquals(ErrorCode.UNKNOWN, e.code)
        assertEquals("boom", e.msg)
    }

    /** 无 message 时不能给出空白提示语，UI 会显示一片空白。 */
    @Test
    fun unknownWithoutMessageUsesClassName() {
        val e = DefaultExceptionMapper.map(RuntimeException())
        assertTrue(e.msg.isNotBlank())
    }

    @Test
    fun toAppExceptionUsesDefaultMapper() {
        assertEquals(ErrorCode.NETWORK, IOException("x").toAppException().code)
    }

    @Test
    fun toAppExceptionUsesCustomMapper() {
        val custom = ExceptionMapper { AppException(code = 999, msg = "自定义") }
        assertEquals(999, IllegalArgumentException("x").toAppException(custom).code)
    }

    /** 平台细分的 actual 只影响具体 code，不能让整体映射抛异常。 */
    @Test
    fun platformMappingNeverThrows() {
        val e = DefaultExceptionMapper.map(IllegalAccessException("denied"))
        assertTrue(e.code < 0)
        assertTrue(e.msg.isNotBlank())
    }
}
