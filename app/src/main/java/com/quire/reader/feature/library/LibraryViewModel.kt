package com.quire.reader.feature.library

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.quire.reader.QuireApp
import com.quire.reader.data.entity.Book
import com.quire.reader.data.prefs.SettingsRepository
import com.quire.reader.data.repo.BookRepository
import com.quire.reader.data.repo.OpenLibraryClient
import com.quire.reader.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LibraryUiState(
    val books: List<Book> = emptyList(),
    val searchQuery: String = "",
    val importing: Boolean = false,
    val importMessage: String? = null
)

class LibraryViewModel(
    application: Application,
    private val container: AppContainer
) : AndroidViewModel(application) {

    private val bookRepository: BookRepository = container.bookRepository
    private val settings: SettingsRepository = container.settingsRepository
    private val openLibrary: OpenLibraryClient = container.openLibraryClient

    private val query = MutableStateFlow("")
    private val importing = MutableStateFlow(false)
    private val importMessage = MutableStateFlow<String?>(null)

    val state: StateFlow<LibraryUiState> = combine(
        query,
        bookRepository.observeAll(),
        importing,
        importMessage
    ) { q, books, imp, msg ->
        val filtered = if (q.isBlank()) books
        else books.filter {
            it.title.contains(q, ignoreCase = true) ||
                (it.author?.contains(q, ignoreCase = true) ?: false)
        }
        LibraryUiState(
            books = filtered,
            searchQuery = q,
            importing = imp,
            importMessage = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun setQuery(q: String) { query.value = q }

    /**
     * Import a single file via the Storage Access Framework. The launcher is
     * owned by the Compose layer (Activity Result APIs can't live in a
     * ViewModel), which calls back into [onPicked].
     */
    fun onPicked(uri: Uri, displayName: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            importing.value = true
            importMessage.value = null
            try {
                val book = bookRepository.importFromSaf(uri, displayName)
                if (book != null) {
                    // Maybe enrich via OpenLibrary (network optional).
                    if (settings.lookupMetadataEnabled.first()) {
                        enrich(book.id, book.title)
                    }
                }
            } catch (t: Throwable) {
                importMessage.value = t.message ?: "Import failed"
            } finally {
                importing.value = false
            }
        }
    }

    fun onFolderPicked(treeUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            importing.value = true
            try {
                val count = bookRepository.scanFolder(treeUri)
                importMessage.value = if (count > 0) "Imported $count books" else "No books found"
            } catch (t: Throwable) {
                importMessage.value = t.message ?: "Scan failed"
            } finally {
                importing.value = false
            }
        }
    }

    fun delete(bookId: Long) {
        viewModelScope.launch { bookRepository.deleteBook(bookId) }
    }

    fun consumeMessage() {
        importMessage.value = null
    }

    private suspend fun enrich(bookId: Long, title: String) {
        val result = openLibrary.lookup(title = title)
        if (result.title != null || result.author != null || result.coverPath != null) {
            bookRepository.setMetadata(
                bookId = bookId,
                title = result.title,
                author = result.author,
                coverPath = result.coverPath,
                isbn = result.isbn
            )
        }
    }

    companion object {
        fun factory(): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = QuireApp.get()
                LibraryViewModel(app, app.container)
            }
        }
    }
}
