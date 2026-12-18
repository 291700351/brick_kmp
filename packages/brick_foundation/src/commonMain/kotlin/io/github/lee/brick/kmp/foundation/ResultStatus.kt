package io.github.lee.brick.kmp.foundation

/// 统一数据返回状态模型。
///
/// 除了成功/失败之外，还显式支持 `empty`、`loading` 等状态，方便页面和
/// ViewModel 建模，而不必仅靠 `data == null` 或 `error == null` 进行隐式判断。
sealed class ResultStatus<out T> {

    data object Loading : ResultStatus<Nothing>()
    data class Success<T>(val data: T, val warning: AppException? = null) : ResultStatus<T>()
    data object Empty : ResultStatus<Nothing>()
    data class Failure(val error: AppException) : ResultStatus<Nothing>()
}


//==Desc:=================================================================


/** 只变换成功分支的数据，其余状态原样透传。 */
inline fun <T, R> ResultStatus<T>.mapData(transform: (T) -> R): ResultStatus<R> = when (this) {
    is ResultStatus.Success -> ResultStatus.Success(transform(data), warning)
    is ResultStatus.Failure -> this
    ResultStatus.Empty -> ResultStatus.Empty
    ResultStatus.Loading -> ResultStatus.Loading
}


val <T> ResultStatus<T>.data: T? get() = (this as? ResultStatus.Success)?.data
val ResultStatus<*>.error: AppException? get() = (this as? ResultStatus.Failure)?.error
val <T> ResultStatus<T>.isLoading: Boolean get() = this is ResultStatus.Loading
val <T> ResultStatus<T>.isSuccess: Boolean get() = this is ResultStatus.Success
val <T> ResultStatus<T>.isEmpty: Boolean get() = this is ResultStatus.Empty
val <T> ResultStatus<T>.isFailure: Boolean get() = this is ResultStatus.Failure
