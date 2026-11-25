package com.phototags.print

import com.phototags.print.CanonBjRaster3TestJob.ImageMode
import com.phototags.print.CanonBjRaster3TestJob.MediaType
import com.phototags.print.CanonBjRaster3TestJob.PaperSize
import com.phototags.print.CanonBjRaster3TestJob.PhotoPrintSpeed
import org.junit.Assert.*
import org.junit.Test

class CanonPhotoProfileTest {
    private fun command(setup: ByteArray, id: Int): ByteArray {
        var offset = 0
        while (offset < setup.size) {
            check(setup[offset] == 0x1b.toByte())
            val size = (setup[offset + 3].toInt() and 255) or ((setup[offset + 4].toInt() and 255) shl 8)
            if (setup[offset + 2].toInt() == id) return setup.copyOfRange(offset + 5, offset + 5 + size)
            offset += 5 + size
        }
        error("Missing Canon command $id")
    }

    private fun setup(media: MediaType, speed: PhotoPrintSpeed, paper: PaperSize = PaperSize.PHOTO_4R,
                      mode: ImageMode = ImageMode.COLOR) =
        CanonBjRaster3TestJob.createImageSetup(mode, paper, media, speed)

    @Test fun defaultPhotoModeUsesSupported600DpiOnEveryPaper() {
        for (paper in PaperSize.entries) for (media in listOf(MediaType.GLOSSY_PHOTO, MediaType.MATTE_PHOTO)) {
            val header = setup(media, CanonBjRaster3TestJob.DEFAULT_PHOTO_PRINT_SPEED, paper)
            assertArrayEquals(byteArrayOf(2, 0x58, 2, 0x58), command(header, 0x64))
            assertEquals("CMY", command(header, 0x4c).toString(Charsets.US_ASCII))
            val inks = command(header, 0x74)
            assertEquals(0x80, inks[1].toInt() and 255)
            assertArrayEquals(byteArrayOf(0, 0, 0), inks.copyOfRange(3, 6)) // no pigment black on photo media
            for (slot in 1..3) assertArrayEquals(byteArrayOf(2, 0, 4), inks.copyOfRange(3 + slot * 3, 6 + slot * 3))
            assertEquals(paper.canonCode, command(header, 0x50)[1].toInt() and 255)
            assertEquals(media.pageCode, command(header, 0x50)[3].toInt() and 255)
        }
    }

    @Test fun fastPhotoCannotReintroduceUnsupported300DpiPhotoMedia() {
        for (media in listOf(MediaType.GLOSSY_PHOTO, MediaType.MATTE_PHOTO)) {
            val header = setup(media, PhotoPrintSpeed.FAST)
            assertArrayEquals(byteArrayOf(2, 0x58, 2, 0x58), command(header, 0x64))
            assertArrayEquals(byteArrayOf(0x30, media.colorCode.toByte(), 2), command(header, 0x63))
            assertEquals("CMY", command(header, 0x4c).toString(Charsets.US_ASCII))
        }
    }

    @Test fun bestPhotoKeepsSupportedHighQualityProfile() {
        val header = setup(MediaType.GLOSSY_PHOTO, PhotoPrintSpeed.BEST)
        assertArrayEquals(byteArrayOf(2, 0x58, 2, 0x58), command(header, 0x64))
        assertArrayEquals(byteArrayOf(0x30, 5, 3), command(header, 0x63))
    }

    @Test fun plainColorRetains300DpiCmykForAllSpeedPreferences() {
        for (speed in PhotoPrintSpeed.entries) {
            val header = setup(MediaType.PLAIN, speed)
            assertArrayEquals(byteArrayOf(1, 0x2c, 1, 0x2c), command(header, 0x64))
            assertEquals("CMYK", command(header, 0x4c).toString(Charsets.US_ASCII))
            assertArrayEquals(byteArrayOf(0x30, 0, 1), command(header, 0x63))
        }
    }

    @Test fun monochromeRetainsWorkingAdminTestModeEvenWithSavedPhotoMedia() {
        for (media in MediaType.entries) for (speed in PhotoPrintSpeed.entries) {
            val header = setup(media, speed, PaperSize.A4, ImageMode.BLACK_AND_WHITE)
            assertArrayEquals(byteArrayOf(1, 0x2c, 1, 0x2c), command(header, 0x64))
            assertEquals("K", command(header, 0x4c).toString(Charsets.US_ASCII))
            assertArrayEquals(byteArrayOf(0x31, 0, 1), command(header, 0x63))
        }
    }

    @Test fun validationRejectsOldBalancedHybridEvenWithAllRequiredMarkers() {
        val header = setup(MediaType.GLOSSY_PHOTO, PhotoPrintSpeed.BALANCED)
        val raster = byteArrayOf(0x1b, 0x28, 0x46, 8, 0, -128, -128, -128, -128, -128, -128, -128, -128)
        val bytes = CanonBjRaster3TestJob.createStartJob() + CanonBjRaster3TestJob.createModeShift() +
            header + raster + raster + raster + CanonBjRaster3TestJob.createEndJob()
        val supported = CanonBjRaster3TestJob.ImageJob(bytes, ImageMode.COLOR, PaperSize.PHOTO_4R,
            MediaType.GLOSSY_PHOTO, "CMY", 600, 2, 0, 0, 0, PhotoPrintSpeed.BALANCED, 8, 8, 8, 8, 1)
        assertTrue(CanonBjRaster3TestJob.validateImageJob(supported).valid)
        assertFalse(CanonBjRaster3TestJob.validateImageJob(supported.copy(dpi = 300)).valid)
        assertFalse(CanonBjRaster3TestJob.validateImageJob(supported.copy(channels = "CMYK", bitsPerPixel = 1)).valid)
    }
}
