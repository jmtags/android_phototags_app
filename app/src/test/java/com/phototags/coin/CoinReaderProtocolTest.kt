package com.phototags.coin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoinReaderProtocolTest {
    @Test
    fun decoderBuffersPartialLinesAndReturnsCompleteLines() {
        val decoder = NewlineMessageDecoder()

        assertTrue(decoder.append("{\"type\":\"coin\"").isEmpty())
        assertEquals(listOf("{\"type\":\"coin\",\"value\":1}"), decoder.append(",\"value\":1}\n"))
    }

    @Test
    fun decoderReturnsMultipleLinesFromOneChunk() {
        val decoder = NewlineMessageDecoder()

        assertEquals(
            listOf("{\"type\":\"status\",\"total\":6}", "", "{\"type\":\"reset\",\"total\":0}"),
            decoder.append("{\"type\":\"status\",\"total\":6}\n\n{\"type\":\"reset\",\"total\":0}\n"),
        )
    }

    @Test
    fun parserAcceptsSupportedMessages() {
        assertEquals(CoinReaderMessage.Coin(5, 6), CoinMessageParser.parse("""{"type":"coin","value":5,"total":6}"""))
        assertEquals(CoinReaderMessage.Status(36), CoinMessageParser.parse("""{"type":"status","total":36}"""))
        assertEquals(CoinReaderMessage.Reset(0), CoinMessageParser.parse("""{"type":"reset","total":0}"""))
        assertEquals(
            CoinReaderMessage.DeviceError("unknown_command", null),
            CoinMessageParser.parse("""{"type":"error","message":"unknown_command"}"""),
        )
    }

    @Test
    fun parserRejectsMalformedAndUnsupportedInput() {
        assertTrue(CoinMessageParser.parse("""{"type":"coin","value":2,"total":2}""") is CoinReaderMessage.Invalid)
        assertTrue(CoinMessageParser.parse("""{"type":"coin","value":1,"total":-1}""") is CoinReaderMessage.Invalid)
        assertTrue(CoinMessageParser.parse("""{"type":"hello"}""") is CoinReaderMessage.Unsupported)
        assertTrue(CoinMessageParser.parse("{nope") is CoinReaderMessage.Invalid)
        assertEquals(CoinReaderMessage.Blank, CoinMessageParser.parse(""))
    }
}
