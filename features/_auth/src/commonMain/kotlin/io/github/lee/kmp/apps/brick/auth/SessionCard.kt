package io.github.lee.kmp.apps.brick.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.lee.brick.kmp.foundation.ResultStatus
import io.github.lee.brick.kmp.session.LogoutReason
import io.github.lee.brick.kmp.session.Session
import io.github.lee.brick.kmp.session.SessionState
import io.github.lee.brick.kmp.ui.theme.BrickTheme
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * 会话面板：把"当前登录态 + 调一次受保护接口 + 退出登录"放在首页上，用来肉眼验收整条链路。
 *
 * 为什么不用 VM：状态只有"最近一次 [MeDto] / 错误文案"两个临时值，
 * 建一个 VM 反而要额外解释它为什么没有业务逻辑。**页面级临时状态就留在页面里**。
 *
 * 点「调用 /auth/me」第三次会看到日志里出现 `401 后已刷新并重放`——
 * mock 后端让每个 access token 只有 2 次有效，这是演示刷新链路最省事的做法。
 */
@Composable
fun SessionCard(modifier: Modifier = Modifier) {
    val session = koinInject<Session>()
    val repo = koinInject<AuthRepository>()
    val state by session.state.collectAsState()
    val spacing = BrickTheme.spacing
    val scope = rememberCoroutineScope()

    var busy by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        Text("会话（brick_session）", style = MaterialTheme.typography.titleMedium)

        Text(
            text = when (val current = state) {
                SessionState.Unknown -> "读取本地登录态中…"
                // 原因码也显示出来：这一行的作用就是让人一眼看出"是自己退出的还是被踢的"
                is SessionState.LoggedOut -> "未登录 · reason=${current.reason}"
                is SessionState.LoggedIn -> "已登录 · userTag=${current.userTag ?: "(未返回)"}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
            OutlinedButton(
                onClick = {
                    if (busy) return@OutlinedButton
                    scope.launch {
                        busy = true
                        lastResult = when (val result = repo.me()) {
                            is ResultStatus.Success ->
                                "200 · ${result.data.displayName}｜${result.data.note ?: ""}"

                            is ResultStatus.Failure ->
                                "失败 code=${result.error.code}｜${result.error.msg}"

                            ResultStatus.Empty -> "200 但 data 为空"
                            ResultStatus.Loading -> "请求中"
                        }
                        busy = false
                    }
                },
                enabled = !busy,
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("调用 /auth/me")
                }
            }

            TextButton(
                onClick = { scope.launch { session.logout() } },
                enabled = state is SessionState.LoggedIn,
            ) {
                Text("退出登录")
            }

            // 模拟"账号在别处登录/被停用"：业务侧主动踢人，走的是和 refresh 被拒同一条清理路径，
            // 只是原因码不同（登录页会显示另一句提示）
            TextButton(
                onClick = { scope.launch { session.expire(LogoutReason.REVOKED) } },
                enabled = state is SessionState.LoggedIn,
            ) {
                Text("模拟被踢")
            }
        }

        lastResult?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
