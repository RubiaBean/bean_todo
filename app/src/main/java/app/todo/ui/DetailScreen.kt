@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.todo.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.todo.data.TodoItem
import app.todo.model.Category
import app.todo.model.Repeat
import app.todo.model.clockLabel
import app.todo.model.fullDate
import app.todo.model.validMonthDay
import app.todo.model.widgetLeadLabel
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun DetailScreen(model: TodoViewModel, id: Long) {
    val todoLoaded by model.todoLoaded.collectAsStateWithLifecycle()
    val todayBundle by model.today.collectAsStateWithLifecycle()
    val upcoming by model.upcoming.collectAsStateWithLifecycle()
    val history by model.history.collectAsStateWithLifecycle()
    val item = (todayBundle.open + todayBundle.completed + upcoming.items + history.entries.map { it.item })
        .distinctBy { it.id }
        .firstOrNull { it.id == id }
    if (item == null) {
        if (todoLoaded) {
            LaunchedEffect(id, todoLoaded) { model.back() }
        }
        Box(Modifier.fillMaxSize())
        return
    }
    var confirmDelete by rememberSaveable(id) { mutableStateOf(false) }
    var confirmRemoveImagePath by rememberSaveable(id) { mutableStateOf<String?>(null) }
    var deleted by rememberSaveable(id) { mutableStateOf(false) }
    var previewPath by rememberSaveable(id) { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        NavBar(backLabel = model.backLabel, onBack = model::back, title = "详情")
        Spacer(Modifier.height(8.dp))
        InsetCard {
            TitleField(item = item, deleted = deleted, onCommit = { model.updateTitle(id, it) })
            Hairline(startPadding = 16.dp)
            NotesField(item = item, deleted = deleted, onCommit = { model.updateNotes(id, it) })
        }
        Segmented(
            selected = item.repeat,
            onSelect = { model.updateRepeat(id, it) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
        )
        when (item.repeat) {
            Repeat.ONCE -> OnceDate(item, todayBundle.date, model)
            Repeat.YEARLY -> YearlyDate(item, todayBundle.date, model)
            Repeat.WEEKLY -> WeekdayChoices(item, model)
            Repeat.DAILY -> Unit
        }
        TimeAndCategory(item, model)
        ImageSection(
            item = item,
            onPreview = { previewPath = it },
            onRemove = { confirmRemoveImagePath = it },
            onAdd = { model.addImages(id, it) },
        )
        Spacer(Modifier.height(18.dp))
        InsetCard {
            ClearRow("删除") { confirmDelete = true }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "删除这条待办？",
            message = "删除「${item.title}」后不能恢复。",
            confirmLabel = "删除",
            onConfirm = {
                confirmDelete = false
                deleted = true
                model.delete(id)
            },
            onDismiss = { confirmDelete = false },
        )
    }

    confirmRemoveImagePath?.let { path ->
        ConfirmDialog(
            title = "删除这张图片？",
            message = "删除后不能恢复。",
            confirmLabel = "删除",
            onConfirm = {
                confirmRemoveImagePath = null
                model.removeImage(id, path)
            },
            onDismiss = { confirmRemoveImagePath = null },
        )
    }

    previewPath?.let { path ->
        ImagePreviewDialog(path = path, onDismiss = { previewPath = null })
    }
}

@Composable
private fun TitleField(item: TodoItem, deleted: Boolean, onCommit: (String) -> Unit) {
    var title by rememberSaveable(item.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(item.title))
    }
    var lastSaved by rememberSaveable(item.id) { mutableStateOf(item.title) }
    LaunchedEffect(title.text) {
        val cleaned = title.text.replace('\n', ' ').trim()
        if (cleaned.isEmpty() || cleaned == lastSaved) return@LaunchedEffect
        delay(350)
        if (!deleted) {
            lastSaved = cleaned
            onCommit(cleaned)
        }
    }
    DisposableEffect(item.id) {
        onDispose {
            val cleaned = title.text.replace('\n', ' ').trim()
            if (!deleted && cleaned.isNotEmpty() && cleaned != lastSaved) {
                onCommit(cleaned)
            }
        }
    }
    BasicTextField(
        value = title,
        onValueChange = { updated ->
            val sanitized = if (updated.text.contains('\n')) {
                updated.copy(text = updated.text.replace('\n', ' '))
            } else {
                updated
            }
            title = sanitized
        },
        textStyle = TextStyle(
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        decorationBox = { inner ->
            Column {
                Box {
                    if (title.text.isEmpty()) {
                        Text(
                            text = "待办名称",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    inner()
                }
                if (title.text.isBlank()) {
                    Text(
                        text = "标题不能为空，返回后将保留原标题",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        },
    )
}

@Composable
private fun NotesField(item: TodoItem, deleted: Boolean, onCommit: (String) -> Unit) {
    var notes by rememberSaveable(item.id) { mutableStateOf(item.notes) }
    var lastSaved by rememberSaveable(item.id) { mutableStateOf(item.notes) }
    LaunchedEffect(notes) {
        if (notes == lastSaved) return@LaunchedEffect
        delay(350)
        if (!deleted) {
            lastSaved = notes
            onCommit(notes)
        }
    }
    DisposableEffect(item.id) {
        onDispose {
            if (!deleted && notes != lastSaved) {
                onCommit(notes)
            }
        }
    }
    BasicTextField(
        value = notes,
        onValueChange = { notes = it },
        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 84.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        decorationBox = { inner ->
            Box {
                if (notes.isEmpty()) {
                    Text("备注", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
                }
                inner()
            }
        },
    )
}

@Composable
private fun OnceDate(item: TodoItem, today: LocalDate, model: TodoViewModel) {
    var open by rememberSaveable(item.id) { mutableStateOf(false) }
    var shownStr by rememberSaveable(item.id) {
        mutableStateOf(YearMonth.from(item.dueDate ?: today).toString())
    }
    val shown = YearMonth.parse(shownStr)
    InsetCard {
        SettingRow(
            label = "日期",
            value = item.dueDate?.let { fullDate(it, today) } ?: "无",
            showChevron = true,
            onClick = { open = !open },
        )
        if (open) {
            Hairline(startPadding = 16.dp)
            MonthCalendar(
                month = shown,
                length = shown.lengthOfMonth(),
                selectedMonth = item.dueDate?.monthValue,
                selectedDay = item.dueDate?.dayOfMonth,
                today = today,
                onMonth = { shownStr = it.toString() },
                onDay = { day ->
                    model.updateDueDate(item.id, LocalDate.of(shown.year, shown.monthValue, day))
                    open = false
                },
                selectedYear = item.dueDate?.year,
            )
        }
        if (item.dueDate != null) {
            Hairline(startPadding = 16.dp)
            SettingRow(label = "不设日期", onClick = {
                model.updateDueDate(item.id, null)
                open = false
            })
        }
    }
}

@Composable
private fun YearlyDate(item: TodoItem, today: LocalDate, model: TodoViewModel) {
    val month = item.month ?: today.monthValue
    val day = item.day ?: today.dayOfMonth
    var open by rememberSaveable(item.id) { mutableStateOf(false) }
    var shownStr by rememberSaveable(item.id) {
        mutableStateOf(YearMonth.of(today.year, month).toString())
    }
    val shown = YearMonth.parse(shownStr)
    val length = if (shown.monthValue == 2) 29 else shown.lengthOfMonth()
    InsetCard {
        SettingRow(
            label = "每年",
            value = "${month}月${day}日",
            showChevron = true,
            onClick = { open = !open },
        )
        if (open) {
            Hairline(startPadding = 16.dp)
            MonthCalendar(
                month = shown,
                length = length,
                selectedMonth = month,
                selectedDay = day,
                today = today,
                onMonth = { shownStr = it.toString() },
                onDay = { picked ->
                    if (validMonthDay(shown.monthValue, picked)) {
                        model.updateMonthDay(item.id, shown.monthValue, picked)
                        open = false
                    }
                },
            )
        }
    }
}

@Composable
private fun WeekdayChoices(item: TodoItem, model: TodoViewModel) {
    val mask = item.weekdays ?: 0
    val labels = listOf("一", "二", "三", "四", "五", "六", "日")
    InsetCard {
        Text(
            text = if (mask == 0) "周几 · 不选则本周完成一次" else "周几",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        ) {
            labels.forEachIndexed { index, label ->
                val bit = 1 shl index
                val active = mask and bit != 0
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                        )
                        .clickable {
                            val next = if (active) mask and bit.inv() else mask or bit
                            model.updateWeekdays(item.id, next)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 15.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeAndCategory(item: TodoItem, model: TodoViewModel) {
    val context = LocalContext.current
    var pickingApp by rememberSaveable(item.id) { mutableStateOf(false) }
    var pickingTime by rememberSaveable(item.id) { mutableStateOf(false) }
    var pickingLead by rememberSaveable(item.id) { mutableStateOf(false) }
    val appLabel = remember(item.appPackage) {
        val packageName = item.appPackage ?: return@remember "无"
        runCatching {
            val manager = context.packageManager
            manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault("未安装")
    }
    Spacer(Modifier.height(14.dp))
    InsetCard {
        ActionSettingRow(
            label = "时间",
            value = item.minutes?.let(::clockLabel) ?: "无",
            canClear = item.minutes != null,
            onClear = { model.updateMinutes(item.id, null) },
            onClick = { pickingTime = true },
        )
        if (item.minutes != null) {
            Hairline(startPadding = 16.dp)
            SettingRow(
                label = "小组件",
                value = widgetLeadLabel(item.widgetLeadMinutes),
                showChevron = true,
                onClick = { pickingLead = true },
            )
            if (model.notifyStatus.missingNotification || model.notifyStatus.missingExactAlarm) {
                Hairline(startPadding = 16.dp)
                SettingRow(
                    label = "提醒权限未开启",
                    value = "去开启",
                    showChevron = true,
                    onClick = { model.openNotifyPrompt(context) },
                )
            }
        }
        Hairline(startPadding = 16.dp)
        Text(
            text = "类别",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp),
        )
        CategoryChoices(
            selected = item.category,
            onSelect = { model.updateCategory(item.id, it) },
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        )
        Hairline(startPadding = 16.dp)
        ActionSettingRow(
            label = "应用",
            value = appLabel,
            canClear = item.appPackage != null,
            onClear = { model.updateApp(item.id, null) },
            onClick = { pickingApp = true },
        )
    }
    if (pickingTime) {
        ClockPickerSheet(
            title = "时间",
            initialMinutes = item.minutes ?: 8 * 60,
            onConfirm = {
                model.updateMinutes(item.id, it)
                pickingTime = false
            },
            onDismiss = { pickingTime = false },
        )
    }
    if (pickingLead) {
        val leadOptions = remember { (0..12).map { if (it == 0) "到点显示" else "提前 $it 小时" } }
        val currentIndex = ((item.widgetLeadMinutes ?: 60) / 60).coerceIn(0, 12)
        WheelPickerSheet(
            title = "小组件提前显示",
            items = leadOptions,
            initialIndex = currentIndex,
            onConfirm = {
                model.updateWidgetLead(item.id, it * 60)
                pickingLead = false
            },
            onDismiss = { pickingLead = false },
        )
    }
    if (pickingApp) {
        AppPickerSheet(
            onPick = {
                model.updateApp(item.id, it)
                pickingApp = false
            },
            onDismiss = { pickingApp = false },
        )
    }
}

@Composable
private fun ActionSettingRow(
    label: String,
    value: String,
    canClear: Boolean,
    onClear: () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, modifier = Modifier.weight(1f))
        if (canClear) {
            Box(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onClear)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "清除",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp,
                )
            }
        }
        Text(
            text = value,
            color = if (canClear) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 15.sp,
            modifier = Modifier.padding(start = 4.dp),
        )
        ChevronRight(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

@Composable
private fun AppPickerSheet(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var apps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    LaunchedEffect(Unit) {
        val manager = context.packageManager
        apps = withContext(Dispatchers.IO) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            manager.queryIntentActivities(intent, 0)
                .map { it.loadLabel(manager).toString() to it.activityInfo.packageName }
                .filter { it.second != "app.todo" }
                .distinctBy { it.second }
                .sortedBy { it.first }
        }
        loading = false
    }
    val shown = apps.filter { query.isBlank() || it.first.contains(query, ignoreCase = true) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 360.dp, max = 520.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", color = MaterialTheme.colorScheme.primary, fontSize = 17.sp)
                }
                Text(
                    text = "选择应用",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.size(60.dp))
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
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
                        Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            if (query.isEmpty()) {
                                Text("搜索应用", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
                            }
                            inner()
                        }
                        if (query.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clickable { query = "" },
                                contentAlignment = Alignment.Center,
                            ) {
                                ClearGlyph(color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                },
            )
            when {
                loading -> Box(
                    Modifier.fillMaxWidth().padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("正在读取应用…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
                }
                shown.isEmpty() -> Box(
                    Modifier.fillMaxWidth().padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("没有找到应用", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
                }
                else -> LazyColumn(Modifier.fillMaxWidth()) {
                    itemsIndexed(shown, key = { _, item -> item.second }) { index, (label, packageName) ->
                        if (index > 0) Hairline(startPadding = 52.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onPick(packageName) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppGlyph(packageName, Modifier.padding(end = 12.dp))
                            Text(
                                text = label,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 17.sp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryChoices(selected: Category?, onSelect: (Category?) -> Unit, modifier: Modifier = Modifier) {
    val options = listOf(
        null to "无",
        Category.LIFE to "生活",
        Category.GAME to "游戏",
        Category.WORK to "牛马",
        Category.OTHER to "其他",
    )
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(2.dp),
    ) {
        options.forEach { (category, label) ->
            val active = category == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable { onSelect(category) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 14.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (active) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
    }
}

@Composable
private fun ImageSection(
    item: TodoItem,
    onPreview: (String) -> Unit,
    onRemove: (String) -> Unit,
    onAdd: (List<android.net.Uri>) -> Unit,
) {
    val remaining = (9 - item.imagePaths.size).coerceAtLeast(0)
    val singlePicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) onAdd(listOf(uri))
    }
    val multiPicker = rememberLauncherForActivityResult(PickMultipleVisualMedia(9)) { uris ->
        if (uris.isNotEmpty()) onAdd(uris)
    }
    Spacer(Modifier.height(14.dp))
    InsetCard {
        if (item.imagePaths.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
            ) {
                item.imagePaths.forEach { path ->
                    TodoImage(
                        path = path,
                        onPreview = { onPreview(path) },
                        onRemove = { onRemove(path) },
                    )
                }
            }
            if (remaining > 0) {
                Hairline(startPadding = 16.dp)
            }
        }
        if (remaining > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable {
                        val request = PickVisualMediaRequest(PickVisualMedia.ImageOnly)
                        if (remaining == 1) singlePicker.launch(request) else multiPicker.launch(request)
                    }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "添加图片",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 17.sp,
                    modifier = Modifier.weight(1f),
                )
                if (item.imagePaths.isNotEmpty()) {
                    Text(
                        text = "${item.imagePaths.size}/9",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun TodoImage(path: String, onPreview: () -> Unit, onRemove: () -> Unit) {
    var bitmap by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) {
        bitmap = withContext(Dispatchers.IO) {
            decodeSampledBitmap(path, 280)
        }
    }
    Box(Modifier.padding(end = 10.dp)) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = "待办图片，点击查看大图",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onPreview),
            )
        } else {
            Box(
                Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(28.dp)
                .semantics { contentDescription = "删除图片" }
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "×",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun ImagePreviewDialog(path: String, onDismiss: () -> Unit) {
    var bitmap by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) {
        bitmap = withContext(Dispatchers.IO) {
            decodeSampledBitmap(path, 1440)
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .clickable(onClick = onDismiss)
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val image = bitmap
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = "待办大图",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Text(
                    text = "正在加载图片…",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(32.dp),
                )
            }
        }
    }
}
