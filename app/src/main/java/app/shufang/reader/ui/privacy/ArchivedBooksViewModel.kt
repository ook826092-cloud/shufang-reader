package app.shufang.reader.ui.privacy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.repository.BookRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class ArchivedBooksUiState(
    val books: List<Book> = emptyList(),
    val isLoading: Boolean = true,
    val restoringIds: Set<String> = emptySet(),
    val errorRes: Int? = null,
    val messageRes: Int? = null
)

@HiltViewModel
internal class ArchivedBooksViewModel @Inject constructor(private val repository: BookRepository) : ViewModel() {
    val uiState: StateFlow<ArchivedBooksUiState>
        field = MutableStateFlow<ArchivedBooksUiState>(ArchivedBooksUiState())
    private var loadJob: Job? = null

    init { reload() }

    fun reload() {
        loadJob?.cancel()
        uiState.update { it.copy(isLoading = true, errorRes = null) }
        loadJob = viewModelScope.launch {
            try {
                repository.getAllBooks().collect { books ->
                    uiState.update { it.copy(
                        books = books.filter { book -> book.isArchived && !book.isHidden }
                            .sortedWith(compareByDescending<Book> { book -> book.lastReadTime }.thenBy { book -> book.id }),
                        isLoading = false
                    ) }
                }
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (_: Exception) {
                uiState.update { it.copy(isLoading = false, errorRes = R.string.archive_load_failed) }
            }
        }
    }

    fun restore(bookId: String) {
        if (bookId in uiState.value.restoringIds) return
        uiState.update { it.copy(restoringIds = it.restoringIds + bookId, errorRes = null) }
        viewModelScope.launch {
            try {
                repository.setBooksArchived(listOf(bookId), false)
                uiState.update { it.copy(messageRes = R.string.archive_restore_success) }
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (_: Exception) {
                uiState.update { it.copy(errorRes = R.string.archive_restore_failed) }
            } finally {
                uiState.update { it.copy(restoringIds = it.restoringIds - bookId) }
            }
        }
    }

    fun clearMessage() { uiState.update { it.copy(messageRes = null) } }
}
