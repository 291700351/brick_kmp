plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.ktor)
}

group = "io.github.lee.kmp.apps.brick"
version = "1.0.0"
application {
    mainClass = "io.github.lee.kmp.apps.brick.ApplicationKt"
}

dependencies {
    // sayHello / DemoCover：与 App 共用的纯逻辑（封面编码器放这里，两边产出的字节才可比）
    api(project(":core"))
    // 信封 ApiResponse：和客户端**同一份**定义。foundation 是纯 Kotlin（不带 Ktor 客户端），
    // 所以服务端引它不会把 OkHttp 拖进来——这一点是能不能共用 ApiResponse 的关键
    implementation(project(":brick_foundation"))

    implementation(libs.logback)
    implementation(libs.ktor.serverCore)
    implementation(libs.ktor.serverNetty)
    // 响应/请求体自动按 JSON 协商：没有它就只能手拼 JSON 字符串
    implementation(libs.ktor.serverContentNegotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    // web 端（js / wasmJs）跑在浏览器里，跨端口就必须有 CORS，否则请求连发都发不出去
    implementation(libs.ktor.serverCors)
    // 兜底把异常转成信封，而不是 Ktor 默认的 HTML 错误页
    implementation(libs.ktor.serverStatusPages)
    implementation(libs.ktor.serverCallLogging)

    testImplementation(libs.ktor.serverTestHost)
    testImplementation(libs.ktor.client.content.negotiation)
    testImplementation(libs.kotlin.testJunit)
}
