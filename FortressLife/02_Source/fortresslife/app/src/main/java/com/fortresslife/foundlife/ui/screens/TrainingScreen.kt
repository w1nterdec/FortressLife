package com.fortresslife.foundlife.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.model.ExerciseSet
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.TrainingRecord
import com.fortresslife.foundlife.data.model.TrainingSession
import com.fortresslife.foundlife.ui.components.FortressCard
import com.fortresslife.foundlife.ui.components.QuoteBlock
import com.fortresslife.foundlife.ui.components.TopBar
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.LocalFortressColors
import java.time.LocalDate

@Composable
fun TrainingScreen(
    save: GameSave,
    bundle: ContentBundle,
    records: List<TrainingRecord>,
    onBack: () -> Unit,
    onSubmit: (TrainingSession, List<ExerciseSet>, Boolean, String?, Int?, Int?, String?) -> Unit,
) {
    var session by remember { mutableStateOf(TrainingSession.A) }
    val done = remember { mutableStateMapOf<String, Boolean>() }
    val loads = remember { mutableStateMapOf<String, String>() }
    var sharpPain by remember { mutableStateOf(false) }
    var painLocation by remember { mutableStateOf("") }
    var painScale by remember { mutableStateOf(4f) }
    var duration by remember { mutableStateOf("40") }
    var note by remember { mutableStateOf("") }

    val plan = bundle.exercises.filter { it.session == session }

    Column(Modifier.fillMaxSize().background(LocalFortressColors.current.canvas)) {
        TopBar(title = "肌力库房 · 训练副本", subtitle = "A / B 全身课表", onBack = onBack)

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(TrainingSession.A, TrainingSession.B).forEach { s ->
                        Button(
                            onClick = { session = s },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (session == s) LocalFortressColors.current.accent else LocalFortressColors.current.sunken,
                                contentColor = if (session == s) LocalFortressColors.current.surface else LocalFortressColors.current.inkSoft,
                            ),
                        ) { Text(if (s == TrainingSession.A) "A 组" else "B 组") }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "本周安排：周一/周四 A · 周二/周五 B",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalFortressColors.current.inkSoft,
                    )
                }
            }

            item {
                QuoteBlock("重量不重要，动作标准重要。任何关节锐痛都请立刻停止，并在下方如实记录。")
            }

            items(plan.size) { index ->
                val ex = plan[index]
                FortressCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = done[ex.id] == true,
                            onCheckedChange = { done[ex.id] = it },
                            colors = CheckboxDefaults.colors(checkedColor = LocalFortressColors.current.accent),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(ex.name, style = MaterialTheme.typography.bodyLarge, color = LocalFortressColors.current.ink, fontWeight = FontWeight.Medium)
                            Text(ex.hint, style = MaterialTheme.typography.bodySmall, color = LocalFortressColors.current.inkSoft)
                            Text(
                                "${ex.sets} 组 × ${ex.reps} 次",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalFortressColors.current.accent,
                            )
                        }
                        OutlinedTextField(
                            value = loads[ex.id] ?: "",
                            onValueChange = { loads[ex.id] = it.filter { c -> c.isDigit() || c == '.' }.take(5) },
                            label = { Text("kg") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.width(86.dp),
                            singleLine = true,
                        )
                    }
                }
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("关节锐痛", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
                            Text(
                                "刺痛、肿胀、卡住、打软腿 —— 不是「练到位」",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalFortressColors.current.inkSoft,
                            )
                        }
                        Switch(
                            checked = sharpPain,
                            onCheckedChange = { sharpPain = it },
                            colors = androidx.compose.material3.SwitchDefaults.colors(
                                checkedTrackColor = LocalFortressColors.current.red,
                            ),
                        )
                    }
                    if (sharpPain) {
                        Spacer(Modifier.height(DesignTokens.Space.Sm))
                        OutlinedTextField(
                            value = painLocation,
                            onValueChange = { painLocation = it.take(20) },
                            label = { Text("部位（如：右膝内侧）") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                        Spacer(Modifier.height(DesignTokens.Space.Sm))
                        Text("疼痛程度：${painScale.toInt()}/10", style = MaterialTheme.typography.bodySmall, color = LocalFortressColors.current.inkSoft)
                        Slider(
                            value = painScale,
                            onValueChange = { painScale = it },
                            valueRange = 1f..10f,
                            steps = 8,
                        )
                        Text(
                            "记录后肌力库房侵蚀会快速上升，可能直接触发红灯。这不是惩罚，是提醒你去处理。",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalFortressColors.current.red,
                        )
                    }
                }
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = duration,
                            onValueChange = { duration = it.filter { c -> c.isDigit() }.take(3) },
                            label = { Text("时长 分钟") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(120.dp),
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it.take(120) },
                            label = { Text("备注") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                    }
                }
            }

            item {
                Text("最近记录", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
            }
            items(records.take(6).size) { index ->
                val rec = records[index]
                FortressCard(Modifier.fillMaxWidth()) {
                    Row {
                        Text(
                            rec.date + " · " + if (rec.session == TrainingSession.A) "A 组" else if (rec.session == TrainingSession.B) "B 组" else "自定义",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalFortressColors.current.ink,
                            modifier = Modifier.weight(1f),
                        )
                        if (rec.sharpPain) {
                            Text("锐痛 ${rec.painScale ?: "-"}/10", style = MaterialTheme.typography.bodySmall, color = LocalFortressColors.current.red)
                        }
                    }
                    Text(
                        if (rec.exercises.isEmpty()) "未记录动作"
                        else rec.exercises.joinToString("、") { ex ->
                            bundle.exercises.firstOrNull { it.id == ex.exerciseId }?.name ?: ex.exerciseId
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalFortressColors.current.inkSoft,
                    )
                }
            }
            item { Spacer(Modifier.height(70.dp)) }
        }

        Column(Modifier.padding(DesignTokens.Space.Lg)) {
            Button(
                onClick = {
                    val sets = plan.filter { done[it.id] == true }.map { ex ->
                        ExerciseSet(
                            exerciseId = ex.name,
                            sets = ex.sets,
                            reps = ex.reps,
                            loadKg = loads[ex.id]?.toFloatOrNull(),
                            sharpPain = sharpPain,
                        )
                    }
                    onSubmit(
                        session,
                        sets,
                        sharpPain,
                        painLocation.ifBlank { null },
                        if (sharpPain) painScale.toInt() else null,
                        duration.toIntOrNull(),
                        note.ifBlank { null },
                    )
                    done.clear()
                    loads.clear()
                    note = ""
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = LocalFortressColors.current.accent),
            ) { Text("保存训练记录", fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
fun LevelsScreen(
    save: GameSave,
    bundle: ContentBundle,
    onBack: () -> Unit,
    onOpenLevel: (Int) -> Unit,
) {
    val foundation = save.levels.era.name == "FOUNDATION"
    Column(Modifier.fillMaxSize().background(LocalFortressColors.current.canvas)) {
        TopBar(
            title = if (foundation) "筑基时代" else "维稳时代",
            subtitle = if (foundation) "12 周 · 6 关 · 每关 2 周真实时间" else "季度评估替代周关卡",
            onBack = onBack,
        )
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                QuoteBlock(
                    if (foundation) "关卡跟随设备日历自动推进，不能快进。两周内基础防守达成率 ≥80% 即通关，进阶演练完全可选。"
                    else "没有关卡了。每 90 天做一次季度评估，看趋势，不看单日。"
                )
            }
            items(save.levels.levels.size) { index ->
                val level = save.levels.levels[index]
                val def = bundle.level(level.levelId)
                FortressCard(
                    Modifier.fillMaxWidth(),
                    onClick = if (level.status == com.fortresslife.foundlife.data.model.LevelStatus.LOCKED) null else {
                        { onOpenLevel(level.levelId) }
                    },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                def?.name ?: "第 ${level.levelId} 关",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (level.status == com.fortresslife.foundlife.data.model.LevelStatus.LOCKED) LocalFortressColors.current.inkSoft else LocalFortressColors.current.ink,
                            )
                            Text(
                                def?.subtitle ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalFortressColors.current.inkSoft,
                            )
                        }
                        Text(
                            when (level.status) {
                                com.fortresslife.foundlife.data.model.LevelStatus.LOCKED -> "未解锁"
                                com.fortresslife.foundlife.data.model.LevelStatus.ACTIVE -> "进行中"
                                com.fortresslife.foundlife.data.model.LevelStatus.GRACE -> "补时中"
                                com.fortresslife.foundlife.data.model.LevelStatus.PASSED -> "已通关"
                                com.fortresslife.foundlife.data.model.LevelStatus.FAILED_RETRYABLE -> "可重试"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (level.status == com.fortresslife.foundlife.data.model.LevelStatus.PASSED) LocalFortressColors.current.green else LocalFortressColors.current.inkSoft,
                        )
                    }
                    if (level.status != com.fortresslife.foundlife.data.model.LevelStatus.LOCKED) {
                        Spacer(Modifier.height(DesignTokens.Space.Sm))
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { level.attainment },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(DesignTokens.Radius.PillPercent)),
                            color = LocalFortressColors.current.accent,
                            trackColor = LocalFortressColors.current.sunken,
                        )
                        Spacer(Modifier.height(DesignTokens.Space.Xs))
                        Text(
                            "${(level.attainment * 100).toInt()}% · ${level.startDate} → ${level.endDate}",
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalFortressColors.current.inkSoft,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LevelDetailScreen(
    save: GameSave,
    bundle: ContentBundle,
    levelId: Int,
    onBack: () -> Unit,
) {
    val level = save.levels.levels.firstOrNull { it.levelId == levelId }
    val def = bundle.level(levelId)
    if (level == null || def == null) {
        Column(Modifier.fillMaxSize().background(LocalFortressColors.current.canvas)) {
            TopBar(title = "关卡", onBack = onBack)
        }
        return
    }
    Column(Modifier.fillMaxSize().background(LocalFortressColors.current.canvas)) {
        TopBar(title = def.name, subtitle = def.subtitle, onBack = onBack)
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Text(def.narrative, style = MaterialTheme.typography.bodyLarge, color = LocalFortressColors.current.ink)
                }
            }
            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Text("通关条件", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
                    Spacer(Modifier.height(6.dp))
                    Text("两周周期内，基础防守任务达成率 ≥ 80%。", style = MaterialTheme.typography.bodyMedium, color = LocalFortressColors.current.ink)
                    Text("进阶演练不计入达成率，也不影响通关。", style = MaterialTheme.typography.bodySmall, color = LocalFortressColors.current.inkSoft)
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { level.attainment },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(DesignTokens.Radius.PillPercent)),
                        color = LocalFortressColors.current.accent,
                        trackColor = LocalFortressColors.current.sunken,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "当前 ${(level.attainment * 100).toInt()}% · ${level.startDate} → ${level.endDate}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalFortressColors.current.inkSoft,
                    )
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    Text(
                        "周期内已记录 ${level.cycles.count { it.done > 0 }} 天。应急日按 2 项计，正常日按 6 项计。",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalFortressColors.current.inkSoft,
                    )
                }
            }
            if (level.status == com.fortresslife.foundlife.data.model.LevelStatus.PASSED) {
                item {
                    FortressCard(Modifier.fillMaxWidth()) {
                        Text("通关叙事", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.greenInk)
                        Spacer(Modifier.height(DesignTokens.Space.Sm))
                        Text(def.passNarrative, style = MaterialTheme.typography.bodyLarge, color = LocalFortressColors.current.ink)
                    }
                }
            }
            item {
                Text(
                    "周期由设备日历决定，不能手动快进。改系统时间不会让关卡推进。",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalFortressColors.current.inkSoft,
                )
            }
        }
    }
}
