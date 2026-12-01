package com.fortresslife.foundlife.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.model.MonthlyReport
import com.fortresslife.foundlife.data.model.ReportKind
import com.fortresslife.foundlife.data.model.ReviewAnswers
import com.fortresslife.foundlife.ui.components.FortressCard
import com.fortresslife.foundlife.ui.components.HDivider
import com.fortresslife.foundlife.ui.components.QuoteBlock
import com.fortresslife.foundlife.ui.components.TopBar
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressPalette

@Composable
fun ReviewScreen(
    kind: ReportKind,
    onBack: () -> Unit,
    onSubmit: (ReviewAnswers) -> Unit,
) {
    // v2.0 P2：整份问卷 11 个字段在进程重建后全部保留，不再让用户重填 5 分钟
    var sleepHours by rememberSaveable { mutableFloatStateOf(7f) }
    var onset by rememberSaveable { mutableStateOf(2) }
    var energy by rememberSaveable { mutableStateOf(3) }
    var mood by rememberSaveable { mutableStateOf(3) }
    var strength by rememberSaveable { mutableStateOf(3) }
    var waist by rememberSaveable { mutableStateOf("") }
    var skin by rememberSaveable { mutableStateOf(3) }
    var hair by rememberSaveable { mutableStateOf(3) }
    var caffeine by rememberSaveable { mutableStateOf("1") }
    var alcohol by rememberSaveable { mutableStateOf("0") }
    var note by rememberSaveable { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(FortressPalette.Paper)) {
        TopBar(
            title = if (kind == ReportKind.MONTHLY) "月度堡垒检修" else "季度堡垒评估",
            subtitle = "完全复刻手册自查表 · 大约 5 分钟",
            onBack = onBack,
        )
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                QuoteBlock(
                    "这一步只需要如实填写。没有「好」或「不好」的答案，报告只会给你最多两条建议。",
                )
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Section("睡眠")
                    SliderField("平均睡眠时长", sleepHours, 4f..10f, 12) { sleepHours = it }
                    Text("${sleepHours} 小时", style = MaterialTheme.typography.bodySmall, color = FortressPalette.InkSoft)
                    Spacer(Modifier.height(10.dp))
                    ScoreField("入睡困难程度（1 很容易 - 5 很难）", onset) { onset = it }
                }
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Section("精力与情绪")
                    ScoreField("白天精力（1 极差 - 5 很好）", energy) { energy = it }
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    ScoreField("情绪稳定（1 波动很大 - 5 稳定）", mood) { mood = it }
                }
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Section("身体")
                    ScoreField("力量自评（1 明显下降 - 5 有进步）", strength) { strength = it }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = waist,
                        onValueChange = { waist = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text("腰围 cm（可不填）") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Section("皮肤与头发")
                    ScoreField("皮肤状态（1 很差 - 5 很好）", skin) { skin = it }
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    ScoreField("头发状态（1 掉发明显 - 5 稳定）", hair) { hair = it }
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    Text(
                        "如需对照，可在系统相册里选一张照片，App 只记录图片地址，不复制图片本体。",
                        style = MaterialTheme.typography.bodySmall,
                        color = FortressPalette.InkSoft,
                    )
                }
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Section("摄入")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = caffeine,
                            onValueChange = { caffeine = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("咖啡因 杯/天") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = alcohol,
                            onValueChange = { alcohol = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text("饮酒 次/周") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(300) },
                        label = { Text("还有什么想记的（可不填）") },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                    )
                }
            }

            item {
                Text(
                    "提交后会生成本地报告，最多两条建议。报告不联网、不上传，可导出 PDF。",
                    style = MaterialTheme.typography.bodySmall,
                    color = FortressPalette.InkSoft,
                )
            }
            item { Spacer(Modifier.height(70.dp)) }
        }

        Column(Modifier.padding(DesignTokens.Space.Lg)) {
            Button(
                onClick = {
                    onSubmit(
                        ReviewAnswers(
                            sleepHours = sleepHours,
                            sleepOnsetDifficulty = onset,
                            daytimeEnergy = energy,
                            moodStability = mood,
                            strengthSelfRating = strength,
                            waistCm = waist.toIntOrNull(),
                            skinCondition = skin,
                            hairCondition = hair,
                            caffeineCupsPerDay = caffeine.toIntOrNull(),
                            alcoholTimesPerWeek = alcohol.toIntOrNull(),
                            note = note.ifBlank { null },
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FortressPalette.Accent),
            ) { Text("生成本地检修报告", fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = FortressPalette.Ink)
    Spacer(Modifier.height(DesignTokens.Space.Xs))
    HDivider()
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun SliderField(label: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = FortressPalette.InkSoft)
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = range,
        steps = steps,
        colors = SliderDefaults.colors(
            thumbColor = FortressPalette.Accent,
            activeTrackColor = FortressPalette.Accent,
            inactiveTrackColor = FortressPalette.Line,
            activeTickColor = FortressPalette.Surface,
            inactiveTickColor = FortressPalette.InkSoft.copy(alpha = 0.35f),
        ),
    )
}

@Composable
private fun ScoreField(label: String, value: Int, onChange: (Int) -> Unit) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = FortressPalette.InkSoft)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        (1..5).forEach { i ->
            OutlinedButton(
                onClick = { onChange(i) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(DesignTokens.Radius.Sm),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (value == i) FortressPalette.GreenSoft else androidx.compose.ui.graphics.Color.Transparent,
                ),
                contentPadding = PaddingValues(0.dp),
            ) {
                Text(
                    "$i",
                    color = if (value == i) FortressPalette.Accent else FortressPalette.InkSoft,
                    fontWeight = if (value == i) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
fun ReviewReportScreen(
    report: MonthlyReport,
    bundle: ContentBundle,
    onBack: () -> Unit,
    onAdopt: () -> Unit,
    onExportPdf: (android.net.Uri) -> Unit,
    adopted: Boolean,
) {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> uri?.let(onExportPdf) }

    Column(Modifier.fillMaxSize().background(FortressPalette.Paper)) {
        TopBar(
            title = if (report.kind == ReportKind.MONTHLY) "堡垒检修报告" else "季度评估报告",
            subtitle = "${report.periodStart} → ${report.periodEnd}",
            onBack = onBack,
        )
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (report.redFlagHit) {
                item {
                    QuoteBlock(
                        "本次自查出现了需要就医评估的信号。报告里只有一条生活建议，因为现在更重要的是去医院，而不是再改一个习惯。",
                        accent = FortressPalette.Red,
                    )
                }
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Text("下月优先调整", style = MaterialTheme.typography.titleMedium, color = FortressPalette.Ink)
                    Text(
                        "只给 ${report.suggestions.size} 条。一次改 1-2 个变量，是手册里最难做到的一条。",
                        style = MaterialTheme.typography.bodySmall,
                        color = FortressPalette.InkSoft,
                    )
                    Spacer(Modifier.height(10.dp))
                    report.suggestions.forEachIndexed { index, s ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
                                .background(FortressPalette.SurfaceAlt)
                                .padding(DesignTokens.Space.Md)
                        ) {
                            Text(
                                "${index + 1}. ${s.headline}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = FortressPalette.Ink,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text("做：${s.doThisWeek}", style = MaterialTheme.typography.bodyMedium, color = FortressPalette.Ink)
                            Spacer(Modifier.height(3.dp))
                            Text("这周先不做：${s.skipThisWeek}", style = MaterialTheme.typography.bodyMedium, color = FortressPalette.InkSoft)
                            Spacer(Modifier.height(DesignTokens.Space.Xs))
                            val anchorTitle = bundle.knowledgeByAnchor(s.manualAnchor)?.title
                            Text(
                                if (anchorTitle != null) "依据：$anchorTitle" else "依据：${s.manualAnchor}",
                                style = MaterialTheme.typography.bodySmall,
                                color = FortressPalette.InkSoft,
                            )
                        }
                        Spacer(Modifier.height(DesignTokens.Space.Sm))
                    }
                    Spacer(Modifier.height(DesignTokens.Space.Xs))
                    if (!adopted && report.suggestions.isNotEmpty()) {
                        Button(
                            onClick = onAdopt,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = FortressPalette.Green),
                        ) { Text("这次只采纳第一条") }
                    } else {
                        Text(
                            "已记录：这个月只改这一件事。",
                            style = MaterialTheme.typography.bodySmall,
                            color = FortressPalette.GreenInk,
                        )
                    }
                }
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Text("本次填写", style = MaterialTheme.typography.titleMedium, color = FortressPalette.Ink)
                    Spacer(Modifier.height(6.dp))
                    val a = report.answers
                    ReportRow("睡眠", "${a.sleepHours} 小时")
                    ReportRow("入睡困难", "${a.sleepOnsetDifficulty}/5")
                    ReportRow("日间精力", "${a.daytimeEnergy}/5")
                    ReportRow("情绪稳定", "${a.moodStability}/5")
                    ReportRow("力量自评", "${a.strengthSelfRating}/5")
                    a.waistCm?.let { ReportRow("腰围", "$it cm") }
                    a.skinCondition?.let { ReportRow("皮肤", "$it/5") }
                    a.hairCondition?.let { ReportRow("头发", "$it/5") }
                    a.caffeineCupsPerDay?.let { ReportRow("咖啡因", "$it 杯/天") }
                    a.alcoholTimesPerWeek?.let { ReportRow("饮酒", "$it 次/周") }
                    a.note?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = FortressPalette.InkSoft)
                    }
                }
            }

            item {
                Text(
                    "本报告由本机生成，不构成诊断或处方。若出现持续疼痛、明显情绪低落、睡眠障碍超过三个月，请到正规医疗机构就诊。",
                    style = MaterialTheme.typography.bodySmall,
                    color = FortressPalette.InkSoft,
                )
            }
            item { Spacer(Modifier.height(20.dp)) }
        }

        Column(Modifier.padding(DesignTokens.Space.Lg)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) { Text("返回") }
                Button(
                    onClick = { launcher.launch("fortresslife-report-${report.periodEnd}.pdf") },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = FortressPalette.Accent),
                ) { Text("导出 PDF") }
            }
        }
    }
}

@Composable
private fun ReportRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(k, style = MaterialTheme.typography.bodyMedium, color = FortressPalette.InkSoft)
        Spacer(Modifier.weight(1f))
        Text(v, style = MaterialTheme.typography.bodyMedium, color = FortressPalette.Ink)
    }
}
