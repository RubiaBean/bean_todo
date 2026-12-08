package app.todo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.todo.data.HistoryBundle
import app.todo.data.TodoItem
import app.todo.data.UpcomingBundle
import app.todo.model.Repeat
import app.todo.model.cycleHomeLabel
import app.todo.model.fullDate
import app.todo.model.matchesQuery
import app.todo.model.projectCycle
import app.todo.model.todayGroups
import app.todo.parse.InputParser
import java.time.LocalDate

@Composable
fun TodayScreen(model: TodoViewModel) {
    val today by model.today.collectAsStateWithLifecycle()
    val upcoming by model.upcoming.collectAsStateWithLifecycle()
    val history by model.history.collectAsStateWithLifecycle()
    val periods by model.periods.collectAsStateWithLifecycle()
    val cycleLabel = cycleHomeLabel(projectCycle(periods, model.cycleSettings, today.date))
    val searching = model.query.isNotBlank()
    val results = if (searching) searchGroups(model.query, today.open, today.completed, upcoming, history) else emptyList()
    val visibleCompleted = if (model.completedExpanded) {
        today.completed
    } else {
        today.completed.filter { it.id == model.pinnedCompletedId }
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "今天",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = fullDate(today.date),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(
                    text = cycleLabel,
                    color = if (periods.isEmpty()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        periodInk(isSystemInDarkTheme())
                    },
                    fontSize = 17.sp,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = model::openCycle)
                        .padding(vertical = 12.dp),
                )
            }
            Text(
                text = "历史",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 17.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = model::openHistory)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            )
            Text(
                text = "稍后",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 17.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = model::openUpcoming)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }
        SearchField(text = model.query, onText = { model.query = it })
        BoxList(
            modifier = Modifier.weight(1f),
            empty = if (searching) results.isEmpty() else today.open.isEmpty() && today.completed.isEmpty(),
            emptyText = if (searching) "没有找到" else "今天还没有待办",
            finished = !searching && today.open.isEmpty() && today.completed.isNotEmpty(),
        ) {
            if (searching) {
                SearchResults(model, today.date, results)
            } else {
                TodayCards(model, today.open, today.completed, today.date, visibleCompleted)
            }
        }
        InputBar(
            text = model.draft,
            onText = { model.draft = it },
            chip = model.chip,
            onChip = { model.chip = it },
            notice = model.notice,
            onSubmit = { model.add(model.draft, model.chip) },
        )
    }
}

@Composable
private fun TodayCards(
    model: TodoViewModel,
    open: List<TodoItem>,
    completed: List<TodoItem>,
    date: LocalDate,
    visibleCompleted: List<TodoItem>,
) {
    if (open.isEmpty() && completed.isEmpty()) return
    val openGroups = todayGroups(open.map { it.minutes }).map { group ->
        group.label to group.indexes.map { open[it] }
    }
    var revealedId by remember { mutableStateOf<Long?>(null) }
    val plain = openGroups.all { it.first == null }
    if (openGroups.isEmpty()) {
        InsetCard {
            CompletedBlock(model, completed, visibleCompleted, revealedId) { revealedId = it }
            Hairline()
            ClearRow("清除今天", model::clearToday)
        }
        return
    }
    openGroups.forEachIndexed { index, (label, items) ->
        if (label != null) {
            GroupLabel(label, Modifier.padding(top = if (index == 0) 0.dp else 18.dp))
        }
        InsetCard {
            SwipeRows(
                items = items,
                done = false,
                revealedId = revealedId,
                onReveal = { revealedId = it },
                onToggle = { model.toggle(it.id) },
                onOpen = { item -> openRow(revealedId, item.id, { revealedId = it }, model) },
                onDelete = {
                    revealedId = null
                    model.delete(it.id)
                },
                extraActions = { onceActions(it, model) },
                overdueOn = date,
            )
            if (plain && index == openGroups.lastIndex) {
                if (completed.isNotEmpty()) {
                    Hairline()
                    CompletedBlock(model, completed, visibleCompleted, revealedId) { revealedId = it }
                }
                Hairline()
                ClearRow("清除今天", model::clearToday)
            }
        }
    }
    if (!plain) {
        InsetCard(Modifier.padding(top = 16.dp)) {
            if (completed.isNotEmpty()) {
                CompletedBlock(model, completed, visibleCompleted, revealedId) { revealedId = it }
                Hairline()
            }
            ClearRow("清除今天", model::clearToday)
        }
    }
}

private fun openRow(
    revealedId: Long?,
    id: Long,
    onReveal: (Long?) -> Unit,
    model: TodoViewModel,
) {
    if (revealedId == id) {
        onReveal(null)
    } else {
        onReveal(null)
        model.openDetail(id)
    }
}

