package app.todo.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.todo.model.upcomingHeading

@Composable
fun UpcomingScreen(model: TodoViewModel) {
    val todoLoaded by model.todoLoaded.collectAsStateWithLifecycle()
    val upcoming by model.upcoming.collectAsStateWithLifecycle()
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        NavBar(backLabel = "今天", onBack = model::openToday)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = "稍后",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
            )
            if (todoLoaded && upcoming.items.isEmpty()) {
                Text(
                    text = "没有稍后的待办",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 17.sp,
                    modifier = Modifier.padding(start = 20.dp, top = 28.dp),
                )
            } else if (upcoming.items.isNotEmpty()) {
                val groups = upcoming.items
                    .filter { it.scheduleOn != null }
                    .groupBy { it.scheduleOn!! }
                    .toSortedMap()
                var revealedId by remember { mutableStateOf<Long?>(null) }
                groups.entries.forEachIndexed { index, (date, items) ->
                    GroupLabel(
                        upcomingHeading(date, upcoming.date),
                        Modifier.padding(top = if (index == 0) 16.dp else 18.dp),
                    )
                    InsetCard {
                        SwipeRows(
                            items = items,
                            done = false,
                            revealedId = revealedId,
                            onReveal = { revealedId = it },
                            onToggle = { item ->
                                revealedId = null
                                model.toggleUpcoming(item.id, item.title, item.scheduleOn ?: upcoming.date)
                            },
                            onOpen = { item ->
                                if (revealedId == item.id) {
                                    revealedId = null
                                } else {
                                    revealedId = null
                                    model.openDetail(item.id)
                                }
                            },
                            onDelete = {
                                revealedId = null
                                model.deleteWithUndo(it.id, it.title)
                            },
                            extraActions = { onceActions(it, model, today = upcoming.date) },
                        )
                    }
                }
                InsetCard(Modifier.padding(top = 16.dp)) {
                    ClearRow("清除稍后") { confirmClear = true }
                }
            }
        }
        model.undo?.let { activeUndo ->
            UndoBanner(
                message = activeUndo.label,
                onUndo = model::performUndo,
                onDismiss = model::commitUndo,
            )
        }
    }

    if (confirmClear) {
        ConfirmDialog(
            title = "清除稍后的待办？",
            message = "这会删除稍后列表里的 ${upcoming.items.size} 项待办，不能恢复。",
            confirmLabel = "清除",
            onConfirm = {
                confirmClear = false
                model.clearUpcoming()
            },
            onDismiss = { confirmClear = false },
        )
    }
}
