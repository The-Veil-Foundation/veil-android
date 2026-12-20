package dev.local.veil.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

object AppLog {
    private val lines = MutableStateFlow(listOf("[info] Application session started"))
    fun event(name: String) = log(LogSeverity.INFO, name)
    fun debug(name: String) = log(LogSeverity.DEBUG, name)
    fun warn(name: String) = log(LogSeverity.WARNING, name)
    fun error(name: String) = log(LogSeverity.ERROR, name)

    fun log(level: LogSeverity, message: String) {
        val clean = LogFilter.withoutAnsi(message).trim()
        if (clean.isEmpty()) return
        val tag = when (level) {
            LogSeverity.DEBUG -> "[debug]"
            LogSeverity.INFO -> "[info]"
            LogSeverity.WARNING -> "[warn]"
            LogSeverity.ERROR -> "[error]"
            LogSeverity.FATAL -> "[fatal]"
        }
        lines.update { (it + "$tag $clean").takeLast(500) }
    }

    fun read(): String = lines.value.joinToString("\n")
    fun clear() { lines.value = emptyList() }
}
