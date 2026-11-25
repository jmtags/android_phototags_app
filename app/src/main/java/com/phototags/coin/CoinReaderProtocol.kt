package com.phototags.coin

class NewlineMessageDecoder {
    private val pending = StringBuilder()

    fun append(chunk: String): List<String> {
        if (chunk.isEmpty()) return emptyList()
        pending.append(chunk)
        val lines = mutableListOf<String>()
        while (true) {
            val index = pending.indexOf("\n")
            if (index < 0) break
            val line = pending.substring(0, index).removeSuffix("\r")
            pending.delete(0, index + 1)
            lines += line
        }
        return lines
    }

    fun clear() {
        pending.clear()
    }
}

sealed class CoinReaderMessage {
    data class Coin(val value: Int, val total: Int) : CoinReaderMessage()
    data class Status(val total: Int) : CoinReaderMessage()
    data class Reset(val total: Int) : CoinReaderMessage()
    data class DeviceError(val message: String, val pulses: Int?) : CoinReaderMessage()
    data class Unsupported(val type: String) : CoinReaderMessage()
    data class Invalid(val reason: String) : CoinReaderMessage()
    object Blank : CoinReaderMessage()
}

object CoinMessageParser {
    private val validCoinValues = setOf(1, 5, 10, 20)

    fun parse(line: String): CoinReaderMessage {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return CoinReaderMessage.Blank

        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            return CoinReaderMessage.Invalid("Malformed JSON: invalid object")
        }

        val type = extractString(trimmed, "type").orEmpty()
        return when (type) {
            "coin" -> parseCoin(trimmed)
            "status" -> parseTotalOnly(trimmed)?.let { CoinReaderMessage.Status(it) }
                ?: CoinReaderMessage.Invalid("Status message missing a non-negative total")
            "reset" -> parseTotalOnly(trimmed)?.let { CoinReaderMessage.Reset(it) }
                ?: CoinReaderMessage.Invalid("Reset message missing a non-negative total")
            "error" -> CoinReaderMessage.DeviceError(
                message = extractString(trimmed, "message") ?: "unknown_error",
                pulses = extractInt(trimmed, "pulses"),
            )
            "" -> CoinReaderMessage.Unsupported("(missing)")
            else -> CoinReaderMessage.Unsupported(type)
        }
    }

    private fun parseCoin(json: String): CoinReaderMessage {
        if (!hasKey(json, "value")) return CoinReaderMessage.Invalid("Coin message missing value")
        if (!hasKey(json, "total")) return CoinReaderMessage.Invalid("Coin message missing total")
        val value = extractInt(json, "value") ?: Int.MIN_VALUE
        val total = extractInt(json, "total") ?: Int.MIN_VALUE
        if (value !in validCoinValues) return CoinReaderMessage.Invalid("Unsupported coin value: $value")
        if (total < 0) return CoinReaderMessage.Invalid("Coin message total must be non-negative")
        return CoinReaderMessage.Coin(value, total)
    }

    private fun parseTotalOnly(json: String): Int? {
        if (!hasKey(json, "total")) return null
        val total = extractInt(json, "total") ?: Int.MIN_VALUE
        return total.takeIf { it >= 0 }
    }

    private fun hasKey(json: String, name: String): Boolean =
        Regex(""""${Regex.escape(name)}"\s*:""").containsMatchIn(json)

    private fun extractString(json: String, name: String): String? =
        Regex(""""${Regex.escape(name)}"\s*:\s*"([^"]*)"""").find(json)?.groupValues?.get(1)

    private fun extractInt(json: String, name: String): Int? =
        Regex(""""${Regex.escape(name)}"\s*:\s*(-?\d+)""").find(json)?.groupValues?.get(1)?.toIntOrNull()
}
