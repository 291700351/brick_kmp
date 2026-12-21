# brick_session

登录态：token 存哪、谁刷新、登出清什么。同时就是 `brick_network` 要的 `TokenProvider`。

**为什么单独一个模块**：`brick_secrets` 只管"怎么安全地存一个字符串"，`brick_network` 只认
`TokenProvider` 接口，两边都不该知道"登录"这件事。中间的这段逻辑（状态机、单飞刷新、登出顺序）
放哪儿都别扭——放 app 里每个项目抄一遍，放 network 里就把它和 Keystore 绑死了。

## 文件构成

| 文件               | 内容                                                                 |
|--------------------|----------------------------------------------------------------------|
| `Session.kt`       | `TokenPair`、`SessionState`（Unknown / LoggedOut / LoggedIn）、`Session` 接口 |
| `SecretSession.kt` | 用 `SecretStore` 落盘的实现，同时实现 `TokenProvider`，刷新单飞         |

## 用法

```kotlin
val session = SecretSession(
    secrets = FileSecretStore(dir),            // 平台各自的 SecretStore：Keystore / Keychain / 0600 文件
    refreshCall = { rt -> api.refresh(rt) },   // 用**不带** BrickAuth 的客户端实现
    onCleared = { cache.clear(); db.close() }, // 登出要清什么，在这里一次说清
)

session.restore()                              // 进程启动时读一次本地登录态
val client = createHttpClient(tokenProvider = session)

when (val s = session.state.value) {           // UI 跟这个状态走
    SessionState.Unknown -> ShowSplash()
    SessionState.LoggedOut -> ShowLogin()
    is SessionState.LoggedIn -> ShowHome(s.userTag)
}
```

## 四个刻意的设计

- **`Unknown` 这一档必须有**。进程刚起来、secrets 还没读完时，既不能说已登录也不能说未登录，
  少了这一档首帧会闪一下登录页再跳回来。
- **内存里留一份 token**。`accessToken()` 每个请求都调；Android 上每次读 secrets 要过 Keystore
  加解密（几十毫秒），首屏十几个请求叠起来就是可见卡顿。副本只在 login / refresh / logout / restore 时同步。
- **刷新单飞**。`BrickAuth` 已经把并发 401 串行化了，但刷新还可能被定时续期、push 后主动续期触发；
  这里靠"进锁前记下 refresh token，进锁后发现变了就说明别人刷过了"再挡一层——不重复打后端，
  更不会拿旧 refresh token 把新凭证顶掉。
- **登出先改状态、再删磁盘、最后清派生数据**。顺序反了会出现"token 已删但请求还在飞"的 401 风暴，
  或者"清完缓存但 UI 还以为登录着"的中间态。

## 边界

- `refreshCall` 返回 `null` 表示刷新失败（网络错误 / refresh token 过期）。此时 `refresh()` 返回
  `false`，登录态**保持不动**——把用户踢下线的决定交给业务（可能只是临时断网）。
- 读 secrets 抛 `IllegalStateException`（Keystore 密钥失效）时按未登录处理，但**不删文件**：
  留着让下一次登录覆盖，比静默清掉更容易排查。
- 不做"过期前主动刷新"：要精确算过期时间就得注入时钟、处理时区与设备改时间，收益不抵复杂度。
  401 被动刷新已经覆盖绝大多数场景。

## 测试

```bash
./gradlew :brick_session:jvmTest
```

9 个用例：冷启动未登录、login 后状态与 token 同时就绪、重启后从 secrets 恢复、
logout 的顺序（清派生数据时状态已是未登录）与 secrets 清空、刷新成功换 token 并落盘、
没有 refresh token 时不发请求、并发 5 次刷新只真的刷一次、刷新失败保持原 token、
secrets 解不开时按未登录处理。