@Composable
private fun CompletedBlock(
    model: TodoViewModel,
    completed: List<TodoItem>,
    visibleCompleted: List<TodoItem>,
    revealedId: Long?,
    onReveal: (Long?) -> Unit,
) {
    CompletedHeader(
        count = completed.size,
        expanded = model.completedExpanded,
        onClick = { model.setExpanded(!model.completedExpanded) },
    )
    SwipeRows(
        items = visibleCompleted,
        done = true,
        revealedId = revealedId,
        onReveal = onReveal,
        onToggle = { model.toggle(it.id) },
        onOpen = { item -> openRow(revealedId, item.id, onReveal, model) },
        onDelete = {
            onReveal(null)
            model.delete(it.id)
        },
        animateCheck = { it.id == model.pinnedCompletedId },
        leadingDivider = true,
    )
}

@Composable
private fun BoxList(
    modifier: Modifier,
    empty: Boolean,
    finished: Boolean,
    emptyText: String = "今天还没有待办",
    content: @Composable () -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = 16.dp, bottom = 12.dp),
    ) {
        when {
            empty -> Text(
                text = emptyText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 17.sp,
                modifier = Modifier.padding(start = 20.dp, top = 28.dp),
            )
            finished -> Text(
                text = "都做完了",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 15.sp,
                modifier = Modifier.padding(start = 20.dp, bottom = 8.dp),
            )
        }
        content()
    }
}

@Composable
private fun InputBar(
    text: String,
    onText: (String) -> Unit,
    chip: Repeat,
    onChip: (Repeat) -> Unit,
    notice: String?,
    onSubmit: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (notice != null) {
            Text(
                text = notice,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                modifier = Modifier.padding(bottom = 8.dp, start = 4.dp),
            )
        }
        Segmented(selected = chip, onSelect = onChip)
        Spacer(Modifier.height(8.dp))
        BasicTextField(
            value = text,
            onValueChange = onText,
            singleLine = true,
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
            visualTransformation = highlight(text, MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = hintFor(chip),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 17.sp,
                        )
                    }
                    inner()
                }
            },
        )
    }
}

private fun hintFor(chip: Repeat): String = when (chip) {
    Repeat.ONCE -> "明天8点开会"
    Repeat.DAILY -> "每天倒垃圾"
    Repeat.WEEKLY -> "每周练琴"
    Repeat.YEARLY -> "每年6月1日儿童节"
}

private fun highlight(text: String, color: androidx.compose.ui.graphics.Color) = VisualTransformation {
    val annotated = buildAnnotatedString {
        append(text)
        for (range in InputParser.marks(text)) {
            if (range.first <= range.last && range.last < text.length) {
                addStyle(SpanStyle(color = color), range.first, range.last + 1)
            }
        }
    }
    TransformedText(annotated, OffsetMapping.Identity)
}

@Composable
private fun SearchField(text: String, onText: (String) -> Unit) {
    BasicTextField(
        value = text,
        onValueChange = onText,
        singleLine = true,
        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp),
        decorationBox = { inner ->
            Box(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                if (text.isEmpty()) {
                    Text("搜索", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 17.sp)
                }
                inner()
            }
        },
    )
}

private data class SearchRow(val item: TodoItem, val done: Boolean, val historyKey: Pair<Long, String>?)

private fun searchGroups(
    query: String,
    open: List<TodoItem>,
    completed: List<TodoItem>,
    upcoming: UpcomingBundle,
    history: HistoryBundle,
): List<Pair<String, List<SearchRow>>> {
    fun hit(item: TodoItem) = matchesQuery(item.title, item.notes, query)
    val todayRows = open.filter(::hit).map { SearchRow(it, false, null) } +
        completed.filter(::hit).map { SearchRow(it, true, null) }
    val todayIds = todayRows.map { it.item.id }.toSet()
    val later = upcoming.items.filter { hit(it) && it.id !in todayIds }.map { SearchRow(it, false, null) }
    val laterIds = later.map { it.item.id }.toSet()
    val past = history.entries
        .filter { hit(it.item) && it.item.id !in todayIds && it.item.id !in laterIds }
        .distinctBy { it.item.id }
        .map { SearchRow(it.item, true, it.item.id to it.occurrence) }
    return listOf("今天" to todayRows, "稍后" to later, "历史" to past).filter { it.second.isNotEmpty() }
}

@Composable
private fun SearchResults(
    model: TodoViewModel,
    date: LocalDate,
    groups: List<Pair<String, List<SearchRow>>>,
) {
    var revealedId by remember { mutableStateOf<Long?>(null) }
    groups.forEachIndexed { index, (label, rows) ->
        GroupLabel(label, Modifier.padding(top = if (index == 0) 12.dp else 18.dp))
        InsetCard {
            rows.forEachIndexed { rowIndex, row ->
                if (rowIndex > 0) Hairline()
                SwipeRows(
                    items = listOf(row.item),
                    done = row.done,
                    revealedId = revealedId,
                    onReveal = { revealedId = it },
                    onToggle = {
                        val key = row.historyKey
                        if (key != null) model.reopenHistory(key.first, key.second) else model.toggle(it.id)
                    },
                    onOpen = { item -> openRow(revealedId, item.id, { revealedId = it }, model) },
                    onDelete = {
                        revealedId = null
                        model.delete(it.id)
                    },
                    extraActions = { onceActions(it, model) },
                    overdueOn = date,
                )
            }
        }
    }
}
