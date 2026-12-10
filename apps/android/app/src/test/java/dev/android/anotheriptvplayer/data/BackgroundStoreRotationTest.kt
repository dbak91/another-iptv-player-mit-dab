package dev.android.anotheriptvplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackgroundStoreRotationTest {

    @Test
    fun defaultSlotSpecsPickTaggedDefaultRotationImagesFirst() {
        val presets = listOf(
            "file:///android_asset/backgrounds/aurora_slate.webp",
            "file:///android_asset/backgrounds/chimp_grass.jpg",
            "file:///android_asset/backgrounds/default_rotation_1.jpg",
            "file:///android_asset/backgrounds/default_rotation_2.jpg",
            "file:///android_asset/backgrounds/default_rotation_3.jpg",
            "file:///android_asset/backgrounds/default_rotation_4.jpg",
            "file:///android_asset/backgrounds/midnight_navy.webp",
        )

        val slots = BackgroundStore.buildDefaultSlotSpecs(presets)

        assertEquals(4, slots.size)
        assertEquals(
            listOf(
                "file:///android_asset/backgrounds/default_rotation_1.jpg",
                "file:///android_asset/backgrounds/default_rotation_2.jpg",
                "file:///android_asset/backgrounds/default_rotation_3.jpg",
                "file:///android_asset/backgrounds/default_rotation_4.jpg",
            ),
            slots.map { it?.value },
        )
    }

    @Test
    fun defaultSlotSpecsPickFirstFourPresetsWhenUntagged() {
        val presets = listOf(
            "file:///android_asset/backgrounds/aurora_slate.webp",
            "file:///android_asset/backgrounds/chimp_grass.jpg",
            "file:///android_asset/backgrounds/chimp_log.jpg",
            "file:///android_asset/backgrounds/chimp_rocks.jpg",
            "file:///android_asset/backgrounds/deep_carbon.webp",
        )

        val slots = BackgroundStore.buildDefaultSlotSpecs(presets)

        assertEquals(4, slots.size)
        assertEquals(
            listOf(
                "file:///android_asset/backgrounds/aurora_slate.webp",
                "file:///android_asset/backgrounds/chimp_grass.jpg",
                "file:///android_asset/backgrounds/chimp_log.jpg",
                "file:///android_asset/backgrounds/chimp_rocks.jpg",
            ),
            slots.map { it?.value },
        )
    }

    @Test
    fun defaultSlotSpecsFallbackToBundledDefaultWhenFewerThanFourPresets() {
        val presets = listOf(
            "file:///android_asset/backgrounds/aurora_slate.webp",
            "file:///android_asset/backgrounds/deep_carbon.webp",
            "file:///android_asset/backgrounds/midnight_navy.webp",
        )

        val slots = BackgroundStore.buildDefaultSlotSpecs(presets)

        assertEquals(4, slots.size)
        assertEquals(BackgroundStore.TYPE_DEFAULT, slots[0]?.type)
        assertEquals("file:///android_asset/backgrounds/aurora_slate.webp", slots[1]?.value)
        assertEquals("file:///android_asset/backgrounds/deep_carbon.webp", slots[2]?.value)
        assertEquals("file:///android_asset/backgrounds/midnight_navy.webp", slots[3]?.value)
    }

    @Test
    fun resolveInitialModeDefaultsToRotationOnFreshInstall() {
        assertEquals(
            BackgroundMode.ROTATION,
            BackgroundStore.resolveInitialMode(
                storedMode = null,
                hasStaticSelection = false,
                hasEnoughRotationSlots = true,
            ),
        )
        assertEquals(
            BackgroundMode.STATIC,
            BackgroundStore.resolveInitialMode(
                storedMode = null,
                hasStaticSelection = true,
                hasEnoughRotationSlots = true,
            ),
        )
        assertEquals(
            BackgroundMode.STATIC,
            BackgroundStore.resolveInitialMode(
                storedMode = "static",
                hasStaticSelection = false,
                hasEnoughRotationSlots = true,
            ),
        )
        assertEquals(
            BackgroundMode.ROTATION,
            BackgroundStore.resolveInitialMode(
                storedMode = "rotation",
                hasStaticSelection = true,
                hasEnoughRotationSlots = true,
            ),
        )
        assertEquals(
            BackgroundMode.STATIC,
            BackgroundStore.resolveInitialMode(
                storedMode = "rotation",
                hasStaticSelection = false,
                hasEnoughRotationSlots = false,
            ),
        )
    }

    @Test
    fun encodeAndDecodeRotationSlotsPreservesFourPanelPositionsAndCrop() {
        val input = listOf(
            StoredRotationSlot(type = BackgroundStore.TYPE_DEFAULT, focusX = 0.25f, focusY = 0.75f, zoom = 1.5f),
            null,
            StoredRotationSlot(type = BackgroundStore.TYPE_PRESET, value = "file:///android_asset/backgrounds/aurora_slate.webp"),
            StoredRotationSlot(type = BackgroundStore.TYPE_FILE, value = "background_123_slot3.img", zoom = 2.0f),
        )

        val encoded = BackgroundStore.encodeRotationSlots(input)
        val decoded = BackgroundStore.decodeRotationSlots(encoded)

        assertEquals(4, decoded?.size)
        assertEquals(BackgroundStore.TYPE_DEFAULT, decoded?.get(0)?.type)
        assertEquals(0.25f, decoded?.get(0)?.focusX ?: -1f, 0.001f)
        assertEquals(0.75f, decoded?.get(0)?.focusY ?: -1f, 0.001f)
        assertEquals(1.5f, decoded?.get(0)?.zoom ?: -1f, 0.001f)
        assertNull(decoded?.get(1))
        assertEquals("file:///android_asset/backgrounds/aurora_slate.webp", decoded?.get(2)?.value)
        assertEquals("background_123_slot3.img", decoded?.get(3)?.value)
        assertEquals(2.0f, decoded?.get(3)?.zoom ?: -1f, 0.001f)
    }

    @Test
    fun decodeInvalidJsonReturnsNull() {
        assertNull(BackgroundStore.decodeRotationSlots("not json"))
        assertNull(BackgroundStore.decodeRotationSlots(""))
        assertNull(BackgroundStore.decodeRotationSlots(null))
    }
}
