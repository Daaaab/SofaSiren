package com.jk.sofasiren

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
