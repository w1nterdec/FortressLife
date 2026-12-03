package com.fortresslife.foundlife.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fortresslife.foundlife.R
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.content.EventDef
import com.fortresslife.foundlife.data.content.KnowledgeEntry
import com.fortresslife.foundlife.data.content.KnowledgeTab
import com.fortresslife.foundlife.data.model.FortressZone
import com.fortresslife.foundlife.data.model.PendingEvent
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.ui.art.EventArt
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

/** 就医导航条目：红灯弹窗直接复用知识库内容，不另写一份文案 */
fun medicalEntriesFor(bundle: ContentBundle, zoneId: ZoneId): List<KnowledgeEntry> {
    val specific = when (zoneId) {
        ZoneId.SLEEP -> "medical.when_to_see.sleep"
        ZoneId.STRENGTH -> "medical.when_to_see.strength"
        ZoneId.SURFACE -> "medical.when_to_see.surface"
        ZoneId.MIND -> "medical.when_to_see.mind"
        ZoneId.NUTRITION, ZoneId.POSTURE -> "medical.red_alert_intro"
    }
    return listOfNotNull(
        bundle.knowledgeByAnchor("medical.red_alert.intro"),
        bundle.knowledge.firstOrNull { it.id == specific },
        bundle.knowledgeTab(KnowledgeTab.MEDICAL).firstOrNull { it.id == "medical.when_to_see.strength" && zoneId == ZoneId.POSTURE },
    ).distinctBy { it.id }
}

/**
 * 红灯强制弹窗。
 *
 * 三条不可协商的规则：
 * 1. 不可取消：返回键、点外部、下滑全部无效；
 * 2. 必须滚动到底部才能点确认（避免条件反射式点击）；
 * 3. 确认只解锁操作，**不会**改变侵蚀、不会解除红灯。
 */
