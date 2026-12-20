package app.shufang.reader.edition

import android.content.Context
import app.shufang.reader.data.backup.AppThemeBackup
import java.io.File

internal object EditionAppThemeBackup {
    suspend fun capture(context: Context, staging: File): Map<String, File> =
        AppThemeBackup.stageStoredLibrary(context, staging)

    suspend fun restore(context: Context, files: Map<String, File>, apply: suspend () -> Unit) = apply()
}
