package app.todo.widget

import android.content.Context
import app.todo.model.Category

object WidgetPrefs {
    private const val FILE = "widget_filters"

    fun category(context: Context, widgetId: Int): Category? {
        val raw = prefs(context).getString(widgetId.toString(), null) ?: return null
        return Category.entries.firstOrNull { it.name == raw }
    }

    fun save(context: Context, widgetId: Int, category: Category?) {
        val editor = prefs(context).edit()
        if (category == null) editor.remove(widgetId.toString()) else editor.putString(widgetId.toString(), category.name)
        editor.apply()
    }

    fun clear(context: Context, widgetId: Int) {
        prefs(context).edit().remove(widgetId.toString()).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
