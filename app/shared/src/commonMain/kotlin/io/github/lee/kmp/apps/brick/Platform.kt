package io.github.lee.kmp.apps.brick

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
