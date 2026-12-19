package dev.noti.app.ui.apps

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.noti.app.NotiApp
import dev.noti.app.data.ExcludedApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

data class AppRow(
    val packageName: String,
    val label: String,
    val count: Int,
    val saved: Boolean,
)

class AppsViewModel(private val app: NotiApp) : ViewModel() {
    private val dao = app.database.notificationDao()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _showSystem = MutableStateFlow(false)
    val showSystem: StateFlow<Boolean> = _showSystem.asStateFlow()

    /** Installed apps, package -> name. Null while loading. */
    private val installed = MutableStateFlow<Map<String, String>?>(null)

    /**
     * The apps that were off when the screen opened. The order uses this, not the live switches,
     * so a row doesn't jump away from under the finger when its switch is tapped.
     */
    private val offWhenOpened = MutableStateFlow<Set<String>>(emptySet())

    private val collator: Collator = Collator.getInstance(Locale.forLanguageTag("he-IL"))

    /**
     * Null while loading. Order: apps that are on (saved) first, then the ones that are off;
     * inside each group, most saved notifications first, then by name.
     */
    val rows: StateFlow<List<AppRow>?> =
        combine(installed, dao.allAppCounts(), dao.excludedPackages(), _query, offWhenOpened) { inst, counts, excluded, q, offAtOpen ->
            if (inst == null) return@combine null
            val countByPkg = counts.associateBy { it.packageName }
            val excludedSet = excluded.toSet()
            (inst.keys + countByPkg.keys + excludedSet)
                .asSequence()
                .filter { it != app.packageName }
                .map { pkg ->
                    AppRow(
                        packageName = pkg,
                        label = inst[pkg] ?: countByPkg[pkg]?.appName ?: app.appInfo.label(pkg),
                        count = countByPkg[pkg]?.count ?: 0,
                        saved = pkg !in excludedSet,
                    )
                }
                .filter { q.isBlank() || it.label.contains(q.trim(), true) || it.packageName.contains(q.trim(), true) }
                .sortedWith(
                    compareBy<AppRow> { it.packageName in offAtOpen }
                        .thenByDescending { it.count }
                        .thenBy(collator) { it.label }
                )
                .toList()
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun reload() {
        viewModelScope.launch {
            val system = _showSystem.value
            val apps = withContext(Dispatchers.IO) { loadInstalled(system) }
            offWhenOpened.value = dao.excludedPackages().first().toSet()
            installed.value = apps
        }
    }

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setShowSystem(value: Boolean) {
        if (_showSystem.value == value) return
        _showSystem.value = value
        reload()
    }

    fun setSaved(pkg: String, saved: Boolean) {
        viewModelScope.launch {
            if (saved) dao.include(pkg) else dao.exclude(ExcludedApp(pkg, System.currentTimeMillis()))
        }
    }

    /** Apps with a launcher icon, or every installed package when [includeSystem]. */
    @Suppress("DEPRECATION")
    private fun loadInstalled(includeSystem: Boolean): Map<String, String> {
        val pm = app.packageManager
        return runCatching {
            if (includeSystem) {
                pm.getInstalledApplications(0).associate { it.packageName to it.loadLabel(pm).toString() }
            } else {
                val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                pm.queryIntentActivities(launcher, 0).associate {
                    it.activityInfo.packageName to it.activityInfo.applicationInfo.loadLabel(pm).toString()
                }
            }
        }.getOrDefault(emptyMap())
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { AppsViewModel(this[APPLICATION_KEY] as NotiApp) }
        }
    }
}
