package com.onthecrow.cmp_animation_playground

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform