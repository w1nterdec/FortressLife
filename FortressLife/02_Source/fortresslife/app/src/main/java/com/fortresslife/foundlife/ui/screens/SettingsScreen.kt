package com.fortresslife.foundlife.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.fortresslife.foundlife.core.time.LocalGameToday
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.ui.components.ConfirmDialog
import com.fortresslife.foundlife.ui.components.FortressCard
import com.fortresslife.foundlife.ui.components.HDivider
import com.fortresslife.foundlife.ui.components.KeyValueRow
import com.fortresslife.foundlife.ui.components.QuoteBlock
import com.fortresslife.foundlife.ui.components.SectionHeader
import com.fortresslife.foundlife.ui.components.TopBar
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

@Composable
fun SettingsScreen(
    save: GameSave,
    versionName: String,
    onBack: () -> Unit,
    onExport: (android.net.Uri) -> Unit,
    onImport: (android.net.Uri) -> Unit,
    onExportTemplate: (android.net.Uri) -> Unit,
    onClearAll: () -> Unit,
    onReminderChange: (Boolean) -> Unit = {},
) {
    // v2.0 P2：导出文件名用可信游戏逻辑日，与首页/日历/纸质模板同一口径
    val today = LocalGameToday.current
    val c = LocalFortressColors.current
    var confirmClear by remember { mutableStateOf(false) }
    var confirmClear2 by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf<android.net.Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(onExport) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { confirmImport = it } }

    val templateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> uri?.let(onExportTemplate) }

    // v3.0：通知权限只在用户打开提醒时申请；拒绝则开关不打开，其它功能不变
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) onReminderChange(true) }

    fun changeReminder(on: Boolean) {
        if (!on) {
            onReminderChange(false)
            return
        }
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onReminderChange(true)
        }
    }

    Column(Modifier.fillMaxSize().background(LocalFortressColors.current.canvas)) {
        TopBar(title = "设置", subtitle = "全部本地，无需登录", onBack = onBack)
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Text("存档", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    KeyValueRow("存档 ID", save.saveId.take(8))
                    KeyValueRow("创建时间", fmtDate(save.createdAt))
                    KeyValueRow("打卡记录", "${save.dailyRecords.size} 天")
                    KeyValueRow("事件记录", "${save.events.size} 条")
                    KeyValueRow("基石", "${save.wallet.stones}")
                    Spacer(Modifier.height(DesignTokens.Space.Md))
                    HDivider()
                    Spacer(Modifier.height(DesignTokens.Space.Md))
                    Button(
                        onClick = { exportLauncher.launch("fortresslife-backup-${today}.json") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = LocalFortressColors.current.accent),
                    ) { Text("导出全部存档（JSON）") }
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("导入存档 JSON（会覆盖当前进度）") }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "导出的 JSON 是明文，你可以用任何文本编辑器打开检查。",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalFortressColors.current.inkSoft,
                    )
                }
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Text("打印", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "生成一份 14 天 × 6 项的基础防守打卡表，A4 纵向，可直接打印手填。",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalFortressColors.current.inkSoft,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { templateLauncher.launch("fortresslife-template-${today}.pdf") },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("导出纸质闯关模板（PDF）") }
                }
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("每日提醒", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
                            Text(
                                "每晚 20:00 一条本地通知，不联网",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalFortressColors.current.inkSoft,
                            )
                        }
                        Switch(
                            checked = save.settings.reminderEnabled,
                            onCheckedChange = { changeReminder(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = c.surface,
                                checkedTrackColor = c.accent,
                                uncheckedThumbColor = c.lineStrong,
                                uncheckedTrackColor = c.sunken,
                                uncheckedBorderColor = c.line,
                            ),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "达标日不提醒；关闭后不再安排任何后台任务。",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalFortressColors.current.inkSoft,
                    )
                }
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Text("关于", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    KeyValueRow("版本", versionName)
                    KeyValueRow("网络权限", "未声明")
                    KeyValueRow(
                        "通知权限",
                        if (save.settings.reminderEnabled) "仅本地提醒" else "未启用",
                    )
                    KeyValueRow("数据位置", "App 私有目录")
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    Text(
                        "本 App 不联网、不埋点、不收集任何信息。所有内容来自内置手册文本，不构成医疗建议。",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalFortressColors.current.inkSoft,
                    )
                }
            }

            item {
                QuoteBlock("卸载 App 或清除数据会丢失全部进度。唯一的保险是定期导出备份。", accent = LocalFortressColors.current.red)
            }

            item {
                FortressCard(Modifier.fillMaxWidth()) {
                    Text("危险操作", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.red)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "清除全部本地数据。此操作不可撤销，且不会自动备份。",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalFortressColors.current.inkSoft,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { confirmClear = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalFortressColors.current.red),
                    ) { Text("清除全部本地数据") }
                }
            }

            item {
                SectionHeader("开发者", "本作没有调试面板，也不提供修改侵蚀的入口")
                Text(
                    "堡垒状态只能来自你手动录入的现实行为。任何「改参数变好」的功能都不会被加入。",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalFortressColors.current.inkSoft,
                )
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (confirmImport != null) {
        ConfirmDialog(
            title = "导入存档？",
            body = "导入会用文件里的进度覆盖当前存档，包括关卡、基石和故事集。建议先导出当前存档备份。",
            confirmText = "仍然导入",
            onConfirm = {
                confirmImport?.let(onImport)
                confirmImport = null
            },
            onDismiss = { confirmImport = null },
        )
    }

    if (confirmClear) {
        ConfirmDialog(
            title = "清除全部本地数据？",
            body = "这会删除存档、关卡进度、故事集与成就，且无法恢复。",
            confirmText = "继续",
            danger = true,
            onConfirm = {
                confirmClear = false
                confirmClear2 = true
            },
            onDismiss = { confirmClear = false },
        )
    }

    if (confirmClear2) {
        ConfirmDialog(
            title = "最后一次确认",
            body = "删除后没有任何找回方式。你确定要继续吗？如果还没导出备份，建议先取消。",
            confirmText = "确认清除",
            danger = true,
            onConfirm = {
                confirmClear2 = false
                onClearAll()
            },
            onDismiss = { confirmClear2 = false },
        )
    }
}

private fun fmtDate(millis: Long): String = runCatching {
    java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
}.getOrDefault("-")
