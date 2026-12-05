package com.orokichi.pixeloperator.agent

import kotlinx.coroutines.TimeoutCancellationException

/** What the agent does after an error. Shown after the error message. */
enum class Recovery(val label: String) {
    RETRYING("再試行中"),
    ALTERNATIVE("別の方法を試行中"),
    STOPPED("停止しました"),
}

/** Kinds of failure, each with a short friendly message. */
enum class ErrorKind(val message: String) {
    GPU_FALLBACK("GPU を使えなかったため CPU に切り替えました"),
    MODEL_MISSING("モデルファイルが見つかりません。設定からダウンロードしてください"),
    MODEL_LOAD("モデルを読み込めませんでした"),
    OUT_OF_MEMORY("メモリが不足しました。他のアプリを閉じるか E2B をお試しください"),
    INFERENCE("Gemma の応答でエラーが発生しました"),
    TIMEOUT("Gemma の応答に時間がかかりすぎました"),
    UNREADABLE("次の操作を読み取れませんでした"),
    PLAN_PARSE("プランの変更を読み取れませんでした"),
    NODE_NOT_FOUND("操作する項目が画面に見つかりませんでした"),
    ACTION_FAILED("操作できませんでした"),
    INPUT_FAILED("文字を入力できませんでした"),
    APP_NOT_FOUND("そのアプリが見つかりませんでした"),
    DENIED("操作が拒否されました"),
    A11Y_DISCONNECTED("ユーザー補助サービスが切断されました。設定で有効にしてください"),
    STEP_LIMIT("ステップ上限に達しました"),
    UNKNOWN("予期しないエラーが発生しました"),
}

/** A user-facing error. [detail] is a sanitized technical note, shown collapsed. */
data class AgentError(
    val kind: ErrorKind,
    val recovery: Recovery,
    val message: String = kind.message,
    val detail: String = "",
    val at: Long = System.currentTimeMillis(),
) {
    val fatal: Boolean get() = recovery == Recovery.STOPPED
    /** One line for notifications: message + what happens next. */
    val line: String get() = "$message。${recovery.label}"
}

/** Thrown to end a run with a specific friendly error. */
class AgentException(val kind: ErrorKind, val detail: String = "", cause: Throwable? = null, val customMessage: String? = null) :
    RuntimeException(customMessage ?: kind.message, cause)

object ErrorClassifier {
    fun classify(t: Throwable): AgentError {
        val detail = detailOf(t)
        val kind = when {
            t is AgentException -> return AgentError(t.kind, Recovery.STOPPED, t.customMessage ?: t.kind.message, t.detail.ifBlank { detailOf(t.cause) })
            t is OutOfMemoryError || t.cause is OutOfMemoryError -> ErrorKind.OUT_OF_MEMORY
            t is TimeoutCancellationException -> ErrorKind.TIMEOUT
            (t.message ?: "").contains("ユーザー補助") -> ErrorKind.A11Y_DISCONNECTED
            (t.message ?: "").contains("ダウンロードされていません") -> ErrorKind.MODEL_MISSING
            (t.message ?: "").contains("モデルを読み込めません") -> ErrorKind.MODEL_LOAD
            looksLikeMemory(t) -> ErrorKind.OUT_OF_MEMORY
            else -> ErrorKind.UNKNOWN
        }
        return AgentError(kind, Recovery.STOPPED, detail = detail)
    }

    private fun looksLikeMemory(t: Throwable): Boolean {
        val m = (t.message ?: "").lowercase()
        return "out of memory" in m || "oom" in m.split(Regex("\\W+")) || "failed to allocate" in m
    }

    /** Short sanitized technical note: exception type and first message line, no stack trace or JSON. */
    fun detailOf(t: Throwable?): String {
        if (t == null) return ""
        val first = (t.message ?: "").lines().firstOrNull().orEmpty()
        val msg = Humanizer.plain(first, 160)
        val type = t.javaClass.simpleName.ifBlank { "Error" }
        return if (msg.isBlank()) type else "$type: $msg"
    }

    /** Maps a failed tool result to a recoverable error, or null on success. */
    fun fromToolResult(result: String): AgentError? {
        val r = result.lowercase()
        val kind = when {
            r.startsWith("ok") || r.startsWith("waited") || r == "done" || r == "finished" -> return null
            "declined" in r -> ErrorKind.DENIED
            "no text field" in r || "did not accept text" in r || "could not confirm the text" in r -> ErrorKind.INPUT_FAILED
            "not on the current screen" in r -> ErrorKind.NODE_NOT_FOUND
            "no app named" in r || "cannot be launched" in r -> ErrorKind.APP_NOT_FOUND
            r.startsWith("error") || r.startsWith("refused") -> ErrorKind.ACTION_FAILED
            else -> return null
        }
        val message = if (kind == ErrorKind.ACTION_FAILED || kind == ErrorKind.INPUT_FAILED) Humanizer.failure(result) ?: kind.message else kind.message
        return AgentError(kind, Recovery.ALTERNATIVE, message)
    }
}
