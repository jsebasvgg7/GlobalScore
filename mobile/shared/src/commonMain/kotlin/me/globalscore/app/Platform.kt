package me.globalscore.app

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform

expect fun initialBoldPaymentReference(): String?
