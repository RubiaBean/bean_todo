package app.todo.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.todo.model.fullDate

@Composable
fun HistoryScreen(model: TodoViewModel) {
    val history by model.history.collectAsStateWithLifecycle()
    val groups = history.entries.groupBy { it.completedOn }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        BackButton(onClick = model::openToday, label = "今天")
        Text(
            text = "历史",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp),
        )
        if (groups.isEmpty()) {
            Text(
                text = "还没有历史待办",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 17.sp,
                modifier = Modifier.padding(start = 20.dp, top = 28.dp),
            )
        } else {
            groups.forEach { (date, entries) ->
                GroupLabel(
                    text = if (date == history.date) "今天" else fullDate(date, history.date),
                    modifier = Modifier.padding(top = 18.dp),
                )
                InsetCard {
                    entries.forEachIndexed { index, entry ->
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
