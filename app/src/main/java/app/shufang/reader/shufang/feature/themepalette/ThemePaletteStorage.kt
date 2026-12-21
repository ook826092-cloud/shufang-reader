package app.shufang.reader.shufang.feature.themepalette

// Created by 随身书房 (2026-12-22): M3 Issue #45 自定义主题调色器 —— 持久化抽象。

/** 极简键值持久化契约：只读写一段 JSON 字符串，方便注入内存实现做纯 JVM 单测。 */
interface ThemePaletteStorage {
    fun read(): String?
    fun write(raw: String)
}
