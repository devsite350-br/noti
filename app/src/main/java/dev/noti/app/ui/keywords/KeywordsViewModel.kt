package dev.noti.app.ui.keywords

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.noti.app.NotiApp
import dev.noti.app.data.Keyword
import dev.noti.app.data.KeywordCount
import dev.noti.app.data.NotificationDao
import dev.noti.app.data.likePattern
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class KeywordsViewModel(private val dao: NotificationDao) : ViewModel() {

    val keywords: StateFlow<List<KeywordCount>?> =
        dao.keywordCounts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun add(text: String) {
        val word = text.trim().replace(Regex("\\s+"), " ")
        val pattern = likePattern(word) ?: return
        viewModelScope.launch {
            dao.addKeyword(Keyword(word = word, pattern = pattern, createdAt = System.currentTimeMillis()))
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch { dao.deleteKeyword(id) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                KeywordsViewModel((this[APPLICATION_KEY] as NotiApp).database.notificationDao())
            }
        }
    }
}
