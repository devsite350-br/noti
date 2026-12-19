package dev.noti.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.insertSeparators
import androidx.paging.map
import dev.noti.app.NotiApp
import dev.noti.app.data.AppCount
import dev.noti.app.data.ExcludedApp
import dev.noti.app.data.KeywordCount
import dev.noti.app.data.NotificationDao
import dev.noti.app.data.NotificationEntity
import dev.noti.app.data.likePattern
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

sealed interface HistoryItem {
    data class Header(val epochDay: Long) : HistoryItem
    data class Row(val entity: NotificationEntity) : HistoryItem
}

enum class HistoryTab { All, Keywords }

class HistoryViewModel(private val dao: NotificationDao) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _tab = MutableStateFlow(HistoryTab.All)
    val tab: StateFlow<HistoryTab> = _tab.asStateFlow()

    /** App filter, used in the "all" tab. */
    private val _selectedPackage = MutableStateFlow<String?>(null)
    val selectedPackage: StateFlow<String?> = _selectedPackage.asStateFlow()

    /** Keyword filter in the keywords tab; null = any keyword. */
    private val _selectedKeyword = MutableStateFlow<Long?>(null)
    val selectedKeyword: StateFlow<Long?> = _selectedKeyword.asStateFlow()

    val apps: StateFlow<List<AppCount>> =
        dao.appCounts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val total: StateFlow<Int> =
        dao.count().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val keywords: StateFlow<List<KeywordCount>?> =
        dao.keywordCounts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val keywordTotal: StateFlow<Int> =
        dao.keywordMatchCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private data class Filter(val query: String, val tab: HistoryTab, val pkg: String?, val keywordId: Long?)

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val items: Flow<PagingData<HistoryItem>> =
        combine(
            _query.debounce { if (it.isBlank()) 0L else 250L }.map { it.trim() }.distinctUntilChanged(),
            _tab,
            _selectedPackage,
            _selectedKeyword,
        ) { q, tab, pkg, keyword -> Filter(q, tab, pkg, keyword) }
            .flatMapLatest { f ->
                Pager(PagingConfig(pageSize = 60, enablePlaceholders = false)) {
                    when (f.tab) {
                        HistoryTab.All -> dao.page(f.pkg, likePattern(f.query))
                        HistoryTab.Keywords -> dao.keywordPage(f.keywordId, likePattern(f.query))
                    }
                }.flow
            }
            .map { data ->
                data.map { HistoryItem.Row(it) }
                    .insertSeparators<HistoryItem.Row, HistoryItem> { before, after ->
                        when {
                            after == null -> null
                            before == null || epochDay(before.entity.postedAt) != epochDay(after.entity.postedAt) ->
                                HistoryItem.Header(epochDay(after.entity.postedAt))
                            else -> null
                        }
                    }
            }
            .cachedIn(viewModelScope)

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setTab(value: HistoryTab) {
        _tab.value = value
    }

    fun selectPackage(pkg: String?) {
        _selectedPackage.value = pkg
    }

    fun selectKeyword(id: Long?) {
        _selectedKeyword.value = id
    }

    /** Stop saving and showing an app (same as turning it off in "choose apps"). */
    fun excludeApp(pkg: String) {
        if (_selectedPackage.value == pkg) _selectedPackage.value = null
        viewModelScope.launch { dao.exclude(ExcludedApp(pkg, System.currentTimeMillis())) }
    }

    fun includeApp(pkg: String) {
        viewModelScope.launch { dao.include(pkg) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as NotiApp
                HistoryViewModel(app.database.notificationDao())
            }
        }

        fun epochDay(millis: Long): Long =
            Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
    }
}
