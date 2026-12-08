package app.todo.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.todo.model.upcomingHeading

@Composable
fun UpcomingScreen(model: TodoViewModel) {
    val today by model.today.collectAsStateWithLifecycle()
    val upcoming by model.upcoming.collectAsStateWithLifecycle()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        BackButton(onClick = model::openToday, label = "今天")
        Text(
            text = "稍后",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
        )
        if (upcoming.items.isEmpty()) {
            Text(
                text = "没有稍后的待办",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 17.sp,
                modifier = Modifier.padding(start = 20.dp, top = 28.dp),
            )
        } else {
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
                            if (today.completed.none { done -> done.id == item.id }) model.toggle(item.id)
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
                            model.delete(it.id)
                        },
                        extraActions = { onceActions(it, model) },
                    )
                }
            }
            InsetCard(Modifier.padding(top = 16.dp)) {
                ClearRow("清除稍后", model::clearUpcoming)
            }
        }
    }
}

@Composable
fun BackButton(onClick: () -> Unit, label: String = "返回") {
    Row(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackChevron(color = MaterialTheme.colorScheme.primary)
        Text(
            text = label,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 17.sp,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}
