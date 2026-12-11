package app.todo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay

@Composable
fun TodoRoot(model: TodoViewModel) {
    val screen = model.screen
    val context = LocalContext.current
    val prompt = model.notifyPrompt
    BackHandler(enabled = prompt != null) {
        model.dismissNotifyPrompt(context, rememberChoice = false)
    }
    BackHandler(enabled = prompt == null && screen !is TodoViewModel.Screen.Today) {
        model.back()
    }
    LaunchedEffect(model.undo) {
        if (model.undo != null) {
            delay(4000)
            model.commitUndo()
        }
    }
    TodoTheme {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            AnimatedContent(
                targetState = screen,
                contentKey = { target ->
                    when (target) {
                        is TodoViewModel.Screen.Detail -> "detail:${target.id}"
                        else -> target.toString()
                    }
                },
                transitionSpec = {
                    val from = screenDepth(initialState)
                    val to = screenDepth(targetState)
                    when {
                        to > from -> (slideInHorizontally(tween(220)) { it / 3 } + fadeIn(tween(180)))
                            .togetherWith(slideOutHorizontally(tween(220)) { -it / 6 } + fadeOut(tween(150)))
                        to < from -> (slideInHorizontally(tween(200)) { -it / 6 } + fadeIn(tween(180)))
                            .togetherWith(slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(150)))
                        else -> fadeIn(tween(160)).togetherWith(fadeOut(tween(160)))
                    }
                },
                label = "screen",
            ) { current ->
                when (current) {
                    TodoViewModel.Screen.Today -> TodayScreen(model)
                    TodoViewModel.Screen.Upcoming -> UpcomingScreen(model)
                    TodoViewModel.Screen.History -> HistoryScreen(model)
                    TodoViewModel.Screen.Cycle -> CycleScreen(model)
                    is TodoViewModel.Screen.Detail -> DetailScreen(model, current.id)
                }
            }
            if (prompt != null) {
                NotifyPromptDialog(
                    status = prompt,
                    onRequestNotification = { model.onRequestNotificationPermission?.invoke() },
                    onOpenExactAlarm = { model.onOpenExactAlarmSettings?.invoke() },
                    onOpenBackground = { model.onOpenBackgroundSettings?.invoke() },
                    onDismissLater = { model.dismissNotifyPrompt(context, rememberChoice = true) },
                    onDone = { model.dismissNotifyPrompt(context, rememberChoice = false) },
                )
            }
        }
    }
}

private fun screenDepth(screen: TodoViewModel.Screen): Int = when (screen) {
    TodoViewModel.Screen.Today -> 0
    TodoViewModel.Screen.Upcoming,
    TodoViewModel.Screen.History,
    TodoViewModel.Screen.Cycle,
    -> 1
    is TodoViewModel.Screen.Detail -> 2
}
