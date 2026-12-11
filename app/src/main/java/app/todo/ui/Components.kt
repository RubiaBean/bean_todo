@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package app.todo.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.todo.data.TodoItem
import app.todo.model.Repeat
import app.todo.model.listSubtitle
import app.todo.model.overdueLabel
import app.todo.remind.NotifyStatus
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun CheckCircle(done: Boolean, onToggle: () -> Unit, play: Boolean = false) {
    val fill = MaterialTheme.colorScheme.primary
    val mark = Color.White
    val stroke = MaterialTheme.colorScheme.outline
    val haptics = LocalHapticFeedback.current
    val progress = remember { Animatable(if (done && !play) 1f else 0f) }
    LaunchedEffect(done) {
        progress.animateTo(if (done) 1f else 0f, tween(durationMillis = if (done) 360 else 180))
    }
    val amount = progress.value
    val circle = (amount / 0.45f).coerceIn(0f, 1f)
    val tick = ((amount - 0.35f) / 0.65f).coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .size(48.dp)
            .toggleable(
                value = done,
                role = Role.Checkbox,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggle()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            if (circle < 1f) {
                drawCircle(color = stroke, style = Stroke(width = 1.6.dp.toPx()), alpha = 1f - circle * 0.35f)
            }
            if (circle > 0f) {
                drawCircle(fill, radius = size.minDimension / 2f * (0.72f + 0.28f * circle), alpha = circle)
            }
            if (tick > 0f) {
                val path = Path().apply {
                    moveTo(size.width * 0.28f, size.height * 0.52f)
                    lineTo(size.width * 0.44f, size.height * 0.68f)
                    lineTo(size.width * 0.74f, size.height * 0.36f)
                }
                val measure = PathMeasure().apply { setPath(path, false) }
                val segment = Path()
                measure.getSegment(0f, measure.length * tick, segment, true)
                drawPath(
                    segment,
                    mark,
                    style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}

@Composable
fun Chevron(expanded: Boolean, color: Color, modifier: Modifier = Modifier) {
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    Canvas(
        modifier
            .size(width = 11.dp, height = 7.dp)
            .graphicsLayer { rotationZ = rotation },
    ) {
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width / 2f, size.height)
            lineTo(size.width, 0f)
        }
        drawPath(path, color, style = stroke)
    }
}

@Composable
fun BackChevron(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 8.dp, height = 14.dp)) {
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(size.width, 0f)
            lineTo(0f, size.height / 2f)
            lineTo(size.width, size.height)
        }
        drawPath(path, color, style = stroke)
    }
}

@Composable
fun ChevronRight(color: Color, modifier: Modifier = Modifier, width: Dp = 7.dp, height: Dp = 12.dp) {
    Canvas(modifier.size(width = width, height = height)) {
        val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width, size.height / 2f)
            lineTo(0f, size.height)
        }
        drawPath(path, color, style = stroke)
    }
}

@Composable
fun SearchGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(16.dp)) {
        val strokeWidth = 1.5.dp.toPx()
        val radius = size.minDimension * 0.34f
        val center = Offset(size.width * 0.42f, size.height * 0.42f)
        drawCircle(color = color, radius = radius, center = center, style = Stroke(width = strokeWidth))
        val offset = radius * 0.72f
        drawLine(
            color = color,
            start = Offset(center.x + offset, center.y + offset),
            end = Offset(size.width * 0.88f, size.height * 0.88f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun ClearGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(16.dp)) {
        val strokeWidth = 1.6.dp.toPx()
        drawCircle(color = color.copy(alpha = 0.22f))
        val inset = size.minDimension * 0.33f
        drawLine(
            color = color,
            start = Offset(inset, inset),
            end = Offset(size.width - inset, size.height - inset),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(size.width - inset, inset),
            end = Offset(inset, size.height - inset),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun ArrowUpGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(14.dp)) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(
            color = color,
            start = Offset(size.width / 2f, size.height * 0.85f),
            end = Offset(size.width / 2f, size.height * 0.15f),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round,
        )
        val head = Path().apply {
            moveTo(size.width * 0.2f, size.height * 0.45f)
            lineTo(size.width / 2f, size.height * 0.15f)
            lineTo(size.width * 0.8f, size.height * 0.45f)
        }
        drawPath(head, color, style = stroke)
    }
}

@Composable
fun NavBar(
    backLabel: String,
    onBack: () -> Unit,
    title: String? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp),
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .heightIn(min = 48.dp)
                .clickable(onClick = onBack)
                .padding(start = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackChevron(color = MaterialTheme.colorScheme.primary)
            Text(
                text = backLabel,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 17.sp,
                modifier = Modifier.padding(start = 5.dp),
            )
        }
        if (title != null) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = trailing,
        )
    }
}

