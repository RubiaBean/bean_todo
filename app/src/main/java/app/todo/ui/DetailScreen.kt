package app.todo.ui

import android.content.Intent
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.app.AlertDialog
import android.widget.LinearLayout
import android.widget.NumberPicker
import app.todo.data.TodoItem
import app.todo.model.Category
import app.todo.model.Repeat
import app.todo.model.clampedDate
import app.todo.model.clockLabel
import app.todo.model.fullDate
import app.todo.model.validMonthDay
import app.todo.model.widgetLeadLabel
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DetailScreen(model: TodoViewModel, id: Long) {
    val today by model.today.collectAsStateWithLifecycle()
    val upcoming by model.upcoming.collectAsStateWithLifecycle()
    val history by model.history.collectAsStateWithLifecycle()
    val item = (today.open + today.completed + upcoming.items + history.entries.map { it.item })
        .distinctBy { it.id }
        .firstOrNull { it.id == id }
    if (item == null) {
        LaunchedEffect(id) { model.back() }
        return
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        BackButton(onClick = model::back, label = model.backLabel)
        TitleField(item = item, onChange = { model.updateTitle(id, it) })
        Segmented(
            selected = item.repeat,
            onSelect = { model.updateRepeat(id, it) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
        )
        when (item.repeat) {
            Repeat.ONCE -> OnceDate(item, model)
            Repeat.YEARLY -> YearlyDate(item, model)
            Repeat.WEEKLY -> WeekdayChoices(item, model)
            Repeat.DAILY -> Unit
        }
        TimeAndCategory(item, model)
        NotesField(item = item, onChange = { model.updateNotes(id, it) })
        ImageRow(item = item, onRemove = { model.removeImage(id, it) }, onAdd = { model.addImages(id, it) })
        Spacer(Modifier.height(28.dp))
        Text(
            text = "删除",
            color = MaterialTheme.colorScheme.error,
            fontSize = 17.sp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { model.delete(id) }
                .padding(vertical = 12.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun TitleField(item: TodoItem, onChange: (String) -> Unit) {
    var title by remember(item.id) { mutableStateOf(TextFieldValue(item.title)) }
    BasicTextField(
        value = title,
        onValueChange = {
            title = it
            onChange(it.text)
        },
        textStyle = TextStyle(
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

@Composable
private fun OnceDate(item: TodoItem, model: TodoViewModel) {
    val today = LocalDate.now()
    var open by remember(item.id) { mutableStateOf(false) }
    var shown by remember(item.id) { mutableStateOf(YearMonth.from(item.dueDate ?: today)) }
    SettingCard {
        SettingRow(
            label = "日期",
            value = item.dueDate?.let { fullDate(it, today) } ?: "无",
            onClick = { open = !open },
        )
        if (open) {
            Hairline()
            MonthCalendar(
                month = shown,
                length = shown.lengthOfMonth(),
                selectedMonth = item.dueDate?.monthValue,
                selectedDay = item.dueDate?.dayOfMonth,
                onMonth = { shown = it },
                onDay = { day ->
                    model.updateDueDate(item.id, LocalDate.of(shown.year, shown.monthValue, day))
                    open = false
                },
            )
        }
        if (item.dueDate != null) {
            Hairline()
            SettingRow(label = "不设日期", value = "", onClick = {
                model.updateDueDate(item.id, null)
                open = false
            })
        }
    }
}

@Composable
private fun YearlyDate(item: TodoItem, model: TodoViewModel) {
    val today = LocalDate.now()
    val month = item.month ?: today.monthValue
    val day = item.day ?: today.dayOfMonth
    var open by remember(item.id) { mutableStateOf(false) }
    var shown by remember(item.id) { mutableStateOf(YearMonth.of(today.year, month)) }
    val length = if (shown.monthValue == 2) 29 else shown.lengthOfMonth()
    SettingCard {
        SettingRow(
            label = "每年",
            value = "${month}月${day}日",
            onClick = { open = !open },
        )
        if (open) {
            Hairline()
            MonthCalendar(
                month = shown,
                length = length,
                selectedMonth = month,
                selectedDay = day,
                onMonth = { shown = it },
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
    Spacer(Modifier.height(4.dp))
    SettingCard {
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
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (active) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant,
                        )
                        .clickable {
                            val next = if (active) mask and bit.inv() else mask or bit
                            model.updateWeekdays(item.id, next)
                        }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 15.sp,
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
}

@Composable
private fun TimeAndCategory(item: TodoItem, model: TodoViewModel) {
    val context = LocalContext.current
    var pickingApp by remember(item.id) { mutableStateOf(false) }
    val appLabel = remember(item.appPackage) {
        val packageName = item.appPackage ?: return@remember "无"
        runCatching {
            val manager = context.packageManager
            manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault("未安装")
    }
    Spacer(Modifier.height(12.dp))
    SettingCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("时间", color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, modifier = Modifier.weight(1f))
            if (item.minutes != null) {
                Text(
                    text = "清除",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { model.updateMinutes(item.id, null) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
            Text(
                text = item.minutes?.let(::clockLabel) ?: "无",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 17.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showTimePicker(context, item.minutes) { model.updateMinutes(item.id, it) } }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
        if (item.minutes != null) {
            Hairline()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "小组件",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 17.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = widgetLeadLabel(item.widgetLeadMinutes),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 17.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            showLeadPicker(context, item.widgetLeadMinutes) { model.updateWidgetLead(item.id, it) }
                        }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
        Hairline()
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
        Hairline()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("应用", color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, modifier = Modifier.weight(1f))
            if (item.appPackage != null) {
                Text(
                    text = "清除",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 15.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { model.updateApp(item.id, null) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
            Text(
                text = appLabel,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 17.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { pickingApp = true }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
    }
    if (pickingApp) {
        AppPicker(
            onPick = {
                model.updateApp(item.id, it)
                pickingApp = false
            },
            onDismiss = { pickingApp = false },
        )
    }
}

@Composable
private fun AppPicker(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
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
    }
    val shown = apps.filter { query.isBlank() || it.first.contains(query, ignoreCase = true) }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(480.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(16.dp),
        ) {
            Text("选择应用", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface)
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) {
                            Text("搜索", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 17.sp)
                        }
                        inner()
                    }
                },
            )
            LazyColumn(Modifier.fillMaxWidth()) {
                items(shown, key = { it.second }) { (label, packageName) ->
                    Text(
                        text = label,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 17.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(packageName) }
                            .padding(vertical = 12.dp),
                    )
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
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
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

private fun showLeadPicker(context: android.content.Context, current: Int?, onPick: (Int) -> Unit) {
    val hours = ((current ?: 60) / 60).coerceIn(0, 12)
    val picker = NumberPicker(context).apply {
        minValue = 0
        maxValue = 12
        displayedValues = Array(13) { index -> if (index == 0) "到点" else "$index 小时" }
        value = hours
        wrapSelectorWheel = false
    }
    val pad = (16 * context.resources.displayMetrics.density).toInt()
    picker.setPadding(pad, pad, pad, 0)
    AlertDialog.Builder(context)
        .setTitle("小组件提前显示")
        .setView(picker)
        .setPositiveButton("确定") { _, _ -> onPick(picker.value * 60) }
        .setNegativeButton("取消", null)
        .show()
}

private fun showTimePicker(context: android.content.Context, current: Int?, onPick: (Int) -> Unit) {
    val initial = current ?: 8 * 60
    val hour = NumberPicker(context).apply {
        minValue = 0
        maxValue = 23
        value = initial / 60
        wrapSelectorWheel = true
    }
    val minute = NumberPicker(context).apply {
        minValue = 0
        maxValue = 3
        displayedValues = arrayOf("00", "15", "30", "45")
        value = ((initial % 60) / 15).coerceIn(0, 3)
        wrapSelectorWheel = true
    }
    val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        val pad = (16 * context.resources.displayMetrics.density).toInt()
        setPadding(pad, pad, pad, 0)
        addView(hour, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(minute, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    }
    AlertDialog.Builder(context)
        .setTitle("时间")
        .setView(row)
        .setPositiveButton("确定") { _, _ -> onPick(hour.value * 60 + minute.value * 15) }
        .setNegativeButton("取消", null)
        .show()
}

@Composable
private fun SettingCard(content: @Composable () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface),
    ) {
        content()
    }
}

@Composable
private fun SettingRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, modifier = Modifier.weight(1f))
        if (value.isNotEmpty()) {
            Text(value, color = MaterialTheme.colorScheme.primary, fontSize = 17.sp)
        }
    }
}

@Composable
private fun NotesField(item: TodoItem, onChange: (String) -> Unit) {
    var notes by remember(item.id) { mutableStateOf(item.notes) }
    BasicTextField(
        value = notes,
        onValueChange = {
            notes = it
            onChange(it)
        },
        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        decorationBox = { inner ->
            Box {
                if (notes.isEmpty()) {
                    Text("备注", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 17.sp)
                }
                inner()
            }
        },
    )
}

@Composable
private fun ImageRow(item: TodoItem, onRemove: (String) -> Unit, onAdd: (List<android.net.Uri>) -> Unit) {
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia(9)) { uris ->
        if (uris.isNotEmpty()) onAdd(uris)
    }
    if (item.imagePaths.isNotEmpty()) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            item.imagePaths.forEach { path ->
                TodoImage(path = path, onRemove = { onRemove(path) })
            }
        }
    }
    if (item.imagePaths.size < 9) {
        Text(
            text = "添加图片",
            color = MaterialTheme.colorScheme.primary,
            fontSize = 17.sp,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .clickable {
                    picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                },
        )
    }
}

@Composable
private fun TodoImage(path: String, onRemove: () -> Unit) {
    var bitmap by remember(path) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(path) {
        bitmap = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(path)?.asImageBitmap()
        }
    }
    Box(Modifier.padding(end = 8.dp)) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = "待办图片",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(8.dp)),
            )
        } else {
            Box(
                Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
        Text(
            text = "×",
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 16.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(2.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                .clickable(onClick = onRemove)
                .padding(horizontal = 5.dp),
        )
    }
}
