package app.todo.ui

import app.todo.data.TodoItem
import app.todo.model.Repeat
import app.todo.model.availableMovesFor
import java.time.LocalDate
import java.time.LocalTime

fun onceActions(
    item: TodoItem,
    model: TodoViewModel,
    today: LocalDate = LocalDate.now(),
    now: LocalTime = LocalTime.now(),
): List<RowAction> {
    if (item.repeat != Repeat.ONCE) return emptyList()
    return availableMovesFor(now, today, item.dueDate, item.minutes).map { move ->
        RowAction(move.label) { model.moveOnce(item.id, move) }
    }
}
