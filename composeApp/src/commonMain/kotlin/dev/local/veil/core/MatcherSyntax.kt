package dev.local.veil.core

internal object MatcherSyntax {
    fun ports(text: String): Pair<List<Int>, List<String>> {
        val ports = mutableListOf<Int>()
        val ranges = mutableListOf<String>()
        text.split(',', ' ', '\t', '\n').filter { it.isNotEmpty() }.forEach { piece ->
            val single = port(piece)
            if (single != null) {
                ports += single
            } else {
                portRange(piece)?.let { ranges += it }
            }
        }
        return ports to ranges
    }

    private fun port(token: String): Int? {
        if (token.isEmpty() || !token.all { it in '0'..'9' }) return null
        return token.toIntOrNull()?.takeIf { it in 1..65535 }
    }

    private fun portRange(token: String): String? {
        val colon = token.contains(':')
        val parts = token.split(if (colon) ':' else '-')
        if (parts.size != 2) return null
        val (lower, upper) = parts
        if (lower.isEmpty() && upper.isEmpty()) return null

        if ((lower.isEmpty() || upper.isEmpty()) && !colon) return null
        val low = if (lower.isEmpty()) null else port(lower) ?: return null
        val high = if (upper.isEmpty()) null else port(upper) ?: return null
        if (low != null && high != null && low > high) return null
        return "${low ?: ""}:${high ?: ""}"
    }

    fun corePorts(text: String): String? {
        val (ports, ranges) = ports(text)
        val pieces = ports.map { it.toString() } + ranges.map { range ->
            val (low, high) = range.split(':')
            "${low.ifEmpty { "1" }}-${high.ifEmpty { "65535" }}"
        }
        return pieces.joinToString(",").ifEmpty { null }
    }
}
