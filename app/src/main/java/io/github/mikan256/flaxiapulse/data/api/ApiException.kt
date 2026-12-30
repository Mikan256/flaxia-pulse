package io.github.mikan256.flaxiapulse.data.api

class ApiException(
    val status: Int,
    val errorCode: String? = null,
    override val message: String = if (errorCode != null) errorCode else "エラーが発生しました (HTTP $status)",
) : Exception(message)

fun ApiException.toUserMessage(): String = when {
    status == 401 -> "ログインが必要です"
    status == 429 -> "リクエストが多すぎます。しばらく待ってからお試しください"
    status == 410 || errorCode == "authentication_moved" ->
        "認証方式が変更されました。ログインボタンからログインしてください"
    !message.isNullOrBlank() && message != "HTTP $status" -> message
    else -> "エラーが発生しました (HTTP $status)"
}

fun Throwable.toUserMessage(): String = when (this) {
    is ApiException -> toUserMessage()
    is java.io.IOException -> "ネットワークエラーが発生しました。接続を確認してください"
    else -> "エラーが発生しました"
}
