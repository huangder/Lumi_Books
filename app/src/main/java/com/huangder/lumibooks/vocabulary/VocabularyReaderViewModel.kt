package com.huangder.lumibooks.vocabulary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.huangder.lumibooks.dictionary.DictionaryLookupResult
import com.huangder.lumibooks.edition.PremiumAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    private val _receipt = MutableStateFlow<VocabularyRecordReceipt?>(null)
    /** The last word added from the dictionary sheet, for its "added · undo" bar. */
    val receipt: StateFlow<VocabularyRecordReceipt?> = _receipt.asStateFlow()

    fun record(query: String, lookup: DictionaryLookupResult?, context: VocabularyLookupContext) {
        viewModelScope.launch { _receipt.value = repository.record(query, lookup, context) }
    }

    fun undo(receipt: VocabularyRecordReceipt) {
        viewModelScope.launch {
            repository.undo(receipt)
            if (_receipt.value == receipt) _receipt.value = null
        }
    }

    fun clearReceipt() {
        _receipt.value = null
    }

    fun applyAiFallback(normalized: String, translation: String) {
        viewModelScope.launch { repository.applyAiFallback(normalized, translation) }
    }
}
