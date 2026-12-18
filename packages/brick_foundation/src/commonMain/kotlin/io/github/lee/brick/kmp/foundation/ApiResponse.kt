package io.github.lee.brick.kmp.foundation

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable


@Serializable
data class ApiResponse<T>(
    val code: Int,
    @SerialName("msg")
    val message: String? = null,
    val data: T? = null,
) {
    val isSuccess: Boolean get() = code == SUCCESS_CODE

    companion object {
        const val SUCCESS_CODE = 0 // 后端成功码是 200 就改成 200
    }


    fun checkOk() {
        if (!isSuccess) throw AppException(code, message ?: "业务处理失败 (code=$code)")
    }

    fun requireData(): T {
        checkOk()
        return data ?: throw AppException(code, "响应数据为空 (code=$code)")
    }

    fun <T> ApiResponse<T>.toStatus(isEmpty: (T) -> Boolean = { false }): ResultStatus<T> =
        try {
            val value = requireData()
            if (isEmpty(value))
                ResultStatus.Empty
            else
                ResultStatus.Success(value)
        } catch (e: AppException) {
            ResultStatus.Failure(e)
        }

}

