package io.github.lee.kmp.apps.brick.server

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post

/**
 * 认证三条路由。
 *
 * 形状与 App 侧 `AuthApi` 一一对应：`/auth/login`、`/auth/refresh`、`/auth/me`。
 * 只有 `/auth/me` 要 `Authorization`——另外两条正是"还没有可用 token"时用的。
 */
fun Route.authRoutes(state: DemoState) {

    post("/auth/login") {
        val body = call.receive<LoginBody>()
        when (val grant = state.login(body.username, body.password)) {
            is TokenGrant.Granted -> call.respondOk(grant.tokens)
            is TokenGrant.Rejected -> call.respondBiz(grant.status, grant.code, grant.message)
        }
    }

    post("/auth/refresh") {
        val body = call.receive<RefreshBody>()
        when (val grant = state.refresh(body.refreshToken)) {
            is TokenGrant.Granted -> call.respondOk(grant.tokens)
            is TokenGrant.Rejected -> call.respondBiz(grant.status, grant.code, grant.message)
        }
    }

    get("/auth/me") {
        when (val outcome = state.me(call.request.headers[HttpHeaders.Authorization])) {
            is MeOutcome.Ok -> call.respondOk(outcome.me)
            MeOutcome.Unauthorized -> call.respondError(
                status = HttpStatusCode.Unauthorized,
                message = "access token 已过期",
            )
        }
    }
}
