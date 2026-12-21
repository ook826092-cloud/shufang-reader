package app.shufang.reader.shufang.feature.webbookmark

// Modified by 随身书房 (2026-12-21): M2-A —— 收藏 Tab（OG 卡片墙 + 必应轻搜 + 一键剪藏）状态持有者。

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shufang.reader.shufang.feature.webclipper.WebClipOutcome
import app.shufang.reader.shufang.feature.webclipper.WebClipRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class WebBookmarksViewModel @Inject constructor(
    private val repository: WebBookmarkRepository,
    private val clipRepository: WebClipRepository
) : ViewModel() {
    val bookmarks: StateFlow<List<WebBookmarkEntity>> = repository.bookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _addState = MutableStateFlow<WebBookmarkShareUiState>(WebBookmarkShareUiState.Idle)
    val addState: StateFlow<WebBookmarkShareUiState> = _addState.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _clippingIds = MutableStateFlow<Set<Long>>(emptySet())
    val clippingIds: StateFlow<Set<Long>> = _clippingIds.asStateFlow()

    private var addJob: kotlinx.coroutines.Job? = null

    /** 粘贴链接或搜索框文本 → 抓取 OG 卡片并入库。 */
    fun ingest(rawInput: String) {
        val input = rawInput.trim()
        if (input.isEmpty()) return
        addJob?.cancel()
        addJob = viewModelScope.launch {
            _addState.value = WebBookmarkShareUiState.Fetching(input, domainOf(input))
            when (val result = repository.ingestUrl(input)) {
                is WebBookmarkShareUiState.Ready -> {
                    _addState.value = result
                    _message.value = if (result.reusedExisting) {
                        "已更新收藏：${result.bookmark.title}"
                    } else {
                        "已收藏：${result.bookmark.title}"
                    }
                }
                is WebBookmarkShareUiState.Failed -> {
                    _addState.value = result
                    _message.value = "收藏失败：${result.message}"
                }
                else -> Unit
            }
        }
    }

    fun clearAddState() {
        addJob?.cancel()
        _addState.value = WebBookmarkShareUiState.Idle
    }

    fun refresh(id: Long) {
        viewModelScope.launch {
            when (val result = repository.refresh(id)) {
                is WebBookmarkShareUiState.Failed -> _message.value = "刷新失败：${result.message}"
                is WebBookmarkShareUiState.Ready -> _message.value = "已刷新：${result.bookmark.title}"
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
            _message.value = "已删除收藏"
        }
    }

    /** 一键剪藏为离线 Markdown 并加入书架。 */
    fun clip(bookmark: WebBookmarkEntity) {
        clipUrl(bookmark.id, bookmark.url, bookmark.title)
    }

    fun clipUrl(url: String) {
        clipUrl(null, url, null)
    }

    private fun clipUrl(id: Long?, url: String, title: String?) {
        viewModelScope.launch {
            if (id != null) _clippingIds.value = _clippingIds.value + id
            try {
                when (val outcome = clipRepository.clipToLibrary(url)) {
                    is WebClipOutcome.Success -> {
                        _message.value = if (outcome.imported) {
                            "已存入书架：${outcome.title}"
                        } else {
                            "书库里已有这篇文章：${outcome.title}"
                        }
                    }
                    is WebClipOutcome.Failure -> {
                        _message.value = "剪藏失败：${outcome.message}"
                    }
                }
            } finally {
                if (id != null) _clippingIds.value = _clippingIds.value - id
            }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }

    private fun domainOf(raw: String): String {
        val url = raw.trim().let { if (it.contains("://")) it else "https://$it" }
        return runCatching {
            android.net.Uri.parse(url).host?.removePrefix("www.").orEmpty()
        }.getOrDefault("").ifBlank { raw.take(40) }
    }
}
