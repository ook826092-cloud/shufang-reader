package app.shufang.reader.shufang.feature.webclipper

// Modified by 随身书房 (2026-12-21): M2-A —— 内置浏览器「存为离线文章」胶囊的状态持有者。

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class WebClipViewModel @Inject constructor(
    private val repository: WebClipRepository
) : ViewModel() {
    val clipping: StateFlow<Boolean>
        field = MutableStateFlow<Boolean>(false)

    val lastOutcome: StateFlow<WebClipOutcome?>
        field = MutableStateFlow<WebClipOutcome?>(null)

    fun clip(url: String) {
        if (clipping.value || url.isBlank()) return
        viewModelScope.launch {
            clipping.value = true
            try {
                lastOutcome.value = repository.clipToLibrary(url)
            } finally {
                clipping.value = false
            }
        }
    }

    fun consumeOutcome() {
        lastOutcome.value = null
    }
}
