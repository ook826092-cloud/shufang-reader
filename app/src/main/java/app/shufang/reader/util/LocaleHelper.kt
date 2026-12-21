package app.shufang.reader.util

import android.content.Context

/**
 * 随身书房为纯简体中文单语应用：所有界面文案只保留默认 `values/` 简体中文资源，
 * 不再提供应用内语言切换。保留 [applyLanguage] 空实现以兼容各 Activity 的
 * `attachBaseContext` 统一调用点。
 */
object LocaleHelper {

    /** 纯简体中文单语，无需再包装 Context。 */
    fun applyLanguage(context: Context): Context = context
}
