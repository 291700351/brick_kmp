# server（演示后端）

不是脚手架留下的 Hello World，而是把客户端那套约定放到**真 HTTP** 上验证一遍：
信封、401 → 刷新 → 重放、分页游标、图片走真实字节流、浏览器跨域。
`MockEngine` 再像真后端，也绕过了网络栈、内容协商、CORS、并发这几样只在真 socket 上才暴露的东西。

启动：`./gradlew :server:run`，默认 `http://0.0.0.0:8080`；`PORT=8099 ./gradlew :server:run` 可换端口
（容器平台都由环境变量指派端口，写死 8080 的镜像在那里起不来）。

## 路由

| 方法 | 路径 | 说明 |
|------|------|------|
| `POST` | `/auth/login` | 请求 `{username,password}`；`demo` / `123456`。密码错回 **HTTP 200 + code 1001** |
| `POST` | `/auth/refresh` | 请求 `{refreshToken}`。一次性，换过即失效；被拒一律 **HTTP 401** |
| `GET` | `/auth/me` | 要 `Authorization: Bearer <access>`。没带/不认/用光 → **401**（客户端据此触发刷新） |
| `GET` | `/demo/items?size=&cursor=` | 分页信封；`cursor` 是"下一条的偏移量"，到底了 `nextCursor = null` |
| `GET` | `/demo/cover/{id}.png` | 144×96 PNG，按 id 取色。字节由 `:core` 的 `DemoCover` 生成（与 App 的 MockEngine 同一份编码器） |
| `GET` | `/health` | `{"status":"ok"}`，给容器探活用（不打请求日志） |
| `GET` | `/` | 脚手架留下的 greet，保留是为了 `core` 的 `sayHello` 有真出口 |

响应一律是 `brick_foundation` 的 `ApiResponse`：`{"code":0,"msg":"ok","data":{...}}`。
错误也是信封——客户端 `apiCall` 只认这个形状，回 HTML 会把真正的原因埋掉。

## 会话状态机（为什么不是无脑返回固定 JSON）

| 变量 | 值 | 效果 |
|------|-----|------|
| access token 可用次数 | 2 | 第 3 次带 token 请求必然 401，逼客户端走刷新 |
| refresh 链预算 | 2 次 | 第 3 次刷新明确 401（body `code` 1002），客户端强制登出 |

状态在**进程内存**里，用 `Mutex` 串起来：Netty 是多线程跑 handler 的，`accessUsesLeft--`
这种读-改-写不加锁会在并发下丢更新。重启即清空、多实例不共享——真项目这里要换 Redis，
否则负载均衡把请求分到另一台实例就是"刚登录就 401"。

## 把 App 切到真后端

`app/shared/.../di/AppModule.kt` 里三行：

```kotlin
// 1) baseUrl 换成真地址（模拟器连宿主机是 10.0.2.2，真机是局域网 IP）
private const val DEMO_BASE_URL = "http://10.0.2.2:8080"

// 2) 两个 createMockClient(...) 换成 createHttpClient(...)
single<HttpClient>(named(AUTH_RAW_CLIENT)) { createHttpClient(logLevel = ...) }
single<HttpClient> { createHttpClient(tokenProvider = get(), logLevel = ...) }

// 3) MockClient.kt / DemoBackend.kt 删掉
```

图片不用改：`BrickImageProvider` 拿的就是那个 `HttpClient`，封面地址是服务端下发的绝对地址，
换域名时客户端不用动（这也是为什么 `coverUrl` 由服务端拼）。

## 演示限定的三处

- **CORS `anyHost()`**：只适合演示。真项目按环境列白名单；一旦要带 cookie 凭证，
  通配符 `*` 在浏览器里本身就是非法的，等于接口整个不可用。
- **封面地址从 `request.origin` 推导**：手机连局域网 IP、模拟器连 `10.0.2.2` 都能拿到可用地址；
  但在反向代理后面要装 `XForwardedHeaders` 才能拿到外部域名（这里没装，因为本地没代理）。
- **没有鉴权中间件**：`/auth/me` 用手写的 `Authorization` 解析，够演示；真项目用 Ktor
  `Authentication` + JWT 验证，别照抄这里的写法。
