package dev.local.veil.core

enum class LogSeverity { DEBUG, INFO, WARNING, ERROR, FATAL }

data class LogLine(val index: Int, val text: String, val severity: LogSeverity?)

object LogFilter {

    private val bracketed = listOf(
        "[debug]" to LogSeverity.DEBUG, "[info]" to LogSeverity.INFO,
        "[warning]" to LogSeverity.WARNING, "[warn]" to LogSeverity.WARNING,
        "[error]" to LogSeverity.ERROR, "[fatal]" to LogSeverity.FATAL, "[panic]" to LogSeverity.FATAL,
    )

    private val bare = mapOf(
        "DEBUG" to LogSeverity.DEBUG, "TRACE" to LogSeverity.DEBUG, "INFO" to LogSeverity.INFO,
        "WARN" to LogSeverity.WARNING, "WARNING" to LogSeverity.WARNING,
        "ERROR" to LogSeverity.ERROR, "FATAL" to LogSeverity.FATAL, "PANIC" to LogSeverity.FATAL,
    )

    fun severityOf(line: String): LogSeverity? {
        bracketed.firstOrNull { line.contains(it.first, ignoreCase = true) }?.let { return it.second }

        var i = 0
        val length = line.length
        while (i < length) {
            while (i < length && !isAsciiLetter(line[i])) i++
            val start = i
            while (i < length && isAsciiLetter(line[i])) i++
            val tokenLen = i - start
            if (tokenLen in 4..7) {
                bare[line.substring(start, i)]?.let { return it }
            }
        }
        return null
    }

    private fun isAsciiLetter(ch: Char): Boolean = ch in 'A'..'Z' || ch in 'a'..'z'

    fun withoutAnsi(text: String): String {
        if ('\u001B' !in text) return text
        val out = StringBuilder(text.length)
        var i = 0
        val length = text.length
        while (i < length) {
            val ch = text[i]
            if (ch == '\u001B') {
                i++
                if (i < length && text[i] == '[') {
                    i++
                    while (i < length && text[i] !in '@'.code.toChar()..'~'.code.toChar()) {
                        i++
                    }
                    if (i < length) i++
                }
                continue
            }
            out.append(ch)
            i++
        }
        return out.toString()
    }

    fun parse(text: String): List<LogLine> {
        if (text.isEmpty()) return emptyList()
        val trimmed = withoutAnsi(text).trimEnd('\n')
        var inherited: LogSeverity? = null
        val result = ArrayList<LogLine>()
        var start = 0
        var index = 0
        while (true) {
            val end = trimmed.indexOf('\n', start)
            val line = if (end == -1) trimmed.substring(start) else trimmed.substring(start, end)
            val own = severityOf(line)
            if (own != null) inherited = own
            result += LogLine(index++, line, own ?: inherited)
            if (end == -1) break
            start = end + 1
        }
        return result
    }

    fun apply(lines: List<LogLine>, query: String, minimum: LogSeverity?): List<LogLine> {
        val needle = query.trim()
        if (needle.isEmpty() && minimum == null) return lines
        return lines.filter { line ->

            (minimum == null || line.severity == null || line.severity >= minimum) &&
                (needle.isEmpty() || line.text.contains(needle, ignoreCase = true))
        }
    }
}
