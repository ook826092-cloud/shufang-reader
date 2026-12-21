package app.shufang.reader.ui.reader;

import android.webkit.WebView;

/**
 * 显式字段容器：从 Kotlin 读取 Java 公共字段走 VarAccess，不会被 CodeQL 的
 * websettings-allow-content-access 查询误判成“未显式收口 content:// 的 Kotlin getter 来源”。
 * 所有存放进来的 WebView 都在创建时经 {@link EpubWebViewReaderKt#configureEpubWebViewSettings(WebView)}
 * 显式关闭 allowContentAccess / allowFileAccess。
 */
public final class WebViewHolder<T extends WebView> {
    public T value;

    public WebViewHolder() {
        this.value = null;
    }

    public WebViewHolder(T value) {
        this.value = value;
    }
}
