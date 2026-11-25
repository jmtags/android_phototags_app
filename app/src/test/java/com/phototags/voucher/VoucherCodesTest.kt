package com.phototags.voucher

import org.junit.Assert.*
import org.junit.Test
import java.security.SecureRandom

class VoucherCodesTest {
    @Test fun fullBatchHasUniqueMixedCodesAndAvoidsExistingCodes() {
        val existing = VoucherCodes.generate(300, emptyList())
        val codes = VoucherCodes.generate(300, existing)
        assertEquals(300, codes.size)
        assertEquals(300, codes.toSet().size)
        assertTrue(codes.none { it in existing })
        codes.forEach { code ->
            assertEquals(8, code.length)
            assertTrue(code.all { it in VoucherCodes.ALPHABET })
            assertTrue(code.any(Char::isLetter))
            assertTrue(code.any(Char::isDigit))
        }
    }

    @Test fun retriesCollisionsIncludingWithinSameBatchAndSingleCharacterClasses() {
        val candidates = "AAAAAAAA22222222ABCD2345ABCD2345BCDE3456BCDE3456CDEF4567"
        val random = object : SecureRandom() {
            var offset = 0
            override fun nextInt(bound: Int): Int = VoucherCodes.ALPHABET.indexOf(candidates[offset++])
        }
        assertEquals(listOf("BCDE3456", "CDEF4567"), VoucherCodes.generate(2, listOf(" abcd2345 "), random))
    }

    @Test fun preservesLegacyManualCodeNormalization() {
        assertEquals("JM001", VoucherCodes.normalize(" jm 001 "))
        assertEquals("EVENT-019", VoucherCodes.normalize(" event-019 "))
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsEmptyBatch() {
        VoucherCodes.generate(0, emptyList())
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsOversizedBatch() {
        VoucherCodes.generate(301, emptyList())
    }

    @Test(expected = IllegalStateException::class) fun failsWithoutPartialBatchIfRandomSourceCannotProduceValidCode() {
        VoucherCodes.generate(1, emptyList(), object : SecureRandom() {
            override fun nextInt(bound: Int) = 0
        })
    }
}