@Composable
fun Segmented(selected: Repeat, onSelect: (Repeat) -> Unit, modifier: Modifier = Modifier) {
    val options = listOf(
        Repeat.ONCE to "单次",
        Repeat.DAILY to "每天",
        Repeat.WEEKLY to "每周",
        Repeat.YEARLY to "每年",
    )
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(2.dp),
    ) {
        options.forEach { (repeat, label) ->
            val active = repeat == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable { onSelect(repeat) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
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

class RowAction(val label: String, val color: Color? = null, val onClick: () -> Unit)

@Composable
fun TodoRow(
    item: TodoItem,
    done: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    overdueDate: String? = null,
    animateCheck: Boolean = false,
) {
    val subtitle = listSubtitle(item.subtitle, item.timeLabel)
    val notes = item.notes.trim().ifBlank { null }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onOpen)
            .padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckCircle(done = done, onToggle = onToggle, play = animateCheck)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 10.dp),
        ) {
            Text(
                text = item.title,
                fontSize = 17.sp,
                color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (notes != null) {
                Text(
                    text = notes,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (subtitle != null) {
                val overdue = overdueDate?.takeIf { subtitle.startsWith(it) }
                if (overdue == null) {
                    Text(
                        text = subtitle,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                } else {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.error)) {
                                append(overdue)
                            }
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                                append(subtitle.removePrefix(overdue))
                            }
                        },
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
        if (item.timeLabel != null) {
            Text(
                text = item.timeLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 15.sp,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        if (!item.appPackage.isNullOrBlank()) {
            AppGlyph(item.appPackage, Modifier.padding(start = 8.dp))
        }
        item.imagePaths.firstOrNull()?.let { path ->
            TodoThumb(path, Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
fun GroupLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
        modifier = modifier.padding(start = 20.dp, bottom = 6.dp),
    )
}

@Composable
fun InsetCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .animateContentSize(),
        content = content,
    )
}

@Composable
fun SettingRow(
    label: String,
    value: String = "",
    showChevron: Boolean = false,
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
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 17.sp,
            modifier = Modifier.weight(1f),
        )
        if (value.isNotEmpty()) {
            Text(
                text = value,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 15.sp,
            )
        }
        if (showChevron) {
            ChevronRight(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

@Composable
fun SwipeRows(
    items: List<TodoItem>,
    done: Boolean,
    revealedId: Long?,
    onReveal: (Long?) -> Unit,
    onToggle: (TodoItem) -> Unit,
    onOpen: (TodoItem) -> Unit,
    onDelete: (TodoItem) -> Unit,
    extraActions: (TodoItem) -> List<RowAction> = { emptyList() },
    animateCheck: (TodoItem) -> Boolean = { false },
    overdueOn: LocalDate? = null,
    leadingDivider: Boolean = false,
) {
    items.forEachIndexed { index, item ->
        key(item.id) {
            if (leadingDivider || index > 0) Hairline()
            SwipeTodoRow(
                item = item,
                done = done,
                open = revealedId == item.id,
                actions = if (done) emptyList() else extraActions(item),
                overdueDate = if (done || overdueOn == null) {
                    null
                } else {
                    overdueLabel(item.repeat, item.dueDate, overdueOn)
                },
                animateCheck = animateCheck(item),
                onOpenSwipe = { onReveal(item.id) },
                onCloseSwipe = { if (revealedId == item.id) onReveal(null) },
                onToggle = { onToggle(item) },
                onOpen = { onOpen(item) },
                onDelete = { onDelete(item) },
            )
        }
    }
}

private enum class SwipeAnchor { Closed, Open }

@Composable
private fun SwipeTodoRow(
    item: TodoItem,
    done: Boolean,
    open: Boolean,
    actions: List<RowAction>,
    overdueDate: String?,
    animateCheck: Boolean,
    onOpenSwipe: () -> Unit,
    onCloseSwipe: () -> Unit,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val density = LocalDensity.current
    val button = if (actions.isEmpty()) 80.dp else 54.dp
    val actionWidth = button * (actions.size + 1)
    val actionWidthPx = with(density) { actionWidth.toPx() }
    val onOpenSwipeState = rememberUpdatedState(onOpenSwipe)
    val onCloseSwipeState = rememberUpdatedState(onCloseSwipe)
    val state = remember(actions.size) {
        AnchoredDraggableState(
            initialValue = SwipeAnchor.Closed,
            positionalThreshold = { distance -> distance * 0.45f },
            velocityThreshold = { with(density) { 125.dp.toPx() } },
            snapAnimationSpec = tween(durationMillis = 220),
            decayAnimationSpec = exponentialDecay(),
            confirmValueChange = { value ->
                if (value == SwipeAnchor.Open) onOpenSwipeState.value() else onCloseSwipeState.value()
                true
            },
        )
    }
    val anchors = remember(actionWidthPx) {
        DraggableAnchors {
            SwipeAnchor.Closed at 0f
            SwipeAnchor.Open at -actionWidthPx
        }
    }
    SideEffect { state.updateAnchors(anchors) }
    LaunchedEffect(open) {
        if (open || state.offset.isNaN() || state.currentValue == SwipeAnchor.Closed) return@LaunchedEffect
        state.animateTo(SwipeAnchor.Closed)
    }
    val swiping = !state.offset.isNaN() && state.offset < -0.5f
    val defaultPalette = listOf(Color(0xFF5856D6), Color(0xFF0066CC), Color(0xFF636366), Color(0xFF48484A))
    Box(Modifier.fillMaxWidth()) {
        if (swiping) {
            Row(
                Modifier.matchParentSize(),
                horizontalArrangement = Arrangement.End,
            ) {
                actions.forEachIndexed { idx, action ->
                    val bg = action.color ?: defaultPalette[idx % defaultPalette.size]
                    SwipeAction(action.label, bg, button) {
                        onCloseSwipe()
                        action.onClick()
                    }
                }
                SwipeAction("删除", MaterialTheme.colorScheme.error, button, onDelete)
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .offset {
                    val raw = state.offset
                    IntOffset(if (raw.isNaN()) 0 else raw.roundToInt(), 0)
                }
                .anchoredDraggable(state, Orientation.Horizontal)
                .background(MaterialTheme.colorScheme.surface),
        ) {
            TodoRow(item, done, onToggle, onOpen, overdueDate, animateCheck)
        }
    }
}

@Composable
private fun SwipeAction(text: String, color: Color, width: Dp, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxHeight()
            .width(width)
            .background(color)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = if (width < 70.dp) 13.sp else 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
fun ClearRow(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.error,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun Hairline(startPadding: Dp = 48.dp) {
    Box(
        Modifier
            .padding(start = startPadding)
            .fillMaxWidth()
            .height(0.5.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

@Composable
fun CompletedHeader(count: Int, expanded: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("已完成", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(count.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
            Chevron(
                expanded = expanded,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    destructive: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Text(message, fontSize = 15.sp)
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = confirmLabel,
                    color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = MaterialTheme.colorScheme.primary, fontSize = 17.sp)
            }
        },
    )
}

@Composable
fun WheelPickerSheet(
    title: String,
    items: List<String>,
    initialIndex: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var selected by remember(title, items) { mutableIntStateOf(initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))) }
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
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            SheetHeader(
                title = title,
                onDismiss = onDismiss,
                onConfirm = { onConfirm(selected) },
            )
            Hairline(startPadding = 0.dp)
            WheelColumn(
                items = items,
                initialIndex = initialIndex,
                onSelect = { selected = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
fun ClockPickerSheet(
    title: String,
    initialMinutes: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val hours = remember { (0..23).map { "%02d 时".format(it) } }
    val minutes = remember { (0..59).map { "%02d 分".format(it) } }
    var hour by remember(initialMinutes) { mutableIntStateOf((initialMinutes / 60).coerceIn(0, 23)) }
    var minute by remember(initialMinutes) { mutableIntStateOf((initialMinutes % 60).coerceIn(0, 59)) }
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
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            SheetHeader(
                title = title,
                onDismiss = onDismiss,
                onConfirm = { onConfirm(hour * 60 + minute) },
            )
            Hairline(startPadding = 0.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                WheelColumn(
                    items = hours,
                    initialIndex = hour,
                    onSelect = { hour = it },
                    modifier = Modifier.weight(1f),
                )
                WheelColumn(
                    items = minutes,
                    initialIndex = minute,
                    onSelect = { minute = it },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SheetHeader(title: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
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
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onConfirm)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "确定",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun WheelColumn(
    items: List<String>,
    initialIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeInitial = initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
    val state = rememberLazyListState(initialFirstVisibleItemIndex = safeInitial)
    val fling = rememberSnapFlingBehavior(lazyListState = state)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var hapticArmed by remember(items) { mutableStateOf(false) }
    var lastHapticIndex by remember(items) { mutableIntStateOf(safeInitial) }
    val centerIndex by remember {
        derivedStateOf {
            val layout = state.layoutInfo
            val visible = layout.visibleItemsInfo
            if (visible.isEmpty()) return@derivedStateOf safeInitial
            val viewportCenter = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
            visible.minByOrNull { abs((it.offset + it.size / 2) - viewportCenter) }?.index ?: safeInitial
        }
    }
    LaunchedEffect(centerIndex) {
        if (centerIndex in items.indices) {
            onSelect(centerIndex)
            if (hapticArmed && centerIndex != lastHapticIndex) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            lastHapticIndex = centerIndex
            hapticArmed = true
        }
    }
    Box(
        modifier = modifier.height(200.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
        )
        LazyColumn(
            state = state,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = 80.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp),
        ) {
            items(items.size) { index ->
                val active = index == centerIndex
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clickable {
                            scope.launch { state.animateScrollToItem(index) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = items[index],
                        fontSize = if (active) 19.sp else 16.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun NotifyPromptDialog(
    status: NotifyStatus,
    onRequestNotification: () -> Unit,
    onOpenExactAlarm: () -> Unit,
    onOpenBackground: () -> Unit,
    onDismissLater: () -> Unit,
    onDone: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = {
            Text("开启准时提醒", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "为了准时收到待办与经期提醒，请按需要开启下面几项：",
                    fontSize = 14.sp,
                )
                if (status.missingNotification) {
                    NotifyActionCard(
                        title = "通知权限",
                        subtitle = "到点时在通知栏和锁屏显示提醒",
                        onClick = onRequestNotification,
                    )
                }
                if (status.missingExactAlarm) {
                    NotifyActionCard(
                        title = "闹钟和提醒权限",
                        subtitle = "让系统按设定时间准时触发提醒",
                        onClick = onOpenExactAlarm,
                    )
                }
                status.backgroundTip?.let { tip ->
                    NotifyActionCard(
                        title = tip.title,
                        subtitle = tip.subtitle,
                        onClick = onOpenBackground,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDone) {
                Text("知道了", color = MaterialTheme.colorScheme.primary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissLater) {
                Text("暂不再提示", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
            }
        },
    )
}

@Composable
private fun NotifyActionCard(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.background)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        Text(
            text = "去开启",
            color = MaterialTheme.colorScheme.primary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
fun UndoBanner(
    message: String,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f))
            .clickable(onClick = onDismiss)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.surface,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 12.dp),
        )
        Box(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onUndo)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "撤销",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
