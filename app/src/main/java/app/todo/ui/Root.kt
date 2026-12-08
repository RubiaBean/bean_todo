package app.todo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun TodoRoot(model: TodoViewModel) {
    val screen = model.screen
    BackHandler(enabled = screen !is TodoViewModel.Screen.Today) {
        model.back()
    }
    TodoTheme {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime)),
        ) {
            when (screen) {
                TodoViewModel.Screen.Today -> TodayScreen(model)
                TodoViewModel.Screen.Upcoming -> UpcomingScreen(model)
                TodoViewModel.Screen.History -> HistoryScreen(model)
                TodoViewModel.Screen.Cycle -> CycleScreen(model)
                is TodoViewModel.Screen.Detail -> DetailScreen(model, screen.id)
            }
        }
    }
}
