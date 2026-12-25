package com.quire.reader.feature.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.quire.reader.QuireApp
import com.quire.reader.data.entity.Book
import com.quire.reader.data.repo.BookRepository
import com.quire.reader.di.AppContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val continueBook: Book? = null,
    val recent: List<Book> = emptyList(),
    val readNext: Book? = null
)

class HomeViewModel(
    application: Application,
    private val container: AppContainer
) : AndroidViewModel(application) {

    private val bookRepository: BookRepository = container.bookRepository

    /**
     * The home screen has two surfaces that both come from the same data — a
     * hero "Continue reading" card and a smaller "Up next" row. They use the
     * same query so we share the underlying flow.
     */
    val state: StateFlow<HomeUiState> = combine(
        bookRepository.observeReadNext(),
        bookRepository.observeRecent(limit = 8)
    ) { readNext, recent ->
        HomeUiState(
            continueBook = readNext,
            recent = recent,
            readNext = readNext
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    companion object {
        fun factory(): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = QuireApp.get()
                HomeViewModel(app, app.container)
            }
        }
    }
}
