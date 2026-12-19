@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package dev.noti.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.noti.app.notiApp
import dev.noti.app.util.Retention
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PRESETS = listOf(7 to "שבוע", 30 to "חודש", 90 to "3 חודשים", 180 to "חצי שנה", 365 to "שנה")

@Composable
fun SettingsScreen(onBack: () -> Unit, onOpenSetup: () -> Unit) {
    val app = LocalContext.current.notiApp
    val prefs = app.prefs
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var enabled by rememberSaveable { mutableStateOf(prefs.autoDeleteDays > 0) }
    var daysText by rememberSaveable { mutableStateOf((prefs.autoDeleteDays.takeIf { it > 0 } ?: 30).toString()) }
    var keepKeywords by rememberSaveable { mutableStateOf(prefs.keepKeywordMatches) }
    var savedDays by remember { mutableStateOf(prefs.autoDeleteDays) }
    var savedKeep by remember { mutableStateOf(prefs.keepKeywordMatches) }
    var saveImages by remember { mutableStateOf(prefs.saveImages) }
    // Pictures on disk: (count, bytes). Null while counting. Counted again after a save that deleted some.
    var usageVersion by remember { mutableStateOf(0) }
    val imageUsage by produceState<Pair<Int, Long>?>(null, usageVersion) {
        value = withContext(Dispatchers.IO) { app.images.usage() }
    }
    // Non-null while the "delete N old notifications?" dialog is open.
    var confirmCount by remember { mutableStateOf<Int?>(null) }

    val days = daysText.toIntOrNull()
    val daysValid = days != null && days in 1..Retention.MAX_DAYS
    val newDays = if (enabled) days ?: 0 else 0
    val changed = newDays != savedDays || (enabled && keepKeywords != savedKeep)
    val canSave = changed && (!enabled || daysValid)

    fun apply() {
        prefs.autoDeleteDays = newDays
        prefs.keepKeywordMatches = keepKeywords
        savedDays = newDays
        savedKeep = keepKeywords
        scope.launch {
            val deleted = withContext(Dispatchers.IO) { app.retention.runIfDue(force = true) }
            if (deleted > 0) usageVersion++
            snackbar.showSnackbar(
                when {
                    newDays == 0 -> "המחיקה האוטומטית כבויה"
                    deleted > 0 -> "ההגדרה נשמרה. נמחקו %,d התראות ישנות".format(deleted)
                    else -> "ההגדרה נשמרה"
                }
            )
        }
    }

    fun save() {
        if (newDays == 0) {
            apply()
            return
        }
        scope.launch {
            val count = withContext(Dispatchers.IO) { app.retention.countToDelete(newDays, keepKeywords) }
            if (count > 0) confirmCount = count else apply()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("הגדרות") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "חזרה")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("מחיקה אוטומטית", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "מחיקה של התראות ישנות, כדי שההיסטוריה לא תגדל בלי סוף.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }

                    if (enabled) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("למחוק התראות בנות יותר מ-")
                            Spacer(Modifier.width(8.dp))
                            OutlinedTextField(
                                value = daysText,
                                onValueChange = { value -> daysText = value.filter(Char::isDigit).take(4) },
                                modifier = Modifier.width(96.dp),
                                singleLine = true,
                                isError = !daysValid,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("ימים")
                        }
                        if (!daysValid) {
                            Text(
                                "צריך מספר ימים בין 1 ל-${Retention.MAX_DAYS}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PRESETS.forEach { (value, label) ->
                                FilterChip(
                                    selected = days == value,
                                    onClick = { daysText = value.toString() },
                                    label = { Text(label) },
                                )
                            }
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { keepKeywords = !keepKeywords },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = keepKeywords, onCheckedChange = { keepKeywords = it })
                            Text("לא למחוק התראות שמתאימות למילות מפתח", style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    Text(
                        when {
                            savedDays == 0 -> "מצב נוכחי: כבוי. שום דבר לא נמחק אוטומטית."
                            savedKeep -> "מצב נוכחי: נמחקות התראות בנות יותר מ-$savedDays ימים, חוץ מאלה שמתאימות למילות מפתח."
                            else -> "מצב נוכחי: נמחקות התראות בנות יותר מ-$savedDays ימים."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Button(onClick = { save() }, enabled = canSave, modifier = Modifier.fillMaxWidth()) {
                        Text("שמירה")
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("תמונות", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "שמירה של תמונות שמגיעות בהתראות, כמו תמונה ששלחו לך בוואטסאפ. " +
                                    "התמונה נשמרת רק אם היא מופיעה בהתראה עצמה.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(checked = saveImages, onCheckedChange = {
                            saveImages = it
                            prefs.saveImages = it
                        })
                    }
                    imageUsage?.let { (count, bytes) ->
                        Text(
                            when (count) {
                                0 -> "עדיין לא נשמרו תמונות."
                                1 -> "נשמרה תמונה אחת (%s).".format(formatSize(bytes))
                                else -> "נשמרו %,d תמונות (%s).".format(count, formatSize(bytes))
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("הרשאות", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "גישה להתראות, סוללה ו-Autostart.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = onOpenSetup) { Text("בדיקת הרשאות") }
                }
            }

            Text(
                "הכל נשמר רק בטלפון. לאפליקציה אין הרשאת אינטרנט.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    confirmCount?.let { count ->
        AlertDialog(
            onDismissRequest = { confirmCount = null },
            title = { Text("למחוק התראות ישנות?") },
            text = {
                Text(
                    "יש כרגע %,d התראות בנות יותר מ-%d ימים. הן יימחקו עכשיו, ואי אפשר לשחזר אותן."
                        .format(count, newDays)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmCount = null
                    apply()
                }) { Text("למחוק ולשמור") }
            },
            dismissButton = {
                TextButton(onClick = { confirmCount = null }) { Text("ביטול") }
            },
        )
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    else -> "%d KB".format((bytes + 1023) / 1024)
}
