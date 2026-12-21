package app.shufang.reader.shufang.feature.webclipper

// Modified by 随身书房 (2026-12-21): M2-A —— 内置浏览器「存为离线文章」胶囊的状态持有者。

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class WebClipViewModel @Inject constructor(
    private val repository: WebClipRepository
) : ViewModel() {
    private val _clipping = MutableStateFlow(false)
    val clipping: StateFlow<Boolean> = _clipping.asStateFlow()

    private val _lastOutcome = MutableStateFlow<WebClipOutcome?>(null)
    val lastOutcome: StateFlow<WebClipOutcome?> = _lastOutcome.asStateFlow()

    fun clip(url: String) {
        if (_clipping.value || url.isBlank()) return
        viewModelScope.launch {
            _clipping.value = true
            try {
                _lastOutcome.value = repository.clipToLibrary(url)
            } finally {
                _clipping.value = false
            }
        }
    }

    fun consumeOutcome() {
        _lastOutcome.value = null
    }
}
