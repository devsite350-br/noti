@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package dev.noti.app.ui.history

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.SpannableString
import android.text.style.URLSpan
import android.text.util.Linkify
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import dev.noti.app.data.AppCount
import dev.noti.app.data.KeywordCount
import dev.noti.app.data.NotificationEntity
import dev.noti.app.ui.components.AppIcon
import dev.noti.app.ui.components.ImageViewerDialog
import dev.noti.app.ui.components.NotificationImage
import dev.noti.app.ui.components.SearchField
import dev.noti.app.util.SystemSetup
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HistoryScreen(
    onOpenSetup: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenKeywords: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.Factory),
) {
    val context = LocalContext.current
    val query by viewModel.query.collectAsStateWithLifecycle()
    val tab by viewModel.tab.collectAsStateWithLifecycle()
    val selected by viewModel.selectedPackage.collectAsStateWithLifecycle()
    val selectedKeyword by viewModel.selectedKeyword.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val total by viewModel.total.collectAsStateWithLifecycle()
    val keywords by viewModel.keywords.collectAsStateWithLifecycle()
    val keywordTotal by viewModel.keywordTotal.collectAsStateWithLifecycle()
    val pagingItems = viewModel.items.collectAsLazyPagingItems()

    var hasAccess by remember { mutableStateOf(SystemSetup.hasNotificationAccess(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasAccess = SystemSetup.hasNotificationAccess(context)
    }

    // A keyword that was deleted can't stay selected.
    LaunchedEffect(keywords, selectedKeyword) {
        val list = keywords
        if (list != null && selectedKeyword != null && list.none { it.id == selectedKeyword }) {
            viewModel.selectKeyword(null)
        }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showScrollUp by remember { derivedStateOf { listState.firstVisibleItemIndex > 4 } }
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }

    // Search and filters slide away while scrolling down the list and come back on the first scroll up.
    // A list too short to scroll keeps them in place.
    val headerState = rememberTopAppBarState()
    val headerBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(
        state = headerState,
        canScroll = { listState.canScrollForward || listState.canScrollBackward },
    )

    LaunchedEffect(query, tab, selected, selectedKeyword) {
        headerState.heightOffset = 0f
        listState.scrollToItem(0)
    }

    val hideApp: (String, String) -> Unit = { pkg, appName ->
        viewModel.excludeApp(pkg)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = "ההתראות של $appName לא יישמרו ולא יוצגו",
                actionLabel = "ביטול",
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.includeApp(pkg)
        }
    }

    // Words to mark in the cards: the search text, and in the keywords tab the keywords.
    val highlights = buildList {
        if (query.isNotBlank()) add(query.trim())
        if (tab == HistoryTab.Keywords) {
            val list = keywords.orEmpty()
            val chosen = list.firstOrNull { it.id == selectedKeyword }
            if (chosen != null) add(chosen.word) else list.forEach { add(it.word) }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                expandedHeight = 48.dp,
                title = {
                    Row {
                        Text(
                            "נוטי",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.alignByBaseline(),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            countLabel(total),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.alignByBaseline(),
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "תפריט")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            MenuItem("בחירת אפליקציות", Icons.AutoMirrored.Filled.List) {
                                menuOpen = false
                                onOpenApps()
                            }
                            MenuItem("מילות מפתח", Icons.Default.Star) {
                                menuOpen = false
                                onOpenKeywords()
                            }
                            MenuItem("הגדרות ומחיקה אוטומטית", Icons.Default.Settings) {
                                menuOpen = false
                                onOpenSettings()
                            }
                            MenuItem("הרשאות", Icons.Default.Lock) {
                                menuOpen = false
                                onOpenSetup()
                            }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            AnimatedVisibility(visible = showScrollUp, enter = fadeIn(), exit = fadeOut()) {
                SmallFloatingActionButton(
                    onClick = {
                        scope.launch { listState.animateScrollToItem(0) }
                        scope.launch {
                            animate(headerState.heightOffset, 0f) { value, _ -> headerState.heightOffset = value }
                        }
                    },
                ) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "לראש הרשימה")
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
        ) {
            PrimaryTabRow(selectedTabIndex = tab.ordinal) {
                Tab(
                    selected = tab == HistoryTab.All,
                    onClick = { viewModel.setTab(HistoryTab.All) },
                    modifier = Modifier.height(40.dp),
                ) {
                    Text("כל ההתראות", style = MaterialTheme.typography.titleSmall)
                }
                Tab(
                    selected = tab == HistoryTab.Keywords,
                    onClick = { viewModel.setTab(HistoryTab.Keywords) },
                    modifier = Modifier.height(40.dp),
                ) {
                    Text(
                        if (keywordTotal > 0) "מילות מפתח ($keywordTotal)" else "מילות מפתח",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }

            if (!hasAccess) {
                AccessBanner(onClick = { SystemSetup.openNotificationAccess(context) })
            }

            val keywordList = keywords
            Column(
                Modifier
                    .clipToBounds()
                    // Shows only the part of the header that the scroll left on screen.
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                        val offset = headerState.heightOffset.coerceIn(-placeable.height.toFloat(), 0f).roundToInt()
                        layout(placeable.width, placeable.height + offset) { placeable.place(0, offset) }
                    }
                    .onSizeChanged { headerState.heightOffsetLimit = -it.height.toFloat() }
            ) {
                SearchField(query = query, onQueryChange = viewModel::setQuery, placeholder = "חיפוש בהתראות")

                when (tab) {
                    HistoryTab.All -> if (apps.isNotEmpty()) {
                        AppFilterRow(
                            apps = apps,
                            total = total,
                            selected = selected,
                            onSelect = viewModel::selectPackage,
                        )
                    }
                    HistoryTab.Keywords -> if (!keywordList.isNullOrEmpty()) {
                        KeywordFilterRow(
                            keywords = keywordList,
                            total = keywordTotal,
                            selected = selectedKeyword,
                            onSelect = viewModel::selectKeyword,
                            onEdit = onOpenKeywords,
                        )
                    }
                }
            }

            Box(
                Modifier
                    .weight(1f)
                    .nestedScroll(headerBehavior.nestedScrollConnection)
            ) {
                val noKeywords = tab == HistoryTab.Keywords && keywordList?.isEmpty() == true
                val loaded = pagingItems.loadState.refresh is LoadState.NotLoading
                if (noKeywords) {
                    EmptyState(
                        icon = Icons.Default.Star,
                        message = "עוד לא הוגדרו מילות מפתח. הוסף מילים כמו \"תשלום\" או \"משלוח\", " +
                            "וכל ההתראות שמכילות אותן יופיעו כאן.",
                        actionLabel = "הוספת מילות מפתח",
                        onAction = onOpenKeywords,
                    )
                } else {
                    if (loaded && pagingItems.itemCount == 0) {
                        EmptyState(
                            icon = if (query.isNotBlank()) Icons.Default.Search else Icons.Default.Notifications,
                            message = when {
                                query.isNotBlank() || (tab == HistoryTab.All && selected != null) ->
                                    "לא נמצאו התראות שמתאימות לחיפוש"
                                tab == HistoryTab.Keywords -> "עדיין אין התראות שמכילות את מילות המפתח"
                                !hasAccess -> "צריך לתת לאפליקציה גישה להתראות כדי שתתחיל לשמור"
                                else -> "עדיין לא נשמרו התראות. התראות חדשות יופיעו כאן ברגע שיגיעו."
                            },
                        )
                    }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 80.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(
                            count = pagingItems.itemCount,
                            key = pagingItems.itemKey {
                                when (it) {
                                    is HistoryItem.Header -> "h${it.epochDay}"
                                    is HistoryItem.Row -> "n${it.entity.id}"
                                }
                            },
                            contentType = pagingItems.itemContentType {
                                when (it) {
                                    is HistoryItem.Header -> 0
                                    is HistoryItem.Row -> 1
                                }
                            },
                        ) { index ->
                            when (val item = pagingItems[index]) {
                                is HistoryItem.Header -> DayHeader(item.epochDay)
                                is HistoryItem.Row -> NotificationCard(
                                    n = item.entity,
                                    highlights = highlights,
                                    onHideApp = { hideApp(item.entity.packageName, item.entity.appName) },
                                )
                                null -> Spacer(Modifier.height(72.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuItem(text: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick,
    )
}

@Composable
private fun AccessBanner(onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Warning, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                "אין גישה להתראות, ולכן התראות חדשות לא נשמרות.",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onClick) { Text("להפעלה") }
        }
    }
}

/**
 * Filter by app: icons only, so many apps fit on the screen. The selected app also shows its name,
 * and a long press tells which app an icon is and how many notifications it has.
 */
@Composable
private fun AppFilterRow(
    apps: List<AppCount>,
    total: Int,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    val context = LocalContext.current
    LazyRow(
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 0.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "__all") {
            FilterPill(
                selected = selected == null,
                description = "כל האפליקציות, %,d התראות".format(total),
                onClick = { onSelect(null) },
                onLongClick = {},
            ) {
                Text("הכל", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 8.dp))
            }
        }
        items(apps, key = { it.packageName }) { app ->
            val isSelected = selected == app.packageName
            val description = "${app.appName}, " + countLabel(app.count, "התראה אחת", "התראות")
            FilterPill(
                selected = isSelected,
                description = description,
                onClick = { onSelect(if (isSelected) null else app.packageName) },
                onLongClick = { Toast.makeText(context, description, Toast.LENGTH_SHORT).show() },
            ) {
                AppIcon(app.packageName, app.appName, 26.dp)
                if (isSelected) {
                    Text(
                        app.appName,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(start = 6.dp, end = 4.dp)
                            .widthIn(max = 140.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterPill(
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .height(36.dp)
            .widthIn(min = 36.dp)
            .clip(CircleShape)
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .border(1.dp, if (selected) colors.secondary else colors.outlineVariant, CircleShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                this.selected = selected
            }
            .padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        content()
    }
}

private fun countLabel(count: Int, one: String, many: String): String =
    if (count == 1) one else "%,d %s".format(count, many)

@Composable
private fun KeywordFilterRow(
    keywords: List<KeywordCount>,
    total: Int,
    selected: Long?,
    onSelect: (Long?) -> Unit,
    onEdit: () -> Unit,
) {
    // Chips are 32dp; without this each one reserves a 48dp-tall row.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 36.dp) {
    LazyRow(
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "__all") {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text("הכל ($total)") },
            )
        }
        items(keywords, key = { it.id }) { k ->
            FilterChip(
                selected = selected == k.id,
                onClick = { onSelect(if (selected == k.id) null else k.id) },
                label = { Text("${k.word} (${k.count})", maxLines = 1) },
            )
        }
        item(key = "__edit") {
            AssistChip(
                onClick = onEdit,
                label = { Text("עריכה") },
                leadingIcon = {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize))
                },
            )
        }
    }
    }
}

@Composable
private fun DayHeader(epochDay: Long) {
    Text(
        text = dayLabel(epochDay),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
    )
}

@Composable
private fun NotificationCard(n: NotificationEntity, highlights: List<String>, onHideApp: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var expanded by rememberSaveable(n.id) { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf(false) }
    val highlight = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
    val linkStyle = TextLinkStyles(
        SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
    )
    val titleLinks = remember(n.title) { findLinks(n.title) }
    val textLinks = remember(n.text) { findLinks(n.text) }
    val openLink: (String) -> Unit = { url -> openInBrowser(context, url) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { expanded = !expanded },
                onLongClick = { menuOpen = true },
            ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("העתקת הטקסט") },
                onClick = {
                    menuOpen = false
                    val full = listOfNotNull(n.title.ifBlank { null }, n.sender?.let { "$it: ${n.text}" } ?: n.text)
                        .joinToString("\n")
                    clipboard.setText(AnnotatedString(full))
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        Toast.makeText(context, "הטקסט הועתק", Toast.LENGTH_SHORT).show()
                    }
                },
            )
            DropdownMenuItem(
                text = { Text("לא לשמור התראות של ${n.appName}") },
                onClick = {
                    menuOpen = false
                    onHideApp()
                },
            )
        }
        if (viewing && n.imagePath != null) {
            ImageViewerDialog(name = n.imagePath, onDismiss = { viewing = false })
        }
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            AppIcon(n.packageName, n.appName, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        n.appName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        formatTime(n.postedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (n.title.isNotBlank()) {
                    Text(
                        highlight(n.title, highlights, highlight).withLinks(titleLinks, 0, linkStyle, openLink),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = if (expanded) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (n.text.isNotBlank()) {
                    val sender = n.sender?.takeIf { it != n.title }
                    val prefixLength = sender?.let { it.length + 2 } ?: 0 // "sender: "
                    Text(
                        messageText(sender, n.text, highlights, highlight)
                            .withLinks(textLinks, prefixLength, linkStyle, openLink),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = if (expanded) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (n.imagePath != null) {
                    NotificationImage(
                        name = n.imagePath,
                        width = n.imageWidth,
                        height = n.imageHeight,
                        onClick = { viewing = true },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                if (expanded && !n.subText.isNullOrBlank()) {
                    Text(
                        n.subText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(
    icon: ImageVector,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.outline,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

private fun messageText(sender: String?, text: String, terms: List<String>, color: Color): AnnotatedString {
    val prefix = sender?.let { "$it: " }.orEmpty()
    val base = highlight(prefix + text, terms, color)
    if (prefix.isEmpty()) return base
    return buildAnnotatedString {
        append(base)
        addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), 0, prefix.length)
    }
}

private class FoundLink(val start: Int, val end: Int, val url: String)

/** Web addresses in [text], found the same way Android finds them in messages. Only http and https. */
private fun findLinks(text: String): List<FoundLink> {
    if ('.' !in text) return emptyList()
    val spannable = SpannableString(text)
    if (!Linkify.addLinks(spannable, Linkify.WEB_URLS)) return emptyList()
    return spannable.getSpans(0, text.length, URLSpan::class.java).mapNotNull { span ->
        val url = span.url
        if (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) {
            FoundLink(spannable.getSpanStart(span), spannable.getSpanEnd(span), url)
        } else {
            null
        }
    }
}

/** Makes the [links] tappable. [offset] is where the original text starts inside this string. */
private fun AnnotatedString.withLinks(
    links: List<FoundLink>,
    offset: Int,
    style: TextLinkStyles,
    open: (String) -> Unit,
): AnnotatedString {
    if (links.isEmpty()) return this
    val base = this
    return buildAnnotatedString {
        append(base)
        for (link in links) {
            val start = link.start + offset
            val end = link.end + offset
            if (start < 0 || end > base.length) continue
            addLink(LinkAnnotation.Url(link.url, style) { open(link.url) }, start, end)
        }
    }
}

/** Opens a link from a notification in the browser (or the app that handles it), never in this app. */
private fun openInBrowser(context: android.content.Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .addCategory(Intent.CATEGORY_BROWSABLE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "אין בטלפון אפליקציה שיכולה לפתוח את הקישור", Toast.LENGTH_SHORT).show()
    }
}

private fun highlight(text: String, terms: List<String>, color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    for (term in terms) {
        if (term.isEmpty()) continue
        var start = text.indexOf(term, ignoreCase = true)
        while (start >= 0) {
            addStyle(SpanStyle(background = color), start, start + term.length)
            start = text.indexOf(term, start + term.length, ignoreCase = true)
        }
    }
}

private val HEBREW: Locale = Locale.forLanguageTag("he-IL")
private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", HEBREW)
private val DAY_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d בMMMM", HEBREW)
private val DAY_YEAR_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d בMMMM yyyy", HEBREW)

private fun formatTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(TIME_FORMAT)

private fun dayLabel(epochDay: Long): String {
    val today = LocalDate.now()
    val day = LocalDate.ofEpochDay(epochDay)
    return when (day) {
        today -> "היום"
        today.minusDays(1) -> "אתמול"
        else -> day.format(if (day.year == today.year) DAY_FORMAT else DAY_YEAR_FORMAT)
    }
}

private fun countLabel(count: Int): String = when (count) {
    0 -> "אין התראות שמורות"
    1 -> "התראה שמורה אחת"
    else -> "%,d התראות שמורות".format(count)
}
