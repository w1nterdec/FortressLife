package com.fortresslife.foundlife.ui.components.forest

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressType
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

/**
 * 石头账本（Q4）。
 *
 * **数据源结论（实读 `StoneLedger.kt` / `GameModels.kt`）**：本地有逐条「任务完成」留痕
 * （`dailyRecords[].items[]` 的 `taskId / tier / zone / doneAt / erosionDelta / done / backfilled`）
 * 与当日真实聚合 `stonesEarned`，但**没有**逐条 ±石头金额流水
 * （`stoneGrants` 只有幂等 opId，无金额、无时间；`StoneLedger.grant()` 不产生流水）。
 *
 * 因此只做「钱包摘要 + 按逻辑日聚合的真实留痕 + 陈述句空态」，
 * 明细**不标单条石头金额**，不反推、不编造、不读系统时钟、不显示浏览器本地时刻。
 */
@Composable
fun StoneLedgerSection(
    save: GameSave,
    bundle: ContentBundle?,
    modifier: Modifier = Modifier,
    maxDays: Int = 30,
) {
    val c = LocalFortressColors.current
    val rows = dailyRows(save, bundle, maxDays)
    val hasAnyRecord = rows.any { it.items.isNotEmpty() }
    val shape = RoundedCornerShape(DesignTokens.Radius.Panel)

    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.Space.Screen)
            .clip(shape)
            .background(c.surface)
            .border(DesignTokens.Layout.Divider, c.line, shape)
            .padding(DesignTokens.Space.Lg),
    ) {
        Text("石头账本", style = FortressType.TitleM, color = c.ink)
        Spacer(Modifier.height(DesignTokens.Space.Xs))
        Text(
            "按服务器逻辑日期记录，每天 04:00 结算",
            style = FortressType.Micro,
            color = c.muted,
        )
        Spacer(Modifier.height(DesignTokens.Space.Md))

        // ---- 摘要：三项全部来自 save.wallet 的真实聚合值 ----
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DesignTokens.Space.Sm)) {
            LedgerMetric("当前基石", save.wallet.stones.toString(), Modifier.weight(1f))
            LedgerMetric("累计获得", save.wallet.lifetimeEarned.toString(), Modifier.weight(1f))
            LedgerMetric("已使用", save.wallet.spent.toString(), Modifier.weight(1f))
        }

        Spacer(Modifier.height(DesignTokens.Space.Lg))

        if (!hasAnyRecord) {
            Text(
                "还没有记录。完成第一个任务后，这里会出现你的第一行。",
                style = FortressType.BodyM,
                color = c.inkSoft,
            )
        } else {
            rows.filter { it.items.isNotEmpty() || it.stonesEarned != 0 }.forEach { row ->
                LedgerDayRow(row)
            }
            Text(
                "只显示最近 ${rows.size} 个逻辑日的记录。",
                style = FortressType.Micro,
                color = c.muted,
                modifier = Modifier.padding(top = DesignTokens.Space.Sm),
            )
        }
    }
}

/** 摘要项：数字用带 tnum 的等宽字级，对齐 Web 的 `tabular-nums`。 */
@Composable
private fun LedgerMetric(label: String, value: String, modifier: Modifier = Modifier) {
    val c = LocalFortressColors.current
    Column(
        modifier
            .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
            .background(c.sunken)
            .padding(DesignTokens.Space.Sm),
    ) {
        Text(label, style = FortressType.Micro, color = c.inkSoft)
        Text(value, style = FortressType.MetricM, color = c.ink)
    }
}

/** 单个逻辑日的聚合行：日期 + 当日真实聚合基石 + 逐条任务完成留痕。 */
@Composable
private fun LedgerDayRow(row: LedgerRow) {
    val c = LocalFortressColors.current
    Column(Modifier.fillMaxWidth().padding(vertical = DesignTokens.Space.Sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(row.logicalDate, style = FortressType.LabelS, color = c.ink)
            Spacer(Modifier.weight(1f))
            Text(
                if (row.stonesEarned > 0) "+${row.stonesEarned}" else "—",
                style = FortressType.MetricS,
                color = if (row.stonesEarned > 0) c.greenDeep else c.muted,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(DesignTokens.Space.Xs))
        row.items.forEach { item ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(c.green),
                )
                Spacer(Modifier.width(DesignTokens.Space.Sm))
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = FortressType.BodyM, color = c.ink)
                    Text(
                        "${item.zoneCn} · 侵蚀 ${item.erosionDelta}" +
                            if (item.backfilled) " · 补记" else "",
                        style = FortressType.Micro,
                        color = c.inkSoft,
                    )
                }
            }
        }
    }
}

/**
 * 把存档里的逻辑日聚合成只读视图模型。
 *
 * 只用 `dailyRecords[].logicalDate`（ISO 字符串，字典序即时间序）与 `stonesEarned`，
 * **不调用任何系统时钟**；任务名优先取内容包中文名，取不到时回退显示 taskId。
 * 明细不标单条石头金额——存档里没有这个字段。
 */
private fun dailyRows(
    save: GameSave,
    bundle: ContentBundle?,
    maxDays: Int,
): List<LedgerRow> = save.dailyRecords
    .sortedByDescending { it.logicalDate }
    .take(maxDays.coerceAtLeast(1))
    .map { record ->
        LedgerRow(
            logicalDate = record.logicalDate,
            stonesEarned = record.stonesEarned,
            items = record.items
                .filter { it.done }
                .map { item ->
                    LedgerItem(
                        title = bundle?.task(item.taskId)?.title ?: item.taskId,
                        zoneCn = item.zone.cn,
                        erosionDelta = item.erosionDelta,
                        backfilled = item.backfilled,
                    )
                },
        )
    }
