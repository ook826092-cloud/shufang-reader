@file:Suppress("MagicNumber")

package app.shufang.reader.shufang.feature.themepalette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** M3 Issue #45 调色器仓库纯 JVM 单测：保存 / 覆盖 / 应用 / 删除与持久化恢复。 */
class ThemePaletteRepositoryTest {

    private class InMemoryStorage(initial: String? = null) : ThemePaletteStorage {
        var raw: String? = initial
        var writeCount: Int = 0
        var failWrites: Boolean = false

        override fun read(): String? = raw

        override fun write(raw: String) {
            if (failWrites) error("disk full")
            this.raw = raw
            writeCount += 1
        }
    }

    private fun draft(
        name: String = "我的主题",
        background: Int = 0xFFFFFFFF.toInt(),
        text: Int = 0xFF111113.toInt(),
        accent: Int = 0xFF007AFF.toInt()
    ): CustomThemePalette = CustomThemePalette(
        id = "",
        name = name,
        backgroundArgb = background,
        textArgb = text,
        accentArgb = accent,
        isDark = false
    )

    @Test
    fun saveAssignsStableIdAndPersistsThroughStorage() {
        val storage = InMemoryStorage()
        val repository = ThemePaletteRepository(storage = storage, idGenerator = { "palette_fixed01" })
        val saved = repository.save(draft(name = "  晨白  "))
        assertEquals("palette_fixed01", saved.id)
        assertEquals("晨白", saved.name)
        assertFalse(saved.isDark)
        assertEquals(listOf(saved), repository.state.value.palettes)
        assertNull(repository.state.value.activeId)
        assertEquals(1, storage.writeCount)
        assertNotNull(storage.raw)
        assertEquals(repository.state.value, ThemePaletteCodec.decode(storage.raw))
    }

    @Test
    fun savingExistingIdUpdatesInPlaceWithoutDuplicates() {
        var counter = 0
        val storage = InMemoryStorage()
        val repository = ThemePaletteRepository(storage) { "palette_${++counter}" }
        val first = repository.save(draft(name = "晨白"))
        val second = repository.save(draft(name = "夜读", background = 0xFF000000.toInt(), text = 0xFFFFFFFF.toInt()))
        val updated = repository.save(first.copy(name = "暖白"))
        assertEquals(listOf(first.id, second.id), repository.state.value.palettes.map { it.id })
        assertEquals(listOf("暖白", "夜读"), repository.state.value.palettes.map { it.name })
        assertEquals(updated, repository.state.value.palettes.first())
    }

    @Test
    fun saveNormalizesColorsToOpaqueAndRecomputesIsDark() {
        val repository = ThemePaletteRepository(InMemoryStorage()) { "palette_dark" }
        val saved = repository.save(
            draft(background = 0x00101014, text = 0x00F5F5F7, accent = 0x005856D6)
        )
        assertEquals(0xFF101014.toInt(), saved.backgroundArgb)
        assertEquals(0xFFF5F5F7.toInt(), saved.textArgb)
        assertEquals(0xFF5856D6.toInt(), saved.accentArgb)
        assertTrue(saved.isDark)
        assertTrue(saved.contrastRatio > 4.5)
    }

    @Test
    fun applySwitchesActivePaletteAndRejectsUnknownId() {
        var counter = 0
        val storage = InMemoryStorage()
        val repository = ThemePaletteRepository(storage) { "palette_${++counter}" }
        val a = repository.save(draft(name = "A"))
        val b = repository.save(draft(name = "B"))
        assertFalse(repository.applyPalette("missing"))
        assertNull(repository.state.value.activeId)
        val writesBefore = storage.writeCount
        assertTrue(repository.applyPalette(b.id))
        assertEquals(b.id, repository.state.value.activeId)
        assertEquals(b.id, repository.state.value.activePalette?.id)
        assertEquals(writesBefore + 1, storage.writeCount)
        // 重复应用同一主题不产生多余写盘。
        assertTrue(repository.applyPalette(b.id))
        assertEquals(writesBefore + 1, storage.writeCount)
        assertTrue(repository.applyPalette(a.id))
        assertEquals(a.id, repository.state.value.activeId)
    }

    @Test
    fun deleteRemovesPaletteAndClearsActiveOnlyWhenNeeded() {
        var counter = 0
        val repository = ThemePaletteRepository(InMemoryStorage()) { "palette_${++counter}" }
        val a = repository.save(draft(name = "A"))
        val b = repository.save(draft(name = "B"))
        repository.applyPalette(a.id)

        assertFalse(repository.deletePalette("missing"))
        assertTrue(repository.deletePalette(b.id))
        assertEquals(listOf(a.id), repository.state.value.palettes.map { it.id })
        assertEquals(a.id, repository.state.value.activeId)

        assertTrue(repository.deletePalette(a.id))
        assertTrue(repository.state.value.palettes.isEmpty())
        assertNull(repository.state.value.activeId)
        assertNull(repository.state.value.activePalette)
    }

    @Test
    fun repositoryRestoresPersistedStateOnReconstruction() {
        val storage = InMemoryStorage()
        val first = ThemePaletteRepository(storage) { "palette_persist" }
        val saved = first.save(draft(name = "持久", background = 0xFF101014.toInt(), text = 0xFFF5F5F7.toInt()))
        first.applyPalette(saved.id)

        val reopened = ThemePaletteRepository(storage)
        assertEquals(first.state.value, reopened.state.value)
        assertEquals("持久", reopened.state.value.activePalette?.name)
        assertTrue(reopened.state.value.activePalette?.isDark == true)
    }

    @Test
    fun storageFailureDoesNotCrashAndMemoryStateStaysConsistent() {
        val storage = InMemoryStorage().apply { failWrites = true }
        val repository = ThemePaletteRepository(storage) { "palette_mem" }
        val saved = repository.save(draft(name = "内存"))
        assertEquals(saved, repository.state.value.palettes.single())
        assertTrue(repository.applyPalette(saved.id))
        assertEquals(saved.id, repository.state.value.activeId)
    }
}
