package com.quire.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.quire.reader.core.util.AppRoutes
import com.quire.reader.di.AppContainer
import com.quire.reader.feature.home.HomeScreen
import com.quire.reader.feature.library.LibraryScreen
import com.quire.reader.feature.reader.ReaderScreen
import com.quire.reader.feature.settings.SettingsScreen

/**
 * The single navigation graph for the app.
 *
 * Three top-level destinations — Home, Library, Settings — plus the Reader,
 * which is pushed onto the back stack with a book id argument.
 */
@Composable
fun QuireNavHost(
    container: AppContainer,
    initialIntent: android.content.Intent?
) {
    val navController = rememberNavController()

    // If launched from the continue-reading notification, jump straight to
    // the requested book.
    LaunchedEffect(initialIntent) {
        val bookId = initialIntent?.getLongExtra(AppRoutes.EXTRA_BOOK_ID, -1L) ?: -1L
        if (bookId > 0L) {
            navController.navigate(AppRoutes.reader(bookId)) {
                popUpTo(AppRoutes.HOME)
            }
            // Tell the notifier we fulfilled the nudge.
            container.continueReadingNotifier.cancel()
        }
    }

    // Observe fresh intents delivered while the app is already running.
    LaunchedEffect(Unit) {
        NavHostBus.observe { intent ->
            val bookId = intent.getLongExtra(AppRoutes.EXTRA_BOOK_ID, -1L)
            if (bookId > 0L) {
                navController.navigate(AppRoutes.reader(bookId)) {
                    popUpTo(AppRoutes.HOME)
                }
                container.continueReadingNotifier.cancel()
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = AppRoutes.HOME
    ) {
        composable(AppRoutes.HOME) {
            HomeScreen(
                container = container,
                onOpenBook = { id -> navController.navigate(AppRoutes.reader(id)) },
                onOpenLibrary = { navController.navigate(AppRoutes.LIBRARY) },
                onOpenSettings = { navController.navigate(AppRoutes.SETTINGS) }
            )
        }

        composable(AppRoutes.LIBRARY) {
            LibraryScreen(
                container = container,
                onOpenBook = { id -> navController.navigate(AppRoutes.reader(id)) },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = AppRoutes.READER,
            arguments = listOf(
                navArgument(AppRoutes.ARG_BOOK_ID) { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val bookId = backStackEntry.arguments?.getLong(AppRoutes.ARG_BOOK_ID)
                ?: error("reader route missing book id")
            ReaderScreen(
                container = container,
                bookId = bookId,
                onBack = { navController.popBackStack() },
                onOpenSettings = { navController.navigate(AppRoutes.SETTINGS) }
            )
        }

        composable(AppRoutes.SETTINGS) {
            SettingsScreen(
                container = container,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
