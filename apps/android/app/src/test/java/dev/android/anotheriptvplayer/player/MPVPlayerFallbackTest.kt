package dev.android.anotheriptvplayer.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MPVPlayerFallbackTest {

    @Test
    fun detectsMediaCodecFallbackLogs() {
        assertTrue(
            MPVPlayer.isHardwareCodecFallbackLog(
                prefix = "ffmpeg/video",
                text = "av1_mediacodec: Unsupported or unknown profile",
            ),
        )
        assertTrue(
            MPVPlayer.isHardwareCodecFallbackLog(
                prefix = "ffmpeg/video",
                text = "av1_mediacodec: MediaCodec 0x0 failed to start",
            ),
        )
        assertTrue(
            MPVPlayer.isHardwareCodecFallbackLog(
                prefix = "vd",
                text = "Falling back to software decoding.",
            ),
        )
        assertFalse(
            MPVPlayer.isHardwareCodecFallbackLog(
                prefix = "ffmpeg/audio",
                text = "eac3_mediacodec failed",
            ),
        )
        assertFalse(
            MPVPlayer.isHardwareCodecFallbackLog(
                prefix = "ffmpeg/video",
                text = "libdav1d: Frame size limit reduced",
            ),
        )
    }

    @Test
    fun softwareDecodeActiveOnlyOnceVideoOutIsReadyAndHwdecMissing() {
        assertFalse(
            MPVPlayer.isSoftwareDecodeActive(
                hwdecCurrent = "no",
                sawFallbackLog = true,
                hasVideoOut = false,
            ),
        )
        assertFalse(
            MPVPlayer.isSoftwareDecodeActive(
                hwdecCurrent = "mediacodec-copy",
                sawFallbackLog = true,
                hasVideoOut = true,
            ),
        )
        assertFalse(
            MPVPlayer.isSoftwareDecodeActive(
                hwdecCurrent = "mediacodec",
                sawFallbackLog = false,
                hasVideoOut = true,
            ),
        )
        assertTrue(
            MPVPlayer.isSoftwareDecodeActive(
                hwdecCurrent = "no",
                sawFallbackLog = false,
                hasVideoOut = true,
            ),
        )
        assertTrue(
            MPVPlayer.isSoftwareDecodeActive(
                hwdecCurrent = null,
                sawFallbackLog = true,
                hasVideoOut = true,
            ),
        )
    }

    @Test
    fun identifiesFireTvHardware() {
        assertTrue(MPVPlayer.isAmazonFireDevice(manufacturer = "Amazon", model = "AFTSS"))
        assertTrue(MPVPlayer.isAmazonFireDevice(manufacturer = "unknown", model = "AFTMM"))
        assertFalse(MPVPlayer.isAmazonFireDevice(manufacturer = "Google", model = "Pixel 8a"))
    }
}
