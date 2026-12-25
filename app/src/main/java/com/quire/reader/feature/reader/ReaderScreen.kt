package com.quire.reader.feature.reader

import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.quire.reader.R
import com.quire.reader.core.util.ReadingDirection
import com.quire.reader.data.prefs.SettingsRepository
import com.quire.reader.data.prefs.ThemeMode
import com.quire.reader.di.AppContainer
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Hosts the [PageProvider] in either a horizontal or vertical pager.
 *
 * All reading is driven by this screen — there is no background service. When
 * the user navigates away the [ReaderViewModel]'s viewModelScope is cleared,
 * the page provider is closed, and the active session is written to disk.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    container: AppContainer,
    bookId: Long,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val vm: ReaderViewModel = viewModel(factory = ReaderViewModel.factory(bookId))
    val state by vm.state.collectAsStateWithLifecycle()
    val settings = container.settingsRepository
    val direction by settings.readingDirection.collectAsStateWithLifecycle(initialValue = ReadingDirection.LTR)
    val themeMode by settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ReaderTopBar(
                state = state,
                onBack = onBack,
                onOpenSettings = onOpenSettings,
                onMarkFinished = { vm.markFinished(it) }
            )
        },
        bottomBar = {
            ReaderBottomBar(
                state = state,
                onPrev = { vm.prevPage() },
                onNext = { vm.nextPage() }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            when {
                state.isLoading -> CircularProgressIndicator()
                state.error != null -> Text(
                    text = state.error!!,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(24.dp)
                )
                else -> ReaderPager(
                    vm = vm,
                    direction = direction,
                    pageCount = state.pageCount,
                    currentPage = state.currentPage,
                    themeMode = themeMode,
                    onPageChange = { vm.setPage(it) }
                )
            }
        }
    }
}

@Composable
private fun ReaderPager(
    vm: ReaderViewModel,
    direction: ReadingDirection,
    pageCount: Int,
    currentPage: Int,
    themeMode: ThemeMode,
    onPageChange: (Int) -> Unit
) {
    if (pageCount == 0) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("This book has no pages.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val scope = rememberCoroutineScope()
    val isVertical = direction == ReadingDirection.VERTICAL
    val isRtl = direction == ReadingDirection.RTL

    if (isVertical) {
        val pagerState = rememberPagerState(initialPage = currentPage) { pageCount }
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.currentPage }.collectLatest { onPageChange(it) }
        }
        VerticalPager(state = pagerState) { page ->
            PageSlot(vm = vm, page = page, themeMode = themeMode)
        }
    } else {
        val pagerState = rememberPagerState(initialPage = currentPage) { pageCount }
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.currentPage }.collectLatest { onPageChange(it) }
        }
        HorizontalPager(
            state = pagerState,
            reverseLayout = isRtl
        ) { page ->
            PageSlot(vm = vm, page = page, themeMode = themeMode)
        }
    }
}

@Composable
private fun PageSlot(
    vm: ReaderViewModel,
    page: Int,
    themeMode: ThemeMode
) {
    var content by remember(page) { mutableStateOf<Page?>(null) }
    LaunchedEffect(page) {
        content = vm.page(page)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) { detectTapGestures { /* tap to toggle chrome */ } },
        contentAlignment = Alignment.Center
    ) {
        when (val c = content) {
            null -> CircularProgressIndicator()
            is Page.BitmapPage -> {
                androidx.compose.foundation.Image(
                    bitmap = c.bitmap.asImageBitmap(),
                    contentDescription = c.label,
                    modifier = Modifier.fillMaxSize()
                )
            }
            is Page.HtmlPage -> HtmlWebView(html = c.html, darkCss = themeMode != ThemeMode.LIGHT)
        }
    }
}

@Composable
private fun HtmlWebView(html: String, darkCss: Boolean) {
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                webViewClient = WebViewClient()
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(android.graphics.Color.BLACK)
            }
        },
        update = { wv ->
            val finalHtml = if (darkCss) html else html.replace("#000000", "#FFFFFF").replace("#E6E6E6", "#111111")
            wv.loadDataWithBaseURL(null, finalHtml, "text/html", "UTF-8", null)
        },
        modifier = Modifier.fillMaxSize()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderTopBar(
    state: ReaderUiState,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onMarkFinished: (Boolean) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            Column {
                Text(
                    text = state.book?.title ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Text(
                    text = state.chapterTitle ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        },
        actions = {
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Tune, contentDescription = "Reader settings")
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "More")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(if (state.finished) "Mark as unfinished" else "Mark as finished") },
                        onClick = {
                            onMarkFinished(!state.finished)
                            menuOpen = false
                        }
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurface
        )
    )
}

@Composable
private fun ReaderBottomBar(
    state: ReaderUiState,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onPrev, enabled = state.currentPage > 0) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Previous page")
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (state.pageCount > 0)
                        "Page ${state.currentPage + 1} / ${state.pageCount}"
                    else "Page ${state.currentPage + 1}",
                    style = MaterialTheme.typography.labelLarge
                )
                if (state.readingTimeMs > 0) {
                    Text(
                        text = formatReadingTime(state.readingTimeMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = onNext,
                enabled = state.currentPage < (state.pageCount - 1).coerceAtLeast(0)
            ) {
                Icon(Icons.Filled.ArrowForward, contentDescription = "Next page")
            }
        }
    }
}

private fun formatReadingTime(ms: Long): String {
    val minutes = (ms / 60_000L).toInt()
    val hours = minutes / 60
    val remMinutes = minutes % 60
    return if (hours > 0) "${hours}h ${remMinutes}m" else "${minutes}m"
}
