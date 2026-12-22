package io.github.lee.kmp.apps.brick.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.lee.brick.kmp.session.LogoutReason
import io.github.lee.brick.kmp.ui.theme.BrickTheme
import org.koin.compose.viewmodel.koinViewModel

/**
 * 登录页：**根级页面**，不在 NavHost 里。
 *
 * 为什么不做成一条路由：登录态是"整棵树要不要存在"的开关，不是栈里的一层。
 * 放进 NavHost 就得在退出登录时 `popUpTo(0)` 清栈、登录成功时再清一次，
 * 每加一个入口都要记得清；改成按 `SessionState` 分支渲染后，栈天然是空的。
 *
 * 页面只收回调、只读 VM 状态：`@Preview` 里套一个假 VM 就能单独预览。
 *
 * @param reason 上一次为什么退出登录（由 `AppRoot` 从 `SessionState.LoggedOut` 带下来）。
 *   只有 [LogoutReason.EXPIRED] / [LogoutReason.REVOKED] 才需要在页面上解释一句，
 *   用户自己点退出的不需要被再通知一次"你退出了"。
 */
@Composable
fun LoginScreen(
    modifier: Modifier = Modifier,
    reason: LogoutReason = LogoutReason.NONE,
    vm: LoginViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsState()
    val spacing = BrickTheme.spacing
    val notice = reason.notice()

    // 密码框用 `OutlinedSecureTextField`：Compose 1.9 起 `PasswordVisualTransformation` 已 deprecated，
    // 官方给的安全输入入口只吃 `TextFieldState`（它自己负责遮蔽、禁复制/截图等平台行为）。
    // 文本因此由这个 state 持有，单向同步给 VM——VM 仍是"提交时唯一的数据来源"，但不再逐字符回写；
    // 预填值取自 VM 的演示常量，两边不会漂。
    val passwordState = remember { TextFieldState(LoginViewModel.DEMO_PASSWORD) }
    LaunchedEffect(passwordState, vm) {
        snapshotFlow { passwordState.text.toString() }.collect(vm::onPasswordChange)
    }

    Scaffold(modifier = modifier) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(horizontal = spacing.screenEdge, vertical = spacing.xl),
            verticalArrangement = Arrangement.spacedBy(spacing.lg),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text("登录", style = MaterialTheme.typography.headlineSmall)
                if (notice != null) {
                    // 过期/被踢是"系统把你送回来"，必须解释，否则用户会以为自己点错了
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Text(
                    text = "演示账号 demo / 123456，密码错一次能看到业务码 1001 的处理",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = state.username,
                onValueChange = vm::onUsernameChange,
                label = { Text("账号") },
                singleLine = true,
                enabled = !state.submitting,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedSecureTextField(
                state = passwordState,
                label = { Text("密码") },
                enabled = !state.submitting,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            val error = state.error
            if (error != null) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Button(
                onClick = vm::submit,
                enabled = !state.submitting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.submitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text("登录")
                }
            }

            Text(
                text = "token 存在各平台的 SecretStore 里（Android Keystore / iOS Keychain / 桌面 0600 文件），" +
                    "杀掉进程重开仍然是登录态",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Start),
            )
        }
    }
}

/**
 * 退出原因 → 页面提示文案。
 *
 * 文案属于 UI 语言，所以不放 `brick_session`；那边只给原因码。
 * `NONE` / `USER` 返回 null：本来就没登录过、或者用户自己点的退出，都不需要解释。
 */
private fun LogoutReason.notice(): String? = when (this) {
    LogoutReason.NONE, LogoutReason.USER -> null
    LogoutReason.EXPIRED -> "登录已过期，请重新登录"
    LogoutReason.REVOKED -> "账号已在其他设备登录，或登录状态被停用"
}
