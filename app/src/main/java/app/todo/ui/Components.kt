@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.todo.data.TodoItem
import app.todo.model.Repeat
import app.todo.model.listSubtitle
import app.todo.model.overdueLabel
import java.time.LocalDate
import kotlin.math.roundToInt
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape

@Composable
fun CheckCircle(done: Boolean, onToggle: () -> Unit, play: Boolean = false) {
    val fill = MaterialTheme.colorScheme.onSurface
    val mark = MaterialTheme.colorScheme.background
    val stroke = MaterialTheme.colorScheme.outline
    val progress = remember { Animatable(if (done && !play) 1f else 0f) }
    LaunchedEffect(done) {
        progress.animateTo(if (done) 1f else 0f, tween(durationMillis = if (done) 360 else 180))
    }
    val amount = progress.value
    val circle = (amount / 0.45f).coerceIn(0f, 1f)
    val tick = ((amount - 0.35f) / 0.65f).coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .size(44.dp)
            .toggleable(
                value = done,
                role = Role.Checkbox,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = { onToggle() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            if (circle < 1f) {
                drawCircle(color = stroke, style = Stroke(width = 1.5.dp.toPx()), alpha = 1f - circle * 0.35f)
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
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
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
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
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

class RowAction(val label: String, val onClick: () -> Unit)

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
    val hasAccessory = item.timeLabel != null || !item.appPackage.isNullOrBlank() || item.imagePaths.isNotEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clickable(onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckCircle(done = done, onToggle = onToggle, play = animateCheck)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 10.dp, bottom = 10.dp, end = if (hasAccessory) 0.dp else 16.dp),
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
        if (hasAccessory) {
            Box(Modifier.padding(end = 12.dp))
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
    val button = if (actions.isEmpty()) 80.dp else 56.dp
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
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier.matchParentSize(),
            horizontalArrangement = Arrangement.End,
        ) {
            actions.forEach { action ->
                SwipeAction(action.label, Color(0xFF636366), button, action.onClick)
            }
            SwipeAction("删除", MaterialTheme.colorScheme.error, button, onDelete)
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
private fun SwipeAction(text: String, color: Color, width: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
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
            fontSize = if (width < 70.dp) 14.sp else 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
fun ClearRow(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = MaterialTheme.colorScheme.error,
        fontSize = 15.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    )
}

@Composable
fun Hairline() {
    Box(
        Modifier
            .padding(start = 52.dp)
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
            .height(44.dp)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 16.dp),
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
