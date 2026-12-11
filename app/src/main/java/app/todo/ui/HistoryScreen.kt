package app.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.todo.model.fullDate

@Composable
fun HistoryScreen(model: TodoViewModel) {
    val todoLoaded by model.todoLoaded.collectAsStateWithLifecycle()
    val history by model.history.collectAsStateWithLifecycle()
    val groups = history.entries.groupBy { it.completedOn }
    Column(Modifier.fillMaxSize()) {
        NavBar(backLabel = "今天", onBack = model::openToday)
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "header") {
                Text(
                    text = "历史",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
                )
                when {
                    !todoLoaded -> Unit
                    groups.isEmpty() -> {
                        Text(
                            text = "还没有历史待办",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 17.sp,
                            modifier = Modifier.padding(start = 20.dp, top = 28.dp),
                        )
                    }
                    else -> {
                        Text(
                            text = "点圆圈可恢复到待办",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(start = 20.dp, top = 4.dp),
                        )
                    }
                }
            }
            groups.forEach { (date, entries) ->
                item(key = "label-$date") {
                    GroupLabel(
                        text = if (date == history.date) "今天" else fullDate(date, history.date),
                        modifier = Modifier.padding(top = 18.dp),
                    )
                }
                itemsIndexed(
                    items = entries,
                    key = { _, entry -> "${entry.item.id}-${entry.occurrence}-${entry.completedOn}" },
                ) { index, entry ->
                    val top = if (index == 0) 12.dp else 0.dp
                    val bottom = if (index == entries.lastIndex) 12.dp else 0.dp
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(
                                RoundedCornerShape(
                                    topStart = top,
                                    topEnd = top,
                                    bottomStart = bottom,
                                    bottomEnd = bottom,
                                ),
                            )
                            .background(MaterialTheme.colorScheme.surface),
                    ) {
                        if (index > 0) Hairline()
                        TodoRow(
                            item = entry.item,
                            done = true,
                            onToggle = { model.reopenHistory(entry.item.id, entry.occurrence) },
                            onOpen = { model.openDetail(entry.item.id) },
                        )
                    }
                }
            }
        }
    }
}
