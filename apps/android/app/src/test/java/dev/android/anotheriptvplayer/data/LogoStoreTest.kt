package dev.android.anotheriptvplayer.data

import dev.android.anotheriptvplayer.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LogoStoreTest {

    @Test
    fun formatPresetLabelStripsNumericPrefixExtensionAndSeparators() {
        assertEquals("London FC Crest", LogoStore.formatPresetLabel("london-fc-crest.webp"))
        assertEquals("Manchester Blue Crest", LogoStore.formatPresetLabel("manchester-blue-crest.webp"))
        assertEquals("Manchester Red Crest", LogoStore.formatPresetLabel("manchester-red-crest.webp"))
        assertEquals("Merseyside Blue Crest", LogoStore.formatPresetLabel("merseyside-blue-crest.webp"))
        assertEquals("Merseyside Red Crest", LogoStore.formatPresetLabel("merseyside-red-crest.webp"))
        assertEquals("North East London Crest", LogoStore.formatPresetLabel("north-east-london-crest.webp"))
        assertEquals("Tyneside Crest", LogoStore.formatPresetLabel("tyneside-crest.webp"))
        assertEquals("West Midlands Village Crest", LogoStore.formatPresetLabel("west-midlands-village-crest.webp"))
        assertEquals("FC Barcelona", LogoStore.formatPresetLabel("08-fc_barcelona.PNG"))
    }

    @Test
    fun resolveSelectionPrefersExistingPresetThenExistingFileThenDefault() {
        val fakeFile = File("logo_123.img")

        val preset = LogoStore.resolveSelection(
            presetUri = "file:///android_asset/logos/01_arsenal.png",
            fileName = null,
            presetExists = { true },
            fileResolver = { null },
        )
        assertTrue(preset is LogoSource.Preset)
        assertEquals("Arsenal", (preset as LogoSource.Preset).label)
        assertEquals("file:///android_asset/logos/01_arsenal.png", preset.toDisplayModel())

        val missingPresetWithFile = LogoStore.resolveSelection(
            presetUri = "file:///android_asset/logos/missing.png",
            fileName = "logo_123.img",
            presetExists = { false },
            fileResolver = { fakeFile },
        )
        assertTrue(missingPresetWithFile is LogoSource.LocalFile)
        assertEquals(fakeFile, missingPresetWithFile.toDisplayModel())

        val fallback = LogoStore.resolveSelection(
            presetUri = "file:///android_asset/logos/missing.png",
            fileName = "missing.img",
            presetExists = { false },
            fileResolver = { null },
        )
        assertEquals(LogoSource.Default, fallback)
        assertEquals(R.drawable.badge, fallback.toDisplayModel())
    }
}
