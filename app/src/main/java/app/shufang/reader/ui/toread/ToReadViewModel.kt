@file:Suppress("MagicNumber", "TooGenericExceptionCaught")

package app.shufang.reader.ui.toread

// Created by 随身书房 (2026-12-22): M3 接线 —— 待读清单 ViewModel。
// 只读监听 Room 里 wantToReadAt > 0 的可见书（按加入时间倒序），移出待读复用已落库的
// BookRepository.setWantToRead（同步刷新 metadataUpdatedAt，WebDAV / 备份契约保持原样）。

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.repository.BookRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ToReadUiState(
    val books: List<Book> = emptyList(),
    val isLoading: Boolean = true,
    val removingIds: Set<String> = emptySet(),
    val messageRes: Int? = null
)

@HiltViewModel
internal class ToReadViewModel @Inject constructor(private val repository: BookRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(ToReadUiState())
    val uiState: StateFlow<ToReadUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                repository.getAllBooks().collect { books ->
                    val toRead = books
                        .filter { it.isWantToRead && !it.isHidden && !it.isArchived }
                        .sortedWith(compareByDescending<Book> { it.wantToReadAt }.thenBy { it.title })
                    _uiState.update { it.copy(books = toRead, isLoading = false) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    /** Takes a book off the to-read list. */
    fun remove(bookId: String) {
        if (bookId in _uiState.value.removingIds) return
        _uiState.update { it.copy(removingIds = it.removingIds + bookId) }
        viewModelScope.launch {
            try {
                repository.setWantToRead(bookId, false)
                _uiState.update { it.copy(messageRes = R.string.book_want_to_read_removed) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _uiState.update { it.copy(messageRes = R.string.to_read_remove_failed) }
            } finally {
                _uiState.update { it.copy(removingIds = it.removingIds - bookId) }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(messageRes = null) }
    }
}
