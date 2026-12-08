package app.todo.ui

import app.todo.data.TodoItem
import app.todo.model.Repeat
import app.todo.model.availableMoves
import java.time.LocalTime

fun onceActions(
    item: TodoItem,
    model: TodoViewModel,
    now: LocalTime = LocalTime.now(),
): List<RowAction> {
    if (item.repeat != Repeat.ONCE) return emptyList()
    return availableMoves(now).map { move ->
        RowAction(move.label) { model.moveOnce(item.id, move) }
    }
}
