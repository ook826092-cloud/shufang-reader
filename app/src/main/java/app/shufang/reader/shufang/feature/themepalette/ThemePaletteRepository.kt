@file:Suppress("MagicNumber")

package app.shufang.reader.shufang.feature.themepalette

// Created by 随身书房 (2026-12-22): M3 Issue #45 自定义主题调色器 —— 本地仓库（保存 / 切换 / 删除）。

import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 极简键值持久化契约：只读写一段 JSON 字符串，方便注入内存实现做纯 JVM 单测。 */
interface ThemePaletteStorage {
    fun read(): String?
    fun write(raw: String)
}

/**
 * 自定义主题色板仓库（纯 Kotlin，线程安全）：
 * - [save] 新增或按 id 覆盖，自动生成 id（形如 `palette_xxxxxxxx`）；
 * - [applyPalette] 设置当前已应用主题（持久化为 `activeId`）；
 * - [deletePalette] 删除并清理失效的 `activeId`；
 * - 每次变更同步写穿 [ThemePaletteStorage]（JSON，零数据库迁移、零网络）。
 */
class ThemePaletteRepository(
    private val storage: ThemePaletteStorage,
    private val idGenerator: () -> String = { "palette_${UUID.randomUUID().toString().take(8)}" }
) {
    private val lock = Any()
    private val _state = MutableStateFlow(loadState())

    val state: StateFlow<ThemePaletteState> = _state.asStateFlow()

    /** 保存草稿或更新已有色板，返回带稳定 id 的归一化结果。 */
    fun save(palette: CustomThemePalette): CustomThemePalette = synchronized(lock) {
        val current = _state.value
        val normalized = palette.normalized()
        val resolvedId = normalized.id.trim().ifEmpty { idGenerator().trim() }
        val saved = normalized.copy(id = resolvedId)
        val existingIndex = current.palettes.indexOfFirst { it.id == resolvedId }
        val palettes = if (existingIndex >= 0) {
            current.palettes.toMutableList().apply { set(existingIndex, saved) }
        } else {
            current.palettes + saved
        }
        val activeId = current.activeId?.takeIf { id -> palettes.any { it.id == id } }
        updateState(ThemePaletteState(palettes = palettes, activeId = activeId))
        saved
    }

    /** 应用指定色板；不存在时返回 false 且不修改状态。 */
    fun applyPalette(id: String): Boolean = synchronized(lock) {
        val current = _state.value
        if (current.palettes.none { it.id == id }) return@synchronized false
        if (current.activeId != id) updateState(current.copy(activeId = id))
        true
    }

    /** 删除指定色板；被删除的正是当前应用主题时同步清空 activeId。 */
    fun deletePalette(id: String): Boolean = synchronized(lock) {
        val current = _state.value
        if (current.palettes.none { it.id == id }) return@synchronized false
        val remaining = current.palettes.filterNot { it.id == id }
        val activeId = current.activeId?.takeIf { active -> active != id && remaining.any { it.id == active } }
        updateState(ThemePaletteState(palettes = remaining, activeId = activeId))
        true
    }

    private fun loadState(): ThemePaletteState =
        ThemePaletteCodec.decode(runCatching { storage.read() }.getOrNull())

    private fun updateState(next: ThemePaletteState) {
        _state.value = next
        runCatching { storage.write(ThemePaletteCodec.encode(next)) }
    }
}
