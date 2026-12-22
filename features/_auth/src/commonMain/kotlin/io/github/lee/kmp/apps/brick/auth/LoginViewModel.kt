package io.github.lee.kmp.apps.brick.auth

import io.github.lee.brick.kmp.foundation.ResultStatus
import io.github.lee.brick.kmp.session.Session
import io.github.lee.brick.kmp.vm.BaseViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 登录页 VM。
 *
 * 只做三件事：收输入、调仓库、把拿到的 [io.github.lee.brick.kmp.session.TokenPair] 交给 [Session]。
 *
 * **登录成功后不在这里跳页**：`Session.login()` 会把状态推到 `LoggedIn`，
 * 根页面（`AppRoot`）按 `SessionState` 决定渲染登录页还是主界面。VM 一旦自己跳页，
 * "谁能看到主界面"就有两个来源，退出登录时会漏掉一处。
 *
 * 预填 `demo / 123456`：演示用的账号写在 mock 后端里，省得每次手打。
 */
class LoginViewModel(
    private val repo: AuthRepository,
    private val session: Session,
) : BaseViewModel() {

    data class UiState(
        val username: String = DEMO_USERNAME,
        val password: String = DEMO_PASSWORD,
        /** 请求在飞：按钮转圈 + 输入框禁用，避免连点发出两次登录。 */
        val submitting: Boolean = false,
        /** 给用户看的一句话；null 表示没有错误。 */
        val error: String? = null,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun onUsernameChange(value: String) {
        // 一改输入就清掉上一条错误：否则"密码不对"会一直挂在那儿，看起来像新输入也错了
        _state.update { it.copy(username = value, error = null) }
    }

    fun onPasswordChange(value: String) {
        _state.update { it.copy(password = value, error = null) }
    }

    fun submit() {
        val current = _state.value
        if (current.submitting) return

        val username = current.username.trim()
        if (username.isEmpty() || current.password.isEmpty()) {
            _state.update { it.copy(error = "账号和密码都不能为空") }
            return
        }

        launchSafe {
            _state.update { it.copy(submitting = true, error = null) }
            when (val result = repo.login(username, current.password)) {
                is ResultStatus.Success -> {
                    // 落盘 + 状态切换都在 Session 里；这里改 submitting 没意义——
                    // 状态一变，这个页面连同 VM 立刻离开组合树
                    session.login(result.data)
                }

                is ResultStatus.Failure -> _state.update {
                    it.copy(submitting = false, error = result.error.msg)
                }

                // 登录接口返回成功但没有 data：后端契约出问题，别静默当成功
                ResultStatus.Empty, ResultStatus.Loading -> _state.update {
                    it.copy(submitting = false, error = "登录失败：服务端没有返回凭证")
                }
            }
        }
    }

    companion object {
        /** 与 `MockClient` 里的演示账号保持一致；换成真后端时删掉预填。 */
        const val DEMO_USERNAME: String = "demo"
        const val DEMO_PASSWORD: String = "123456"
    }
}
