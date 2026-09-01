package io.merman

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform