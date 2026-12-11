package app.todo.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import app.todo.MainActivity
import app.todo.R
import app.todo.TodoApp
import app.todo.compat.RomCompat
import app.todo.compat.RomFamily
import app.todo.model.Category
import app.todo.model.overdueLabel
import app.todo.model.widgetFitRows
import app.todo.model.widgetTitleMaxWidthDp
import kotlin.math.roundToInt

class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        (context.applicationContext as TodoApp).runWidgetWork {
            try {
                val app = context.applicationContext as TodoApp
                if (RomCompat.currentRomFamily() != RomFamily.XIAOMI) {
                    app.store.refreshBlocking()
                    app.rescheduleAlarms()
                    app.remindCycle()
                }
                updateAll(context)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        val pending = goAsync()
        (context.applicationContext as TodoApp).runWidgetWork {
            try {
                updateWidget(context, appWidgetId)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TOGGLE -> {
                val id = intent.getLongExtra(EXTRA_ID, -1L)
                if (id >= 0L) {
                    val pending = goAsync()
                    (context.applicationContext as TodoApp).runWidgetWork {
                        try {
                            (context.applicationContext as TodoApp).store.toggleBlocking(id)
                            updateAll(context)
                        } finally {
                            pending.finish()
                        }
                    }
                }
            }
            ACTION_FILTER -> {
                val widgetId = intent.getIntExtra(EXTRA_WIDGET, -1)
                if (widgetId != -1) {
                    val category = intent.getStringExtra(EXTRA_CATEGORY)?.let { name ->
                        Category.entries.firstOrNull { it.name == name }
                    }
                    val pending = goAsync()
                    (context.applicationContext as TodoApp).runWidgetWork {
                        try {
                            WidgetPrefs.save(context, widgetId, category)
                            updateWidget(context, widgetId)
                        } finally {
                            pending.finish()
                        }
                    }
                }
            }
            Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                val pending = goAsync()
                (context.applicationContext as TodoApp).runWidgetWork {
                    try {
                        val app = context.applicationContext as TodoApp
                        app.store.refreshBlocking()
                        app.remindCycle()
                        DayRollover.schedule(app)
                        updateAll(app)
                    } finally {
                        pending.finish()
                    }
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPrefs.clear(context, it) }
    }

    companion object {
        private const val ACTION_TOGGLE = "app.todo.action.TOGGLE"
        private const val ACTION_FILTER = "app.todo.action.FILTER"
        private const val EXTRA_ID = "id"
        private const val EXTRA_WIDGET = "widget"
        private const val EXTRA_CATEGORY = "category"
        private val rowIds = intArrayOf(
            R.id.row0, R.id.row1, R.id.row2, R.id.row3,
            R.id.row4, R.id.row5, R.id.row6, R.id.row7,
        )
        private val tabIds = intArrayOf(R.id.tab_all, R.id.tab_life, R.id.tab_game, R.id.tab_work, R.id.tab_other)
        private val tabCategories = arrayOf<Category?>(null, Category.LIFE, Category.GAME, Category.WORK, Category.OTHER)
        private val checkIds = intArrayOf(
            R.id.check0, R.id.check1, R.id.check2, R.id.check3,
            R.id.check4, R.id.check5, R.id.check6, R.id.check7,
        )
        private val titleIds = intArrayOf(
            R.id.title0, R.id.title1, R.id.title2, R.id.title3,
            R.id.title4, R.id.title5, R.id.title6, R.id.title7,
        )
        private val timeIds = intArrayOf(
            R.id.time0, R.id.time1, R.id.time2, R.id.time3,
            R.id.time4, R.id.time5, R.id.time6, R.id.time7,
        )

        fun updateWidget(context: Context, widgetId: Int) {
            val manager = AppWidgetManager.getInstance(context)
            manager.updateAppWidget(widgetId, render(context, widgetId))
        }

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, TodayWidget::class.java))
            for (id in ids) updateWidget(context, id)
        }

        private fun render(context: Context, widgetId: Int): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_today)
            try {
                val bundle = (context.applicationContext as TodoApp).store.peekToday()
                var category = WidgetPrefs.category(context, widgetId)
                if (category != null && bundle.widgetOpen.none { it.category == category }) {
                    category = null
                    WidgetPrefs.save(context, widgetId, null)
                }
                val open = bundle.widgetOpen.filter { category == null || it.category == category }
                val hasCategoryTabs = bundle.widgetOpen.any { it.category != null }
                views.setTextViewText(R.id.widget_title, "今天")
                views.setViewVisibility(R.id.widget_tabs, if (hasCategoryTabs) View.VISIBLE else View.GONE)
                val activeColor = context.getColor(R.color.widget_count)
                val idleColor = context.getColor(R.color.widget_secondary)
                tabIds.forEachIndexed { index, viewId ->
                    val tab = tabCategories[index]
                    val shownTab = hasCategoryTabs && (tab == null || bundle.widgetOpen.any { it.category == tab })
                    views.setViewVisibility(viewId, if (shownTab) View.VISIBLE else View.GONE)
                    val active = tab == category
                    views.setTextColor(viewId, if (active) activeColor else idleColor)
                    views.setInt(
                        viewId,
                        "setBackgroundResource",
                        if (active) R.drawable.widget_tab else R.drawable.widget_tab_plain,
                    )
                    views.setOnClickPendingIntent(
                        viewId,
                        PendingIntent.getBroadcast(
                            context,
                            0x10000000 xor (widgetId * 10 + index),
                            Intent(context, TodayWidget::class.java).apply {
                                action = ACTION_FILTER
                                putExtra(EXTRA_WIDGET, widgetId)
                                putExtra(EXTRA_CATEGORY, tab?.name)
                            },
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        ),
                    )
                }
                val openApp = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra(MainActivity.EXTRA_OPEN_TODAY, true)
                    },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val quickAdd = PendingIntent.getActivity(
                    context,
                    1,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra(MainActivity.EXTRA_FOCUS_INPUT, true)
                    },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                views.setOnClickPendingIntent(R.id.widget_root, openApp)
                views.setOnClickPendingIntent(R.id.widget_paimon, openApp)
                views.setOnClickPendingIntent(R.id.widget_add, quickAdd)
                val height = widgetHeightDp(context, widgetId)
                val width = widgetWidthDp(context, widgetId)
                val showMascot = height <= 0 || height >= 130
                views.setViewVisibility(R.id.widget_paimon, if (showMascot) View.VISIBLE else View.GONE)
                val subtitles = open.map { item ->
                    val overdue = overdueLabel(item.repeat, item.dueDate, bundle.date)
                    val text = when {
                        overdue != null && item.timeLabel != null -> "$overdue ${item.timeLabel}"
                        overdue != null -> overdue
                        else -> item.timeLabel
                    }
                    text to (overdue != null)
                }
                val profile = RomCompat.widgetLayoutProfileFor(RomCompat.currentRomFamily())
                val rowHeightDp = 34 + profile.extraRowHeightDp
                val rowHeights = List(open.size) { rowHeightDp }
                val fit = widgetFitRows(
                    height,
                    rowHeights,
                    rowIds.size,
                    hasTabs = hasCategoryTabs,
                    extraHeaderDp = profile.extraHeaderDp,
                )
                val shown = open.take(fit.shown)
                val countText = if (fit.extra > 0 && !fit.showMoreRow) {
                    "${open.size} 项 · 还有 ${fit.extra} 项"
                } else {
                    "${open.size} 项待办"
                }
                views.setTextViewText(R.id.widget_count, countText)
                views.setViewVisibility(R.id.widget_empty, if (open.isEmpty()) View.VISIBLE else View.GONE)
                views.setTextViewText(
                    R.id.widget_empty,
                    if (category == null) "今天没有待办" else "今天没有${category.label}待办",
                )
                val density = context.resources.displayMetrics.density
                val mascotReservePx = (52f * density).roundToInt()
                val moreStartPx = (32f * density).roundToInt()
                val effectiveHeight = if (height > 0) height else 176
                val topDp = (if (hasCategoryTabs) 66 else 40) + profile.extraHeaderDp
                val fontScale = if (profile.honorFontScale) context.resources.configuration.fontScale else 1f
                val isNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
                val checkDrawable = if (profile.explicitNightCheckDrawable && isNight) {
                    R.drawable.ic_circle_dark
                } else {
                    R.drawable.ic_circle
                }
                if (fit.extra > 0 && fit.showMoreRow) {
                    views.setViewVisibility(R.id.widget_more, View.VISIBLE)
                    views.setTextViewText(R.id.widget_more, "还有 ${fit.extra} 项")
                    views.setViewPadding(
                        R.id.widget_more,
                        moreStartPx,
                        0,
                        if (showMascot) mascotReservePx else 0,
                        0,
                    )
                    views.setOnClickPendingIntent(R.id.widget_more, openApp)
                } else {
                    views.setViewVisibility(R.id.widget_more, View.GONE)
                }
                val timeTextColor = context.getColor(R.color.widget_time_text)
                val overdueColor = context.getColor(R.color.widget_overdue)
                var rowBottomDp = topDp
                rowIds.indices.forEach { index ->
                    val item = shown.getOrNull(index)
                    if (item == null) {
                        views.setViewVisibility(rowIds[index], View.GONE)
                    } else {
                        views.setViewVisibility(rowIds[index], View.VISIBLE)
                        views.setTextViewText(titleIds[index], item.title)
                        val (subtitleText, isOverdue) = subtitles[index]
                        if (subtitleText != null) {
                            views.setViewVisibility(timeIds[index], View.VISIBLE)
                            views.setTextViewText(timeIds[index], subtitleText)
                            views.setTextColor(timeIds[index], if (isOverdue) overdueColor else timeTextColor)
                            views.setInt(
                                timeIds[index],
                                "setBackgroundResource",
                                if (isOverdue) R.drawable.widget_time_pill_overdue else R.drawable.widget_time_pill,
                            )
                        } else {
                            views.setViewVisibility(timeIds[index], View.GONE)
                        }
                        rowBottomDp += rowHeights[index]
                        val needsMascotPad = showMascot && rowBottomDp > effectiveHeight - 58
                        views.setViewPadding(rowIds[index], 0, 0, if (needsMascotPad) mascotReservePx else 0, 0)
                        val titleMaxPx = (
                            widgetTitleMaxWidthDp(
                                width,
                                needsMascotPad,
                                subtitleText,
                                extraWidthMarginDp = profile.extraWidthMarginDp,
                                fontScale = fontScale,
                            ) * density
                        ).roundToInt()
                        views.setInt(titleIds[index], "setMaxWidth", titleMaxPx)
                        views.setImageViewResource(checkIds[index], checkDrawable)
                        val openTarget = launchPendingIntent(context, item.appPackage, item.id)
                        views.setOnClickPendingIntent(rowIds[index], openTarget)
                        views.setOnClickPendingIntent(titleIds[index], openTarget)
                        views.setOnClickPendingIntent(timeIds[index], openTarget)
                        views.setOnClickPendingIntent(
                            checkIds[index],
                            PendingIntent.getBroadcast(
                                context,
                                item.id.toInt(),
                                Intent(context, TodayWidget::class.java).apply {
                                    action = ACTION_TOGGLE
                                    putExtra(EXTRA_ID, item.id)
                                },
                                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                            ),
                        )
                    }
                }
            } catch (error: Exception) {
                Log.e("TodayWidget", "render failed", error)
            }
            return views
        }

        private fun launchPendingIntent(context: Context, packageName: String?, id: Long): PendingIntent {
            val launch = packageName?.let { context.packageManager.getLaunchIntentForPackage(it) }
            val intent = if (launch != null) {
                Intent(context, OpenTodoActivity::class.java).apply {
                    putExtra(OpenTodoActivity.EXTRA_ID, id)
                    putExtra(OpenTodoActivity.EXTRA_PACKAGE, packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                }
            } else {
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(MainActivity.EXTRA_OPEN_TODO_ID, id)
                }
            }
            return PendingIntent.getActivity(
                context,
                id.toInt() xor 0x40000000,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }

        private fun widgetWidthDp(context: Context, widgetId: Int): Int {
            val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
            val min = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            val max = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
            val portrait = context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
            return when {
                min > 0 && max > 0 -> if (portrait) min else max
                min > 0 -> min
                else -> max
            }
        }

        private fun widgetHeightDp(context: Context, widgetId: Int): Int {
            val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
            val min = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            val max = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            val portrait = context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT
            return when {
                min > 0 && max > 0 -> if (portrait) max else min
                min > 0 -> min
                else -> max
            }
        }
    }
}
