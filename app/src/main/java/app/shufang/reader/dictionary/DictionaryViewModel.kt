package app.shufang.reader.dictionary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DictionaryViewModel @Inject constructor(
    val repository: DictionaryRepository,
    translationRepository: app.shufang.reader.translation.TranslationRepository
) : ViewModel() {
    private val translationSession = app.shufang.reader.translation.TranslationSession(viewModelScope, translationRepository)
    val translation = translationSession.state
    fun retryTranslation() = translationSession.retry()
    val state = repository.state
    val personalEntries = repository.personalEntries.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList()
    )
    val lookup: StateFlow<DictionaryLookupResult?>
        field = MutableStateFlow<DictionaryLookupResult?>(null)
    val error: StateFlow<String?>
        field = MutableStateFlow<String?>(null)
    private var queryJob: Job? = null
    private var query = ""
    private var signature = ""
    private var translationStarted = false

    init {
        viewModelScope.launch {
            state.collect { state ->
                val next = "${state.filterVersion}|" + state.items.mapNotNull { it.installed }
                    .joinToString { "${it.descriptor.confirmationKey}:${it.enabled}:${it.order}" }
                if (next != signature) {
                    signature = next
                    if (query.isNotBlank()) loadLookup(query)
                }
            }
        }
        viewModelScope.launch {
            var previous = personalEntries.value
            personalEntries.collect { entries ->
                val key = personalDictionaryKey(query)
                val changed = key != null &&
                    entries.firstOrNull { it.normalized == key } != previous.firstOrNull { it.normalized == key }
                previous = entries
                if (changed) loadLookup(query)
            }
        }
    }

    suspend fun savePersonalEntry(headword: String, definition: String) =
        repository.savePersonalEntry(headword, definition)

    suspend fun deletePersonalEntry(normalized: String) = repository.deletePersonalEntry(normalized)

    fun search(value: String) {
        query = value
        translationSession.stop()
        translationStarted = false
        lookup.value = null
        loadLookup(value)
    }

    private fun loadLookup(value: String) {
        queryJob?.cancel()
        queryJob = viewModelScope.launch {
            try {
                val next = repository.lookup(value.trim().replace(Regex("\\s+"), " "))
                if (next.queryBlocked && translationStarted) {
                    translationSession.stop()
                    translationStarted = false
                } else if (!next.queryBlocked && !translationStarted) {
                    translationSession.search(value)
                    translationStarted = true
                }
                lookup.value = next
            }
            catch (error: Exception) {
                if (error is CancellationException) throw error
                lookup.value = DictionaryLookupResult(failedDictionaries = listOf("本地词典"))
            }
        }
    }
    fun stopSearch() {
        query = ""
        queryJob?.cancel()
        lookup.value = null
        translationStarted = false
        translationSession.stop()
    }
    fun action(block: suspend DictionaryRepository.() -> Unit) {
        viewModelScope.launch {
            try { error.value = null; repository.block() }
            catch (e: Exception) { if (e is CancellationException) throw e; error.value = e.message ?: "操作失败，请重试" }
        }
    }
}
