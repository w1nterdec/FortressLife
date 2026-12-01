package com.fortresslife.foundlife.screenshot

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Bitmap
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fortresslife.foundlife.TestHostActivity
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.ui.components.FortressBottomBar
import com.fortresslife.foundlife.ui.components.data.FeedbackBar
import com.fortresslife.foundlife.ui.screens.CalendarScreen
import com.fortresslife.foundlife.ui.screens.FortressHubScreen
import com.fortresslife.foundlife.ui.screens.HomeScreen
import com.fortresslife.foundlife.ui.screens.KnowledgeScreen
import com.fortresslife.foundlife.ui.screens.LevelDetailScreen
import com.fortresslife.foundlife.ui.screens.LevelsScreen
import com.fortresslife.foundlife.ui.screens.MeHubScreen
import com.fortresslife.foundlife.ui.screens.OnboardingScreen
import com.fortresslife.foundlife.ui.screens.RecordsScreen
import com.fortresslife.foundlife.ui.screens.ReviewReportScreen
import com.fortresslife.foundlife.ui.screens.ReviewScreen
import com.fortresslife.foundlife.ui.screens.SettingsScreen
import com.fortresslife.foundlife.ui.screens.SkinsScreen
import com.fortresslife.foundlife.ui.screens.SplashScreen
import com.fortresslife.foundlife.ui.screens.StoriesScreen
import com.fortresslife.foundlife.ui.screens.TodayTasksScreen
import com.fortresslife.foundlife.ui.screens.TrainingScreen
import com.fortresslife.foundlife.ui.screens.ZoneDetailScreen
import com.fortresslife.foundlife.ui.theme.FortressTheme
import com.fortresslife.foundlife.ui.theme.LocalFortressColors
import java.io.File
import java.io.FileOutputStream
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenShotsTest {

    @get:Rule
    val rule = createAndroidComposeRule<TestHostActivity>()

    private lateinit var bundle: ContentBundle
    private lateinit var save: GameSave

    @Before
    fun setUp() {
        bundle = Demo.bundle(rule.activity)
        save = Demo.save(rule.activity)
    }

    @Composable
    private fun Chrome(route: String, content: @Composable () -> Unit) {
        val c = LocalFortressColors.current
        Scaffold(
            containerColor = c.canvas,
            bottomBar = { FortressBottomBar(currentRoute = route, onSelect = {}) },
        ) { p ->
            Box(Modifier.fillMaxSize().padding(p)) { content() }
        }
    }

    @Test
    fun splash() {
        rule.setContent { FortressTheme { SplashScreen {} } }
        rule.shoot("01_splash")
    }

    @Test
    fun onboarding() {
        rule.setContent { FortressTheme { OnboardingScreen {} } }
        rule.shoot("02_onboarding")
    }

    @Test
    fun home() {
        rule.setContent {
            FortressTheme {
                Chrome("home") {
                    HomeScreen(
                        save = save,
                        onZoneClick = {},
                        onOpenTasks = {},
                        onOpenSettings = {},
                        onOpenLevels = {},
                        onEmergencyToggle = {},
                        onExportBackup = {},
                        bundle = bundle,
                        record = save.dailyRecords.first(),
                        locked = false,
                        onToggleTask = { _, _ -> },
                        onSubmit = {},
                        onOpenRecords = {},
                        onOpenFortress = {},
                    )
                }
            }
        }
        rule.shoot("03_home")
    }

    @Test
    fun tasksNormal() {
        rule.setContent {
            FortressTheme {
                TodayTasksScreen(
                    save = save,
                    bundle = bundle,
                    today = Demo.FIXED_TODAY,
                    record = save.dailyRecords.first(),
                    locked = false,
                    onBack = {},
                    onToggle = { _, _ -> },
                    onScores = { _, _ -> },
                    onSubmit = {},
                    onOpenKnowledge = {},
                    onEmergency = {},
                )
            }
        }
        rule.shoot("04_tasks")
    }

    @Test
    fun tasksAdvancedGroup() {
        rule.setContent {
            FortressTheme {
                TodayTasksScreen(
                    save = save,
                    bundle = bundle,
                    today = Demo.FIXED_TODAY,
                    record = save.dailyRecords.first(),
                    locked = false,
                    onBack = {},
                    onToggle = { _, _ -> },
                    onScores = { _, _ -> },
                    onSubmit = {},
                    onOpenKnowledge = {},
                    onEmergency = {},
                )
            }
        }
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(androidx.compose.ui.test.hasText("完成 A 组全身训练"))
        rule.shoot("05b_tasks_advanced")
    }

    /** 自建任务区在基础/进阶之下，单独滚过去留一张基线 */
    @Test
    fun tasksCustomGroup() {
        rule.setContent {
            FortressTheme {
                TodayTasksScreen(
                    save = save,
                    bundle = bundle,
                    today = Demo.FIXED_TODAY,
                    record = save.dailyRecords.first(),
                    locked = false,
                    onBack = {},
                    onToggle = { _, _ -> },
                    onScores = { _, _ -> },
                    onSubmit = {},
                    onOpenKnowledge = {},
                    onEmergency = {},
                )
            }
        }
        rule.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(androidx.compose.ui.test.hasText("快走 3 次"))
        rule.shoot("05c_tasks_custom")
    }

    @Test
    fun tasksEmergency() {
        val emergency = save.copy(emergency = save.emergency.copy(manualOn = true))
        rule.setContent {
            FortressTheme {
                TodayTasksScreen(
                    save = emergency,
                    bundle = bundle,
                    today = Demo.FIXED_TODAY,
                    record = emergency.dailyRecords.first(),
                    locked = false,
                    onBack = {},
                    onToggle = { _, _ -> },
                    onScores = { _, _ -> },
                    onSubmit = {},
                    onOpenKnowledge = {},
                    onEmergency = {},
                )
            }
        }
        rule.shoot("05_tasks_emergency")
    }

    @Test
    fun calendar() {
        rule.setContent {
            FortressTheme {
                CalendarScreen(
                    save = save,
                    bundle = bundle,
                    onBack = {},
                    onAddPeriod = { _, _, _ -> },
                    onRemovePeriod = {},
                    onOpenReview = {},
                )
            }
        }
        rule.shoot("06_calendar")
    }

    @Test
    fun reviewForm() {
        rule.setContent {
            FortressTheme {
                ReviewScreen(
                    kind = com.fortresslife.foundlife.data.model.ReportKind.MONTHLY,
                    onBack = {},
                    onSubmit = {},
                )
            }
        }
        rule.shoot("07_review_form")
    }

    @Test
    fun reviewReport() {
        rule.setContent {
            FortressTheme {
                ReviewReportScreen(
                    report = save.reports.first(),
                    bundle = bundle,
                    onBack = {},
                    onAdopt = {},
                    onExportPdf = {},
                    adopted = false,
                )
            }
        }
        rule.shoot("08_review_report")
    }

    @Test
    fun training() {
        rule.setContent {
            FortressTheme {
                TrainingScreen(
                    save = save,
                    bundle = bundle,
                    records = save.training,
                    onBack = {},
                    onSubmit = { _, _, _, _, _, _, _ -> },
                )
            }
        }
        rule.shoot("09_training")
    }

    @Test
    fun levels() {
        rule.setContent {
            FortressTheme {
                LevelsScreen(save = save, bundle = bundle, onBack = {}, onOpenLevel = {})
            }
        }
        rule.shoot("10_levels")
    }

    @Test
    fun levelDetail() {
        rule.setContent {
            FortressTheme {
                LevelDetailScreen(save = save, bundle = bundle, levelId = 3, onBack = {})
            }
        }
        rule.shoot("11_level_detail")
    }

    @Test
    fun knowledge() {
        rule.setContent {
            FortressTheme {
                Chrome("knowledge") {
                    KnowledgeScreen(bundle = bundle, initialAnchor = null, onBack = {})
                }
            }
        }
        rule.shoot("12_knowledge")
    }

    @Test
    fun knowledgeManualEntry() {
        rule.setContent {
            FortressTheme {
                KnowledgeScreen(bundle = bundle, initialAnchor = "sleep.caffeine.cutoff", onBack = {})
            }
        }
        rule.shoot("13_knowledge_entry")
    }

    /** 全局搜索：跨四个分栏 + 内置手册，结果按分栏分组 */
    @Test
    fun knowledgeSearch() {
        rule.setContent {
            FortressTheme {
                KnowledgeScreen(bundle = bundle, initialAnchor = null, onBack = {})
            }
        }
        rule.onNode(androidx.compose.ui.test.hasSetTextAction())
            .performTextInput("咖啡")
        rule.shoot("13b_knowledge_search")
    }

    @Test
    fun stories() {
        rule.setContent {
            FortressTheme {
                StoriesScreen(save = save, bundle = bundle, onBack = {})
            }
        }
        rule.shoot("14_stories")
    }

    @Test
    fun skins() {
        rule.setContent {
            FortressTheme {
                SkinsScreen(save = save, onBack = {}, onPurchase = {}, onEquip = {})
            }
        }
        rule.shoot("15_skins")
    }

    @Test
    fun settings() {
        rule.setContent {
            FortressTheme {
                SettingsScreen(
                    save = save,
                    versionName = "1.0.0-debug",
                    onBack = {},
                    onExport = {},
                    onImport = {},
                    onExportTemplate = {},
                    onClearAll = {},
                )
            }
        }
        rule.shoot("16_settings")
    }

    @Test
    fun zoneDetail() {
        rule.setContent {
            FortressTheme {
                ZoneDetailScreen(
                    save = save,
                    bundle = bundle,
                    zoneId = ZoneId.STRENGTH,
                    now = Demo.FIXED_NOW,
                    onBack = {},
                    onOpenKnowledge = {},
                    onAcknowledge = {},
                    onConfirmMedical = {},
                    onFollowUp = {},
                    onTryClear = {},
                )
            }
        }
        rule.shoot("17_zone_detail")
    }

    @Test
    fun records() {
        rule.setContent {
            FortressTheme {
                Chrome("records") {
                    RecordsScreen(
                        save = save,
                        onOpenReview = {},
                        onOpenZone = {},
                    )
                }
            }
        }
        rule.shoot("26_records")
    }

    @Test
    fun fortressHub() {
        rule.setContent {
            FortressTheme {
                Chrome("fortress") {
                    FortressHubScreen(save = save, onNavigate = {})
                }
            }
        }
        rule.shoot("27_fortress_hub")
    }

    @Test
    fun meHub() {
        rule.setContent {
            FortressTheme {
                Chrome("me") {
                    MeHubScreen(save = save, versionName = "3.0-demo", onNavigate = {})
                }
            }
        }
        rule.shoot("28_me_hub")
    }

    @Test
    fun feedbackBar() {
        rule.setContent {
            FortressTheme {
                val c = LocalFortressColors.current
                Box(Modifier.fillMaxSize().background(c.canvas)) {
                    FeedbackBar(
                        message = "已记录 · 侵蚀 −3 · ◆+3",
                        actionLabel = "取消记录",
                        onAction = {},
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(16.dp),
                    )
                }
            }
        }
        rule.shoot("29_feedback_bar")
    }
}
