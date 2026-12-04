package vn.personal.todolist

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider as DayNightColorProvider
import androidx.glance.layout.*
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.flow.first

private val taskId = ActionParameters.Key<Long>("taskId")
private val taskDone = ActionParameters.Key<Boolean>("taskDone")

class TaskWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = TaskWidget()
}

class TaskWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val all = (context.applicationContext as TodoApplication).tasks.all
        val initial = all.first()
        val open = actionStartActivity(Intent(context, MainActivity::class.java))
        val add = actionStartActivity(Intent(context, MainActivity::class.java).setAction(ACTION_ADD))
        val preferences = context.themePreferences()

        provideContent {
            val tasks by all.collectAsState(initial)
            var theme by remember { mutableStateOf(preferences.readTheme()) }
            DisposableEffect(preferences) {
                val listener = SharedPreferences.OnSharedPreferenceChangeListener { updated, key ->
                    if (key == THEME_KEY) theme = updated.readTheme()
                }
                preferences.registerOnSharedPreferenceChangeListener(listener)
                theme = preferences.readTheme()
                onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
            }
            val background = widgetColor(theme, light = Color.White, dark = Color.Black)
            val ink = widgetColor(theme, light = Color.Black, dark = Color.White)
            val muted = widgetColor(theme, light = Color(0xFF626262), dark = Color(0xFFAAAAAA))
            val size = LocalSize.current
            val side = minOf(size.width, size.height)
            val verticalPadding = 8.dp
            val headerHeight = 30.dp
            val minRowHeight = 20.dp
            val footerHeight = 20.dp
            val spaceForTasks = side - verticalPadding * 2 - headerHeight
            val slotsWithoutFooter = (spaceForTasks / minRowHeight).toInt().coerceIn(1, 5)
            val slots = if (tasks.size <= slotsWithoutFooter) slotsWithoutFooter
                else ((spaceForTasks - footerHeight) / minRowHeight).toInt().coerceIn(1, 5)
            val remaining = (tasks.size - slots).coerceAtLeast(0)
            val rowSpace = if (remaining > 0) spaceForTasks - footerHeight else spaceForTasks
            val rowHeight = (rowSpace / slots).coerceIn(minRowHeight, 30.dp)
            Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = GlanceModifier.size(side).background(background).cornerRadius(20.dp)
                        .padding(horizontal = 10.dp, vertical = verticalPadding),
                ) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth().height(headerHeight),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "TODO",
                            style = TextStyle(color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                        Box(
                            modifier = GlanceModifier.defaultWeight().fillMaxHeight().clickable(open, rippleOverride = R.drawable.widget_no_ripple)
                                .semantics { contentDescription = "Open TODO" },
                        ) {}
                        Image(
                            ImageProvider(R.drawable.ic_add),
                            contentDescription = "Add task",
                            modifier = GlanceModifier.size(headerHeight)
                                .clickable(add, rippleOverride = R.drawable.widget_no_ripple)
                                .padding(3.dp),
                            colorFilter = ColorFilter.tint(ink),
                        )
                    }
                    if (tasks.isEmpty()) {
                        Text("No tasks yet", style = TextStyle(color = ink, fontSize = 15.sp))
                    }
                    tasks.take(slots).forEach { task ->
                        Row(
                            modifier = GlanceModifier.fillMaxWidth().height(rowHeight),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val taskInk = if (task.done) muted else ink
                            Image(
                                ImageProvider(if (task.done) R.drawable.ic_widget_checked else R.drawable.ic_widget_check),
                                contentDescription = null,
                                modifier = GlanceModifier.size(18.dp)
                                    .clickable(
                                    actionRunCallback<SetWidgetTaskDone>(
                                        actionParametersOf(taskId to task.id, taskDone to !task.done),
                                    ),
                                    rippleOverride = R.drawable.widget_no_ripple,
                                )
                                .semantics {
                                    val action = if (task.done) "Mark incomplete" else "Complete task"
                                    contentDescription = "$action: ${task.title}"
                                },
                                colorFilter = ColorFilter.tint(ink),
                            )
                            Spacer(GlanceModifier.width(6.dp))
                            Text(
                                task.title,
                                modifier = GlanceModifier.defaultWeight()
                                    .clickable(open, rippleOverride = R.drawable.widget_no_ripple),
                                style = TextStyle(
                                    color = taskInk,
                                    fontSize = 15.sp,
                                    textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                    if (remaining > 0) {
                        Text(
                            "+$remaining more",
                            modifier = GlanceModifier.fillMaxWidth().height(footerHeight),
                            style = TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                            maxLines = 1,
                        )
                    }
                    Box(
                        modifier = GlanceModifier.defaultWeight().fillMaxWidth().clickable(open, rippleOverride = R.drawable.widget_no_ripple)
                            .semantics { contentDescription = "Open TODO" },
                    ) {}
                }
            }
        }
    }
}

private fun widgetColor(theme: AppTheme, light: Color, dark: Color): ColorProvider = when (theme) {
    AppTheme.LIGHT -> ColorProvider(light)
    AppTheme.DARK -> ColorProvider(dark)
    AppTheme.SYSTEM -> DayNightColorProvider(day = light, night = dark)
}

class SetWidgetTaskDone : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[taskId] ?: return
        val done = parameters[taskDone] ?: return
        (context.applicationContext as TodoApplication).tasks.setDone(id, done)
    }
}
