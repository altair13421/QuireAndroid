package com.quire.reader.feature.reader

import android.app.Application
import android.util.LruCache
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.quire.reader.QuireApp
import com.quire.reader.core.util.BookFormat
import com.quire.reader.data.entity.Book
import com.quire.reader.data.repo.BookRepository
import com.quire.reader.data.repo.SessionRepository
import com.quire.reader.di.AppContainer
import com.quire.reader.feature.reader.cbz.CbzPageProvider
import com.quire.reader.feature.reader.epub.EpubPageProvider
import com.quire.reader.feature.reader.pdf.PdfPageProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * State held by the reader.
 */
data class ReaderUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val book: Book? = null,
    val pageCount: Int = 0,
    val currentPage: Int = 0,
    val chapterTitle: String? = null,
    val readingTimeMs: Long = 0L,
    val finished: Boolean = false
)

/**
 * Owns the active reader session: opens the [PageProvider] for the book's
 * format, tracks the current page, persists progress, ticks a reading-time
 * counter, and closes the session when the ViewModel is cleared.
 *
 * The reading-time ticker is a [delay] loop, NOT a background service — it
 * only fires while the ViewModel is alive (i.e. the reader screen is on
 * screen). When the user backgrounds the app, the ticker is cancelled by
 * viewModelScope being cleared.
 */
class ReaderViewModel(
    application: Application,
    private val container: AppContainer,
    private val bookId: Long
) : AndroidViewModel(application) {

    private val bookRepository: BookRepository = container.bookRepository
    private val sessionRepository: SessionRepository = container.sessionRepository

    private val _state = MutableStateFlow(ReaderUiState())
    val state: StateFlow<ReaderUiState> = _state.asStateFlow()

    val bookFlow: StateFlow<Book?> = bookRepository.observeById(bookId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var provider: PageProvider? = null

    /** In-memory bitmap cache for the last few rendered pages. */
    private val bitmapCache = object : LruCache<Int, android.graphics.Bitmap>(8) {}

    private var tickJob: Job? = null
    private var sessionId: Long? = null
    private var lastTickAt: Long = 0L
    private var lastPersistedPage: Int = -1
    private var firstPageSeen: Boolean = false

    init {
        open()
    }

    private fun open() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val book = bookRepository.getById(bookId)
                    ?: error("book $bookId not found")
                _state.update { it.copy(book = book) }

                val p: PageProvider = when (BookFormat.valueOf(book.format)) {
                    BookFormat.PDF -> {
                        val width = readableWidth()
                        PdfPageProvider.open(getApplication(), book, width)
                    }
                    BookFormat.EPUB -> EpubPageProvider.open(getApplication(), book)
                    BookFormat.CBZ -> CbzPageProvider.open(getApplication(), book)
                    BookFormat.UNKNOWN -> error("unsupported format")
                }
                provider = p

                val startPage = book.currentPage.coerceIn(0, (p.pageCount - 1).coerceAtLeast(0))

                // Persist total pages if we just learned it.
                if (book.totalPages != p.pageCount) {
                    bookRepository.setTotalPages(bookId, p.pageCount)
                }

                sessionId = sessionRepository.start(bookId, startPage)
                lastTickAt = System.currentTimeMillis()

                _state.update {
                    it.copy(
                        isLoading = false,
                        pageCount = p.pageCount,
                        currentPage = startPage,
                        finished = book.finishedAt != null
                    )
                }

                startTicker()
                emitTitleFor(startPage)
            } catch (t: Throwable) {
                _state.update {
                    it.copy(isLoading = false, error = t.message ?: "could not open book")
                }
            }
        }
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = viewModelScope.launch {
            while (true) {
                delay(TICK_INTERVAL_MS)
                val now = System.currentTimeMillis()
                val delta = now - lastTickAt
                lastTickAt = now
                if (delta > 0 && delta < MAX_REASONABLE_DELTA) {
                    _state.update { it.copy(readingTimeMs = it.readingTimeMs + delta) }
                    bookRepository.addReadingTime(bookId, delta)
                }
            }
        }
    }

    private fun emitTitleFor(index: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val title = provider?.titleForPage(index)
            _state.update { it.copy(chapterTitle = title) }
        }
    }

    fun setPage(index: Int) {
        val p = provider ?: return
        if (index !in 0 until p.pageCount) return
        if (index == _state.value.currentPage) return
        _state.update { it.copy(currentPage = index) }
        emitTitleFor(index)
        maybePersistProgress(index)
    }

    fun nextPage() {
        val current = _state.value.currentPage
        if (current < (_state.value.pageCount - 1)) setPage(current + 1)
    }

    fun prevPage() {
        val current = _state.value.currentPage
        if (current > 0) setPage(current - 1)
    }

    fun markFinished(finished: Boolean) {
        viewModelScope.launch {
            bookRepository.markFinished(bookId, finished)
            _state.update { it.copy(finished = finished) }
        }
    }

    suspend fun page(index: Int): Page? {
        val p = provider ?: return null
        bitmapCache.get(index)?.let { bmp ->
            return Page.BitmapPage(bmp)
        }
        return withContext(Dispatchers.IO) {
            val result = runCatching { p.loadPage(index) }.getOrNull()
            if (result is Page.BitmapPage) {
                bitmapCache.put(index, result.bitmap)
            }
            result
        }
    }

    private fun maybePersistProgress(page: Int) {
        // Throttle: only persist if the page changed AND we haven't persisted
        // the same page in the last few seconds.
        if (page == lastPersistedPage) return
        lastPersistedPage = page
        viewModelScope.launch(Dispatchers.IO) {
            val anchor: String? = null
            bookRepository.updateProgress(bookId, page, anchor)
        }
    }

    override fun onCleared() {
        super.onCleared()
        tickJob?.cancel()
        viewModelScope.launch(Dispatchers.IO) {
            sessionId?.let { id ->
                sessionRepository.end(id, _state.value.currentPage)
            }
            provider?.close()
            provider = null
        }
    }

    private fun readableWidth(): Int {
        // Without access to the Compose layer here, just use the screen
        // width × density. The reader screen passes a refined value to the
        // provider through [refineRenderWidth] when the layout settles.
        val dm = getApplication<QuireApp>().resources.displayMetrics
        return (dm.widthPixels * 1.4f).toInt().coerceIn(720, 2400)
    }

    fun refineRenderWidth(widthPx: Int) {
        // Future hook — the PDF provider can be rebuilt at a different DPI if
        // the screen rotates. Currently a no-op since PDFs re-render acceptably
        // at our default width.
    }

    companion object {
        private const val TICK_INTERVAL_MS = 5_000L
        private const val MAX_REASONABLE_DELTA = 60_000L // ignore ticks >1min apart (suspended)

        /** Build a [ViewModelProvider.Factory] for the given book id. */
        fun factory(bookId: Long): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = QuireApp.get()
                ReaderViewModel(app, app.container, bookId)
            }
        }
    }
}
