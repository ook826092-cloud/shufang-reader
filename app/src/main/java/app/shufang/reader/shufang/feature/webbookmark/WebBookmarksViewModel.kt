package app.shufang.reader.shufang.feature.webbookmark

// Modified by 随身书房 (2026-12-21): M2 Apple HIG 换血 —— 提示文案全部资源化（8 套语言），
// 并增加进程内「喜欢」集合（不改 Room schema，避免与一线数据层改动冲突）。

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shufang.reader.R
import app.shufang.reader.shufang.feature.webclipper.WebClipOutcome
import app.shufang.reader.shufang.feature.webclipper.WebClipRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 带资源 ID 的提示消息，由界面层按当前语言格式化。 */
data class WebBookmarkMessage(@StringRes val resId: Int, val arg: String? = null)

@HiltViewModel
class WebBookmarksViewModel @Inject constructor(
    private val repository: WebBookmarkRepository,
    private val clipRepository: WebClipRepository
) : ViewModel() {
    val bookmarks: StateFlow<List<WebBookmarkEntity>> = repository.bookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val addState: StateFlow<WebBookmarkShareUiState>
        field = MutableStateFlow<WebBookmarkShareUiState>(WebBookmarkShareUiState.Idle)

    val message: StateFlow<WebBookmarkMessage?>
        field = MutableStateFlow<WebBookmarkMessage?>(null)

    /** 进程内「喜欢」集合：内存态，不改数据库 schema。 */
    val favorites: StateFlow<Set<Long>>
        field = MutableStateFlow<Set<Long>>(emptySet())

    val clippingIds: StateFlow<Set<Long>>
        field = MutableStateFlow<Set<Long>>(emptySet())

    private var addJob: kotlinx.coroutines.Job? = null
    private val clipGuard = ClipInFlightGuard()

    fun toggleFavorite(id: Long) {
        val current = favorites.value
        favorites.value = if (id in current) current - id else current + id
    }

    /** 粘贴链接或搜索框文本 → 抓取 OG 卡片并入库。 */
    fun ingest(rawInput: String) {
        val input = rawInput.trim()
        if (input.isEmpty()) return
        addJob?.cancel()
        addJob = viewModelScope.launch {
            addState.value = WebBookmarkShareUiState.Fetching(input, domainOf(input))
            when (val result = repository.ingestUrl(input)) {
                is WebBookmarkShareUiState.Ready -> {
                    addState.value = result
                    message.value = if (result.reusedExisting) {
                        WebBookmarkMessage(R.string.wb_msg_updated, result.bookmark.title)
                    } else {
                        WebBookmarkMessage(R.string.wb_msg_saved, result.bookmark.title)
                    }
                }
                is WebBookmarkShareUiState.Failed -> {
                    addState.value = result
                    message.value = WebBookmarkMessage(R.string.wb_msg_failed, result.message)
                }
                else -> Unit
            }
        }
    }

    fun clearAddState() {
        addJob?.cancel()
        addState.value = WebBookmarkShareUiState.Idle
    }

    fun refresh(id: Long) {
        viewModelScope.launch {
            when (val result = repository.refresh(id)) {
                is WebBookmarkShareUiState.Failed ->
                    message.value = WebBookmarkMessage(R.string.wb_msg_refresh_failed, result.message)
                is WebBookmarkShareUiState.Ready ->
                    message.value = WebBookmarkMessage(R.string.wb_msg_refreshed, result.bookmark.title)
                else -> Unit
            }
        }
    }

    fun markOpened(id: Long) {
        viewModelScope.launch { repository.markOpened(id) }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            repository.delete(id)
            message.value = WebBookmarkMessage(R.string.wb_msg_deleted)
        }
    }

    /** 一键剪藏为离线 Markdown 并加入书架。 */
    fun clip(bookmark: WebBookmarkEntity) {
        clipUrl(bookmark.id, bookmark.url)
    }

    fun clipUrl(url: String) {
        clipUrl(null, url)
    }

    private fun clipUrl(id: Long?, url: String) {
        val key = id?.let { "id:$it" } ?: "url:${url.trim().substringBefore('#')}"
        if (!clipGuard.tryAcquire(key)) return
        if (id != null) clippingIds.value = clippingIds.value + id
        viewModelScope.launch {
            try {
                when (val outcome = clipRepository.clipToLibrary(url)) {
                    is WebClipOutcome.Success -> {
                        message.value = if (outcome.imported) {
                            WebBookmarkMessage(R.string.wb_msg_clipped, outcome.title)
                        } else {
                            WebBookmarkMessage(R.string.wb_msg_already_clipped, outcome.title)
                        }
                    }
                    is WebClipOutcome.Failure ->
                        message.value = WebBookmarkMessage(R.string.wb_msg_clip_failed, outcome.message)
                }
            } finally {
                clipGuard.release(key)
                if (id != null) clippingIds.value = clippingIds.value - id
            }
        }
    }

    fun consumeMessage() {
        message.value = null
    }

    private fun domainOf(raw: String): String {
        val url = raw.trim().let { if (it.contains("://")) it else "https://$it" }
        return runCatching {
            android.net.Uri.parse(url).host?.removePrefix("www.").orEmpty()
        }.getOrDefault("").ifBlank { raw.take(40) }
    }
}

/** Rejects duplicate clip taps while the first request for the same card/URL is still running. */
internal class ClipInFlightGuard {
    private val active = HashSet<String>()

    fun tryAcquire(key: String): Boolean = active.add(key)

    fun release(key: String) {
        active.remove(key)
    }
}