@Composable
fun RedAlertDialog(
    zones: List<FortressZone>,
    bundle: ContentBundle,
    onAcknowledge: () -> Unit,
    onOpenGuide: () -> Unit = {},
) {
    if (zones.isEmpty()) return
    var showAllGuide by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val reachedBottom by remember {
        derivedStateOf { scroll.maxValue == 0 || scroll.value >= scroll.maxValue - 8 }
    }

    Dialog(
        onDismissRequest = { },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                // v2.0 P2：edge-to-edge 下红色 header 原本会画到状态栏后面
                .statusBarsPadding()
                .navigationBarsPadding()
                // TalkBack：进入强制弹窗时先播报这是一个不可跳过的就医指引
                .semantics { paneTitle = "红灯就医指引，必须阅读到底才能确认" },
            color = LocalFortressColors.current.canvas,
        ) {
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(LocalFortressColors.current.red)
                        .padding(horizontal = 22.dp, vertical = 18.dp)
                ) {
                    Text(
                        text = if (zones.size == 1) {
                            stringResource(R.string.red_title_one, zones.first().zoneId.cn)
                        } else {
                            stringResource(R.string.red_title_many, zones.size)
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = LocalFortressColors.current.surface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.red_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalFortressColors.current.surface.copy(alpha = 0.86f),
                    )
                }

                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(scroll)
                        .padding(horizontal = 22.dp, vertical = DesignTokens.Space.Lg)
                ) {
                    zones.forEach { zone ->
                        Text(
                            "· ${zone.zoneId.cn}：侵蚀 ${zone.erosion}/100",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalFortressColors.current.red,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.height(DesignTokens.Space.Md))

                    Text(
                        stringResource(R.string.red_three_things),
                        style = MaterialTheme.typography.titleMedium,
                        color = LocalFortressColors.current.ink,
                    )
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    listOf(
                        stringResource(R.string.red_step_1),
                        stringResource(R.string.red_step_2),
                        stringResource(R.string.red_step_3),
                    ).forEach {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = LocalFortressColors.current.ink)
                        Spacer(Modifier.height(DesignTokens.Space.Xs))
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        stringResource(R.string.red_no_clear_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = LocalFortressColors.current.ink,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.red_no_clear_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalFortressColors.current.inkSoft,
                    )

                    Spacer(Modifier.height(18.dp))
                    zones.map { it.zoneId }.distinct().forEach { zoneId ->
                        medicalEntriesFor(bundle, zoneId).forEach { entry ->
                            Text(
                                entry.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = LocalFortressColors.current.ink,
                            )
                            Spacer(Modifier.height(DesignTokens.Space.Xs))
                            Text(
                                entry.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocalFortressColors.current.inkSoft,
                            )
                            Spacer(Modifier.height(14.dp))
                        }
                    }

                    if (showAllGuide) {
                        Spacer(Modifier.height(10.dp))
                        Text("完整就医导航", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
                        Spacer(Modifier.height(DesignTokens.Space.Sm))
                        bundle.knowledgeTab(KnowledgeTab.MEDICAL).forEach { entry ->
                            Text(entry.title, style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
                            Spacer(Modifier.height(DesignTokens.Space.Xs))
                            Text(entry.body, style = MaterialTheme.typography.bodyMedium, color = LocalFortressColors.current.inkSoft)
                            Spacer(Modifier.height(DesignTokens.Space.Md))
                        }
                    }

                    QuoteBlock(
                        stringResource(R.string.red_emergency_note),
                        accent = LocalFortressColors.current.red,
                    )
                    Spacer(Modifier.height(DesignTokens.Space.Xl))
                }

                HorizontalDivider(color = LocalFortressColors.current.line)
                Column(Modifier.padding(horizontal = 18.dp, vertical = DesignTokens.Space.Md)) {
                    if (!reachedBottom) {
                        Text(
                            stringResource(R.string.red_scroll_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalFortressColors.current.inkSoft,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    Button(
                        onClick = onAcknowledge,
                        enabled = reachedBottom,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LocalFortressColors.current.red,
                            contentColor = LocalFortressColors.current.surface,
                        ),
                    ) {
                        Text(stringResource(R.string.red_ack), fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            showAllGuide = true
                            onOpenGuide()
                        },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) {
                        Text(stringResource(if (showAllGuide) R.string.red_guide_expanded else R.string.red_guide))
                    }
                }
            }
        }
    }
}

/** 时间篡改提示：不阻断，只提醒进度不会跟随 */
@Composable
fun TamperDialog(onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
    ) {
        Surface(shape = RoundedCornerShape(DesignTokens.Radius.Lg), color = LocalFortressColors.current.surface) {
            Column(Modifier.padding(20.dp)) {
                Text("⏱ 时间校验提醒", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.time_tamper_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalFortressColors.current.inkSoft,
                )
                Spacer(Modifier.height(DesignTokens.Space.Sm))
                Text(
                    "App 不会被锁定，你仍然可以打卡、记录训练、导出备份。只是关卡与周期计算会沿用历史最早的有效时间。",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalFortressColors.current.inkSoft,
                )
                Spacer(Modifier.height(DesignTokens.Space.Lg))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = LocalFortressColors.current.accent),
                ) { Text(stringResource(R.string.time_tamper_ok)) }
            }
        }
    }
}

