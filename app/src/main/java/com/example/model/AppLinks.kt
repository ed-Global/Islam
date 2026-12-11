package com.example.model

object AppLinks {
  const val DEVELOPER_TELEGRAM_URL = "https://t.me/desha_software"
  const val SHARE_URL = "https://github.com/ed-Global/Islam/releases/latest"

  fun buildShareAppText(): String =
    "تطبيق أذكاري: أذكار ومصحف وتفسير ومواقيت الصلاة، يعمل بدون إنترنت.\n$SHARE_URL"
}
