package app.shufang.reader.ui.settings

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import app.shufang.reader.R

internal enum class BundledPolicy(
    val version: Int,
    val file: String,
    @StringRes val title: Int,
    val url: String
) {
    TERMS(4, "terms.html", R.string.terms_of_service, "https://github.com/ook826092-cloud/shufang-reader"),
    PRIVACY(5, "privacy.html", R.string.privacy_policy, "https://github.com/ook826092-cloud/shufang-reader");

    fun open(context: Context, version: Int = this.version) {
        if (version == this.version) {
            context.startActivity(
                Intent(context, WebViewActivity::class.java)
                    .putExtra("title", context.getString(title))
                    .putExtra("file", file)
            )
        } else {
            app.shufang.reader.util.AppBrowser.open(context, url)
        }
    }
}
