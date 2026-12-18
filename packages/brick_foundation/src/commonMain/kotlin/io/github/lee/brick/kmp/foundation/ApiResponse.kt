package io.github.lee.brick.kmp.foundation

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 后端统一响应信封。
 *
 * ```json
 * {"code":0,"msg":"ok","data":{...}}
 * ```
 *
 * @param code 业务码，[SUCCESS_CODE]（默认 0）表示成功。HTTP 200 但 code != 0 属于业务失败。
 * @param message 后端提示语。线上字段名沿用 `msg`，用 [SerialName] 映射。
 * @param data 业务数据，可为 null（写操作、查询无结果）。
 */
@Serializable
data class ApiResponse<T>(
    val code: Int,
    @SerialName("msg")
    val message: String? = null,
    val data: T? = null,
) {
    val isSuccess: Boolean get() = code == SUCCESS_CODE

    companion object {
        /** 后端成功码。如果后端用 200 表示成功，只改这一处。 */
        const val SUCCESS_CODE = 0
    }

    /** 业务失败就抛 [AppException]，code 原样带出，交给 ExceptionMapper 收敛。 */
    fun checkOk() {
        if (!isSuccess) throw AppException(code, message ?: "业务处理失败 (code=$code)")
    }

    /**
     * 取数据：业务失败抛异常，`data == null` 也抛异常。
     *
     * 这是 `safeCall` 的内部逻辑，业务代码一般不需要直接调用。
     */
    fun requireData(): T {
        checkOk()
        return data ?: throw AppException(code, "响应数据为空 (code=$code)")
    }
}

/**
 * 信封 → [ResultStatus]（非 suspend 场景用，比如从本地缓存回填的历史信封）。
 *
 * @param isEmpty 判定"成功但没有数据"的谓词，命中时返回 [ResultStatus.Empty] 而不是 Success。
 */
fun <T> ApiResponse<T>.toStatus(isEmpty: (T) -> Boolean = { false }): ResultStatus<T> =
    try {
        val value = requireData()
        if (isEmpty(value)) ResultStatus.Empty else ResultStatus.Success(value)
    } catch (e: AppException) {
        ResultStatus.Failure(e)
    }
