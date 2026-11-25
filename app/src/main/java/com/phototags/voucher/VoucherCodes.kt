package com.phototags.voucher

import java.security.SecureRandom
import java.util.Locale

object VoucherCodes {
    const val CODE_LENGTH = 8
    const val MAX_BATCH_SIZE = 300
    // O/0 and I/1 are omitted to make manual entry easier.
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun generate(count: Int, existing: Collection<String>, random: SecureRandom = SecureRandom()): List<String> {
        require(count in 1..MAX_BATCH_SIZE)
        val used = existing.map { normalize(it) }.toHashSet()
        val result = mutableListOf<String>()
        var attempts = 0
        while (result.size < count) {
            check(++attempts <= count * 1000) { "Unable to generate unique vouchers" }
            val code = CharArray(CODE_LENGTH) { ALPHABET[random.nextInt(ALPHABET.length)] }.concatToString()
            if (code.none(Char::isDigit) || code.none(Char::isLetter)) continue
            if (used.add(code)) result += code
        }
        return result
    }

    // Preserve normalization of vouchers created by older releases.
    fun normalize(value: String): String = value.trim().uppercase(Locale.US).replace(" ", "")
}