/** 抉择事件：阻断式，必须先做出选择 */
@Composable
fun EventDialog(
    pending: PendingEvent,
    def: EventDef,
    onChoose: (String) -> Unit,
    onFinished: () -> Unit,
) {
    // v2.0 P2：已选但未点「继续」时，进程重建后仍能回到结果页
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val chosenOption = def.options.firstOrNull { it.id == chosen }

    Dialog(
        onDismissRequest = { },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f),
            shape = RoundedCornerShape(DesignTokens.Radius.Lg),
            color = LocalFortressColors.current.surface,
        ) {
            Column(Modifier.heightIn(max = 720.dp)) {
                // 固定插图带高度：EventArt 内部是 fillMaxSize 的 Canvas，
                // 若只给 heightIn(min) 会吃到 Column 的全部可用高度，把正文挤成 0。
                Box(Modifier.fillMaxWidth().height(132.dp)) {
                    EventArt(def.illustration, def.zone, Modifier.fillMaxSize())
                }
                HorizontalDivider(color = LocalFortressColors.current.line)
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp)
                ) {
                    Text(def.title, style = MaterialTheme.typography.headlineSmall, color = LocalFortressColors.current.ink)
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    Text(def.description, style = MaterialTheme.typography.bodyLarge, color = LocalFortressColors.current.ink)
                    Spacer(Modifier.height(DesignTokens.Space.Md))
                    QuoteBlock(def.manualHint)

                    Spacer(Modifier.height(14.dp))
                    if (chosenOption == null) {
                        Text(
                            "选一个。没有标准答案，只有不同的代价。",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalFortressColors.current.inkSoft,
                        )
                        Spacer(Modifier.height(DesignTokens.Space.Sm))
                        def.options.forEach { option ->
                            val desc = option.deltas.entries.joinToString("  ") { (z, v) ->
                                val name = ZoneId.entries.firstOrNull { it.name.equals(z, true) }?.cn ?: z
                                "$name ${if (v > 0) "+" else ""}$v"
                            }
                            OutlinedButton(
                                onClick = { chosen = option.id },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .sizeIn(minHeight = 48.dp)
                                    .padding(vertical = DesignTokens.Space.Xs),
                                shape = RoundedCornerShape(DesignTokens.Radius.Sm),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(vertical = DesignTokens.Space.Xs)) {
                                    Text(option.label, style = MaterialTheme.typography.bodyLarge, color = LocalFortressColors.current.ink)
                                    if (desc.isNotEmpty()) {
                                        Text(
                                            "侵蚀：$desc",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LocalFortressColors.current.inkSoft,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            "你选择了：${chosenOption.label}",
                            style = MaterialTheme.typography.titleMedium,
                            color = LocalFortressColors.current.accent,
                        )
                        Spacer(Modifier.height(DesignTokens.Space.Sm))
                        Text(chosenOption.resultText, style = MaterialTheme.typography.bodyLarge, color = LocalFortressColors.current.ink)
                        Spacer(Modifier.height(DesignTokens.Space.Lg))
                        Button(
                            onClick = {
                                onChoose(chosenOption.id)
                                onFinished()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = LocalFortressColors.current.accent),
                        ) { Text("继续") }
                    }
                }
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmText: String = "确认",
    dismissText: String = "取消",
    danger: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(DesignTokens.Radius.Lg), color = LocalFortressColors.current.surface) {
            Column(Modifier.padding(20.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
                Spacer(Modifier.height(10.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium, color = LocalFortressColors.current.inkSoft)
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss) { Text(dismissText) }
                    Spacer(Modifier.width(DesignTokens.Space.Sm))
                    Button(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (danger) LocalFortressColors.current.red else LocalFortressColors.current.accent,
                        ),
                    ) { Text(confirmText) }
                }
            }
        }
    }
}

/** 信息弹窗（里程碑、通关等） */
@Composable
fun InfoDialog(
    title: String,
    body: String,
    actionText: String = "继续",
    onDismiss: () -> Unit,
    accent: Color = Color.Unspecified,
) {
    val resolvedAccent = if (accent == Color.Unspecified) LocalFortressColors.current.accent else accent
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(DesignTokens.Radius.Lg), color = LocalFortressColors.current.surface) {
            Column(Modifier.padding(22.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = resolvedAccent)
                Spacer(Modifier.height(DesignTokens.Space.Md))
                Text(body, style = MaterialTheme.typography.bodyLarge, color = LocalFortressColors.current.ink)
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = resolvedAccent),
                ) { Text(actionText) }
            }
        }
    }
}

fun zoneStateOf(zone: FortressZone): ZoneState = zone.state

@Composable
fun ZoneDot(state: ZoneState, size: Int = 8) {
    Box(
        Modifier
            .size(size.dp)
            .background(state.color(), RoundedCornerShape(DesignTokens.Radius.PillPercent))
    )
}

@Composable
fun SpacerH(height: Int) = Spacer(Modifier.height(height.dp))
