package com.fortresslife.foundlife.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.core.content.ContextCompat
import com.fortresslife.foundlife.FortressApp
import com.fortresslife.foundlife.MainActivity
import com.fortresslife.foundlife.R
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.LogicalDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 桌面小组件（Glance）。
 *
 * 范围（v3.0 Phase B 第一步）：
 * - 展示今日基础防守进度与前 3 项基础任务；
 * - 点击任意位置打开 App 的今日页；
 * - **不做跨进程写入**：一键完成留到有单一写入队列之后再上，
 *   避免小组件与前台同时改存档。
 *
 * 数据只来自本机 `SaveStore`，没有网络调用。
 */
class FortressWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = withContext(Dispatchers.IO) { loadSnapshot(context) }
        provideContent { WidgetContent(snapshot) }
    }

    private fun loadSnapshot(context: Context): WidgetSnapshot {
        val app = context.applicationContext as? FortressApp
            ?: return WidgetSnapshot()
        val container = app.container
        val save = runCatching { container.store.load().save }.getOrNull()
            ?: return WidgetSnapshot()
        val now = container.clock.refresh(save.clock).effectiveNowMillis
        val today = LogicalDay.of(now, save.settings.logicalDayCutHour)
        val record = save.dailyRecords.firstOrNull { it.logicalDate == today.toString() }
        val required = record?.baselineRequired
            ?: if (save.emergency.isOn(today)) Balance.BASELINE_REQUIRED_EMERGENCY
            else Balance.BASELINE_REQUIRED_NORMAL
        val done = record?.baselineDone ?: 0
        val doneIds = record?.items?.filter { it.done }?.map { it.taskId }?.toSet().orEmpty()

        val tasks = container.content.bundle.tasks
            .filter { it.tier == com.fortresslife.foundlife.data.model.TaskTier.BASELINE && !it.archived }
            .let { list ->
                // 优先展示还没做的，全部做完时展示前三项已完成
                val pending = list.filter { it.id !in doneIds }
                (pending + list.filter { it.id in doneIds }).take(3)
            }

        return WidgetSnapshot(
            hasSave = true,
            done = done,
            required = required,
            tasks = tasks.map { it.title to (it.id in doneIds) },
        )
    }
}

class FortressWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FortressWidget()
}

data class WidgetSnapshot(
    val hasSave: Boolean = false,
    val done: Int = 0,
    val required: Int = 0,
    val tasks: List<Pair<String, Boolean>> = emptyList(),
)

@Composable
private fun WidgetContent(snapshot: WidgetSnapshot) {
    if (!snapshot.hasSave) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(resourceColor(R.color.widget_background))
                .padding(12.dp),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            Text(
                contextText(R.string.widget_label),
                style = TextStyle(
                    color = resourceColor(R.color.widget_ink),
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(GlanceModifier.height(4.dp))
            Text(
                contextText(R.string.widget_empty),
                style = TextStyle(color = resourceColor(R.color.widget_ink_soft)),
            )
        }
        return
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(resourceColor(R.color.widget_background))
            .cornerRadius(16.dp)
            .padding(12.dp)
            .clickable(actionStartActivity(android.content.Intent(LocalContext.current, MainActivity::class.java))),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            Text(
                contextText(R.string.widget_label),
                modifier = GlanceModifier.defaultWeight(),
                style = TextStyle(
                    color = resourceColor(R.color.widget_ink_soft),
                    fontWeight = FontWeight.Medium,
                ),
            )
            Text(
                "${snapshot.done} / ${snapshot.required}",
                style = TextStyle(
                    color = resourceColor(R.color.widget_ink),
                    fontWeight = FontWeight.Bold,
                ),
            )
        }

        Spacer(GlanceModifier.height(8.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            repeat(snapshot.required.coerceAtLeast(1)) { index ->
                androidx.glance.layout.Box(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .height(4.dp)
                        .background(
                            resourceColor(
                                if (index < snapshot.done) R.color.widget_accent else R.color.widget_sunken
                            )
                        )
                        .cornerRadius(2.dp),
                ) {}
                if (index < snapshot.required - 1) {
                    Spacer(GlanceModifier.width(3.dp))
                }
            }
        }

        Spacer(GlanceModifier.height(8.dp))
        snapshot.tasks.forEach { (title, done) ->
            Row(
                modifier = GlanceModifier.fillMaxWidth().padding(vertical = 1.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically,
            ) {
                androidx.glance.layout.Box(
                    modifier = GlanceModifier
                        .size(6.dp)
                        .background(
                            resourceColor(
                                if (done) R.color.widget_accent else R.color.widget_sunken
                            )
                        )
                        .cornerRadius(3.dp),
                ) {}
                Spacer(GlanceModifier.width(6.dp))
                Text(
                    title,
                    maxLines = 1,
                    style = TextStyle(
                        color = resourceColor(
                            if (done) R.color.widget_ink_soft else R.color.widget_ink
                        ),
                    ),
                )
            }
        }

        Spacer(GlanceModifier.height(4.dp))
        Text(
            contextText(R.string.widget_open),
            style = TextStyle(
                color = resourceColor(R.color.widget_accent),
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun contextText(id: Int): String =
    androidx.glance.LocalContext.current.getString(id)

/**
 * Glance 的 `ColorProvider(@ColorRes Int)` 重载标了 `@RestrictTo(LIBRARY_GROUP)`，
 * 应用侧不能被 lint 放行；这里先按当前主题解析资源，再走公开的 `ColorProvider(Color)`。
 */
@Composable
private fun resourceColor(id: Int): ColorProvider {
    val context = LocalContext.current
    return ColorProvider(Color(ContextCompat.getColor(context, id)))
}

/** 供 ViewModel 在每次落库后刷新小组件；失败不影响主流程。 */
object WidgetUpdater {
    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )

    fun refresh(context: Context) {
        scope.launch {
            runCatching { FortressWidget().updateAll(context) }
        }
    }
}