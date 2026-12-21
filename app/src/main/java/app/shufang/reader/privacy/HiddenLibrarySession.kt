package app.shufang.reader.privacy

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * In-memory unlock state of the hidden library. It is never persisted: a new process starts
 * locked, and the app locks it again whenever it leaves the foreground or the user leaves
 * the hidden pages.
 */
@Singleton
class HiddenLibrarySession @Inject constructor() {
    val unlocked: StateFlow<Boolean>
        field = MutableStateFlow<Boolean>(false)

    fun unlock() {
        unlocked.value = true
    }

    fun lock() {
        unlocked.value = false
    }
}
