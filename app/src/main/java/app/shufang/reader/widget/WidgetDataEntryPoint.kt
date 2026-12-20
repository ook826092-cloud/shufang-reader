package app.shufang.reader.widget

import android.content.Context
import app.shufang.reader.data.local.dao.BookDao
import app.shufang.reader.data.local.dao.NoteDao
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetDataEntryPoint {
    fun bookDao(): BookDao
    fun noteDao(): NoteDao
}

internal fun Context.widgetDataEntryPoint(): WidgetDataEntryPoint {
    return EntryPointAccessors.fromApplication(
        applicationContext,
        WidgetDataEntryPoint::class.java
    )
}
