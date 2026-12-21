package app.shufang.reader.vocabulary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shufang.reader.dictionary.DictionaryLookupResult
import app.shufang.reader.edition.PremiumAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Reader-side access to the vocabulary book: the live gloss index and lookup recording. */
@HiltViewModel
class VocabularyReaderViewModel @Inject constructor(
    private val repository: VocabularyRepository,
    premiumAccess: PremiumAccess
) : ViewModel() {
    val glossIndex: StateFlow<GlossIndex> = repository.glossIndex
    val unlocked: StateFlow<Boolean> = premiumAccess.unlocked

    /** The last word added from the dictionary sheet, for its "added · undo" bar. */
    val receipt: StateFlow<VocabularyRecordReceipt?>
        field = MutableStateFlow<VocabularyRecordReceipt?>(null)

    fun record(query: String, lookup: DictionaryLookupResult?, context: VocabularyLookupContext) {
        viewModelScope.launch { receipt.value = repository.record(query, lookup, context) }
    }

    fun undo(item: VocabularyRecordReceipt) {
        viewModelScope.launch {
            repository.undo(item)
            if (receipt.value == item) receipt.value = null
        }
    }

    fun clearReceipt() {
        receipt.value = null
    }

    fun applyAiFallback(normalized: String, translation: String) {
        viewModelScope.launch { repository.applyAiFallback(normalized, translation) }
    }
}
