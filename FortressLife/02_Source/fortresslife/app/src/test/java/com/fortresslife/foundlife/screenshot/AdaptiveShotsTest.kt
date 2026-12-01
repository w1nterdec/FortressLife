package com.fortresslife.foundlife.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fortresslife.foundlife.TestHostActivity
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.ui.screens.CalendarScreen
import com.fortresslife.foundlife.ui.screens.HomeScreen
import com.fortresslife.foundlife.ui.screens.TodayTasksScreen
import com.fortresslife.foundlife.ui.theme.FortressTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * B6 参数化适配用例：320dp 小屏、200% 字体、深色主题。
 *
 * 与基础 21 张截图共用 golden 指纹机制，因此这些场景同样具备真回归能力：
 * 布局挤爆、文字整块消失、深色下配色错乱都会改变指纹而失败。
 * `@Config` 的 qualifiers 在类级固定为 320dp；字体倍率与主题在用例内用
 * CompositionLocal / 显式参数切换，避免为每个组合复制一整套测试类。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdaptiveShotsTest {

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
    private fun DemoHome() {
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

    @Test
    fun homeAt320dp() {
        rule.setContent {
            FortressTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    DemoHome()
                }
            }
        }
        rule.shoot("21_adaptive_home_320")
    }

    @Test
    fun tasksAt320dp() {
        rule.setContent {
            FortressTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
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
        }
        rule.shoot("22_adaptive_tasks_320")
    }

    @Test
    fun calendarAt320dp() {
        rule.setContent {
            FortressTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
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
        }
        rule.shoot("23_adaptive_calendar_320")
    }

    @Test
    fun homeAt200PercentFont() {
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, 2f)) {
                FortressTheme(darkTheme = false) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        DemoHome()
                    }
                }
            }
        }
        rule.shoot("24_adaptive_home_font200")
    }

    @Test
    fun homeInDarkTheme() {
        rule.setContent {
            FortressTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    DemoHome()
                }
            }
        }
        rule.shoot("25_adaptive_home_dark")
    }
}
