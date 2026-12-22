@file:Suppress("MagicNumber")

package app.shufang.reader.shufang.feature.pwa

// Created by 随身书房 (2026-12-22): M3 Issue #38 —— org.json 容错读写小帮手（纯 JVM 可测）。

import org.json.JSONObject

internal fun JSONObject.stringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val value = optString(key, "").trim()
    return value.takeIf { it.isNotEmpty() }
}

internal fun JSONObject.optionalPut(key: String, value: String?): JSONObject {
    if (value.isNullOrBlank()) remove(key) else put(key, value)
    return this
}

internal fun JSONObject.intOrZero(key: String): Int =
    if (has(key) && !isNull(key)) optInt(key, 0) else 0

internal fun JSONObject.longOrZero(key: String): Long =
    if (has(key) && !isNull(key)) optLong(key, 0L) else 0L
