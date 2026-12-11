package app.todo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
import app.todo.model.Category
import app.todo.model.Repeat
import app.todo.model.cycleHomeLabel
import app.todo.model.fullDate
import app.todo.model.matchesQuery
import app.todo.model.projectCycle
import app.todo.model.todayGroups
import app.todo.parse.InputParser
import java.time.LocalDate
import kotlinx.coroutines.delay

@Composable
fun TodayScreen(model: TodoViewModel) {
    val todoLoaded by model.todoLoaded.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val upcoming by model.upcoming.collectAsStateWithLifecycle()
    val history by model.history.collectAsStateWithLifecycle()
    val periods by model.periods.collectAsStateWithLifecycle()
    val cycleLabel = cycleHomeLabel(projectCycle(periods, model.cycleSettings, today.date))
    val searching = model.query.isNotBlank()
    val allToday = today.open + today.completed
    val availableCategories = Category.entries.filter { cat -> allToday.any { it.category == cat } }
    LaunchedEffect(todoLoaded, availableCategories, model.selectedCategory) {
        if (todoLoaded && model.selectedCategory != null && model.selectedCategory !in availableCategories) {
            model.selectedCategory = null
        }
    }
    val selectedCategory = model.selectedCategory
    val filteredOpen = if (selectedCategory == null) today.open else today.open.filter { it.category == selectedCategory }
    val filteredCompleted = if (selectedCategory == null) today.completed else today.completed.filter { it.category == selectedCategory }
    val results = if (searching) searchGroups(model.query, today.open, today.completed, upcoming, history) else emptyList()
    val visibleCompleted = if (model.completedExpanded) {
        filteredCompleted
    } else {
        filteredCompleted.filter { it.id == model.pinnedCompletedId }
    }
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = searching) {
        model.query = ""
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "今天",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                TopAction(label = "历史", onClick = model::openHistory)
                TopAction(label = "稍后", onClick = model::openUpcoming)
            }
            Text(
                text = fullDate(today.date),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 15.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
            val cycleTint = if (periods.isEmpty()) {
                MaterialTheme.colorScheme.primary
            } else {
                periodInk(isSystemInDarkTheme())
            }
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = model::openCycle),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(cycleTint),
                    )
                    Text(
                        text = cycleLabel,
                        color = cycleTint,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 7.dp, end = 6.dp),
                    )
                    ChevronRight(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        width = 6.dp,
                        height = 10.dp,
                    )
                }
            }
        }
        SearchField(text = model.query, onText = { model.query = it })
        if (!searching && availableCategories.isNotEmpty()) {
            CategoryFilterRow(
                categories = availableCategories,
                selected = selectedCategory,
                onSelect = { model.selectedCategory = it },
            )
        }
        BoxList(
            modifier = Modifier.weight(1f),
            empty = if (searching) results.isEmpty() else todoLoaded && filteredOpen.isEmpty() && filteredCompleted.isEmpty(),
            emptyText = when {
                searching -> "没有找到匹配的内容"
                selectedCategory != null -> "今天没有${selectedCategory.label}待办"
                else -> "今天还没有待办"
            },
            emptyHint = if (searching || selectedCategory != null) null else "在下方输入，例如「明天8点开会」",
            finished = !searching && todoLoaded && filteredOpen.isEmpty() && filteredCompleted.isNotEmpty(),
        ) {
            if (searching) {
                SearchResults(model, today.date, results)
            } else {
                TodayCards(
                    model = model,
                    open = filteredOpen,
                    completed = filteredCompleted,
                    date = today.date,
                    visibleCompleted = visibleCompleted,
                    onRequestClear = { confirmClear = true },
                )
            }
        }
        model.undo?.let { activeUndo ->
            UndoBanner(
                message = activeUndo.label,
                onUndo = model::performUndo,
                onDismiss = model::commitUndo,
            )
        }
        InputBar(
            text = model.draft,
            onText = {
                model.draft = it
                if (model.notice != null) model.clearNotice()
            },
            chip = model.chip,
            onChip = { model.chip = it },
            notice = model.notice,
            focusTick = model.focusInputTick,
            onDismissNotice = model::clearNotice,
            onSubmit = { model.add(model.draft, model.chip) },
        )
    }

    if (confirmClear) {
        val count = today.open.size + today.completed.size
        ConfirmDialog(
            title = "清除今天的待办？",
            message = "这会删除今天列表里的 $count 项待办，不能恢复。",
            confirmLabel = "清除",
            onConfirm = {
                confirmClear = false
                model.clearToday()
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun CategoryFilterRow(
    categories: List<Category>,
    selected: Category?,
    onSelect: (Category?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChipPill(
            label = "全部",
            active = selected == null,
            onClick = { onSelect(null) },
        )
        categories.forEach { category ->
            FilterChipPill(
                label = category.label,
                active = selected == category,
                onClick = { onSelect(if (selected == category) null else category) },
            )
        }
    }
}

@Composable
private fun FilterChipPill(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surface,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TopAction(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 17.sp,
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
    onRequestClear: () -> Unit,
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
            ClearRow("清除今天", onRequestClear)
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
                onToggle = {
                    revealedId = null
                    model.toggle(it.id)
                },
                onOpen = { item -> openRow(revealedId, item.id, { revealedId = it }, model) },
                onDelete = {
                    revealedId = null
                    model.deleteWithUndo(it.id, it.title)
                },
                extraActions = { onceActions(it, model, today = date) },
                overdueOn = date,
            )
            if (plain && index == openGroups.lastIndex) {
                if (completed.isNotEmpty()) {
                    Hairline()
                    CompletedBlock(model, completed, visibleCompleted, revealedId) { revealedId = it }
                }
                Hairline()
                ClearRow("清除今天", onRequestClear)
            }
        }
    }
    if (!plain) {
        InsetCard(Modifier.padding(top = 16.dp)) {
            if (completed.isNotEmpty()) {
                CompletedBlock(model, completed, visibleCompleted, revealedId) { revealedId = it }
                Hairline()
            }
            ClearRow("清除今天", onRequestClear)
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
        onToggle = {
            onReveal(null)
            model.toggle(it.id)
        },
        onOpen = { item -> openRow(revealedId, item.id, onReveal, model) },
        onDelete = {
            onReveal(null)
            model.deleteWithUndo(it.id, it.title)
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
    emptyHint: String? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(top = 12.dp, bottom = 12.dp),
    ) {
        when {
            empty -> Column(Modifier.padding(horizontal = 20.dp, vertical = 28.dp)) {
                Text(
                    text = emptyText,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 17.sp,
                )
                if (emptyHint != null) {
                    Text(
                        text = emptyHint,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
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
    focusTick: Int,
    onDismissNotice: () -> Unit,
    onSubmit: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    var handledTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(focusTick, windowFocused) {
        if (focusTick > handledTick && windowFocused) {
            handledTick = focusTick
            delay(80)
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Hairline(startPadding = 0.dp)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (notice != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable(onClick = onDismissNotice)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = notice,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "知道了",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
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
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                decorationBox = { inner ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(start = 14.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 12.dp),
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
                        if (text.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .semantics { contentDescription = "添加待办" }
                                    .clickable(onClick = onSubmit),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    ArrowUpGlyph(color = Color.White)
                                }
                            }
                        }
                    }
                },
            )
        }
    }
}

private fun hintFor(chip: Repeat): String = when (chip) {
    Repeat.ONCE -> "明天8点开会"
    Repeat.DAILY -> "每天倒垃圾"
    Repeat.WEEKLY -> "每周练琴"
    Repeat.YEARLY -> "每年6月1日儿童节"
}

private fun highlight(text: String, color: Color) = VisualTransformation {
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
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp),
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(start = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchGlyph(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 8.dp),
                ) {
                    if (text.isEmpty()) {
                        Text("搜索", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 17.sp)
                    }
                    inner()
                }
                if (text.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .semantics { contentDescription = "清空搜索" }
                            .clickable { onText("") },
                        contentAlignment = Alignment.Center,
                    ) {
                        ClearGlyph(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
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
    fun hit(item: TodoItem) = matchesQuery(item.title, item.notes, query, item.category?.label)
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
        GroupLabel(label, Modifier.padding(top = if (index == 0) 8.dp else 18.dp))
        InsetCard {
            rows.forEachIndexed { rowIndex, row ->
                if (rowIndex > 0) Hairline()
                SwipeRows(
                    items = listOf(row.item),
                    done = row.done,
                    revealedId = revealedId,
                    onReveal = { revealedId = it },
                    onToggle = {
                        revealedId = null
                        val key = row.historyKey
                        if (key != null) model.reopenHistory(key.first, key.second) else model.toggle(it.id)
                    },
                    onOpen = { item -> openRow(revealedId, item.id, { revealedId = it }, model) },
                    onDelete = {
                        revealedId = null
                        model.deleteWithUndo(it.id, it.title)
                    },
                    extraActions = { onceActions(it, model, today = date) },
                    overdueOn = date,
                )
            }
        }
    }
}
