package com.fortresslife.foundlife.screenshot

import android.content.Context
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.content.ContentRepository
import com.fortresslife.foundlife.data.content.TaskDef
import com.fortresslife.foundlife.data.model.AchievementRecord
import com.fortresslife.foundlife.data.model.ClockState
import com.fortresslife.foundlife.data.model.CycleTally
import com.fortresslife.foundlife.data.model.DailyTaskRecord
import com.fortresslife.foundlife.data.model.DayMode
import com.fortresslife.foundlife.data.model.EmergencyPeriod
import com.fortresslife.foundlife.data.model.EmergencyState
import com.fortresslife.foundlife.data.model.FortressZone
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.LevelEra
import com.fortresslife.foundlife.data.model.LevelProgress
import com.fortresslife.foundlife.data.model.LevelState
import com.fortresslife.foundlife.data.model.LevelStatus
import com.fortresslife.foundlife.data.model.MonthlyReport
import com.fortresslife.foundlife.data.model.PlayerProfile
import com.fortresslife.foundlife.data.model.ReportKind
import com.fortresslife.foundlife.data.model.ReviewAnswers
import com.fortresslife.foundlife.data.model.StoryEntry
import com.fortresslife.foundlife.data.model.StoryKind
import com.fortresslife.foundlife.data.model.Suggestion
import com.fortresslife.foundlife.data.model.TaskItemRecord
import com.fortresslife.foundlife.data.model.TaskKind
import com.fortresslife.foundlife.data.model.TaskSchedule
import com.fortresslife.foundlife.data.model.TaskSource
import com.fortresslife.foundlife.data.model.TaskTier
import com.fortresslife.foundlife.data.model.TrainingRecord
import com.fortresslife.foundlife.data.model.TrainingSession
import com.fortresslife.foundlife.data.model.Wallet
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ExerciseSet
import java.time.LocalDate

/**
 * 截图用的演示数据。
 *
 * 全部通过公开构造函数拼装，不写任何存档文件、不碰业务引擎——
 * 只是给页面一张"看起来像一个用了 6 周的真实存档"的输入。
 */
object Demo {

    const val DAY = 24L * 3600 * 1000

    /** B6：截图基线必须可复现，所有演示数据固定在同一逻辑日与时刻。 */
    val FIXED_TODAY: java.time.LocalDate = java.time.LocalDate.of(2026, 11, 13)
    val FIXED_NOW: Long = FIXED_TODAY
        .atStartOfDay(java.time.ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()

    fun bundle(context: Context): ContentBundle = ContentRepository.load(context).bundle

    private fun zone(id: ZoneId, erosion: Int, prev: String? = null): FortressZone =
        FortressZone(
            zoneId = id,
            erosion = erosion,
            stateSnapshot = when {
                erosion >= 80 -> com.fortresslife.foundlife.data.model.ZoneState.RED
                erosion >= 40 -> com.fortresslife.foundlife.data.model.ZoneState.YELLOW
                else -> com.fortresslife.foundlife.data.model.ZoneState.GREEN
            },
            redTriggeredAt = if (erosion >= 80) now - 2 * 3600_000L else null,
            lastChangedAt = now - 3 * 3600_000L,
        )

    private var now: Long = 0L

    fun save(context: Context): GameSave {
        now = FIXED_NOW
        val today = FIXED_TODAY
        val start = today.minusDays(35)
        val content = bundle(context)
        val baselineDefs = content.baselineTasks()

        val zones = listOf(
            zone(ZoneId.SLEEP, 22),
            zone(ZoneId.STRENGTH, 47),
            zone(ZoneId.NUTRITION, 16),
            zone(ZoneId.SURFACE, 28),
            zone(ZoneId.MIND, 54),
            zone(ZoneId.POSTURE, 33),
        )

        val levels = (1..6).map { i ->
            val s = start.plusDays(((i - 1) * 14).toLong())
            LevelProgress(
                levelId = i,
                startDate = s.toString(),
                endDate = s.plusDays(13).toString(),
                status = when {
                    i < 3 -> LevelStatus.PASSED
                    i == 3 -> LevelStatus.ACTIVE
                    else -> LevelStatus.LOCKED
                },
                cycles = when {
                    i < 3 -> (0 until 14).map { d ->
                        CycleTally(
                            date = s.plusDays(d.toLong()).toString(),
                            mode = if (d % 7 == 5) DayMode.EMERGENCY else DayMode.NORMAL,
                            required = if (d % 7 == 5) 2 else 6,
                            done = if (d % 7 == 5) 2 else if (d % 9 == 0) 4 else 6,
                        )
                    }
                    i == 3 -> (0 until 8).map { d ->
                        CycleTally(
                            date = s.plusDays(d.toLong()).toString(),
                            mode = DayMode.NORMAL,
                            required = 6,
                            done = if (d == 7) 3 else 6,
                        )
                    }
                    else -> emptyList()
                },
                passedAt = if (i < 3) now - (3 - i) * 14 * DAY else null,
                narrativeSeen = i < 3,
            )
        }

        val todayRecord = DailyTaskRecord(
            logicalDate = today.toString(),
            mode = DayMode.NORMAL,
            items = listOf(
                TaskItemRecord("baseline.sleep.lights_out", TaskTier.BASELINE, ZoneId.SLEEP, now - 9 * 3600_000L, -3),
                TaskItemRecord("baseline.strength.move", TaskTier.BASELINE, ZoneId.STRENGTH, now - 8 * 3600_000L, -3),
                TaskItemRecord("baseline.nutrition.protein", TaskTier.BASELINE, ZoneId.NUTRITION, now - 7 * 3600_000L, -3),
                TaskItemRecord("baseline.mind.breathe", TaskTier.BASELINE, ZoneId.MIND, now - 6 * 3600_000L, -3),
                TaskItemRecord("advanced.strength.session_a", TaskTier.ADVANCED, ZoneId.STRENGTH, now - 5 * 3600_000L, -2),
                // v3.0 自建任务：一项已完成、一项只记了 2/4（done=false，不算完成）
                TaskItemRecord(
                    "custom.stretch", TaskTier.CUSTOM, ZoneId.POSTURE, now - 4 * 3600_000L, -1,
                    actual = 5, done = true,
                ),
                TaskItemRecord(
                    "custom.water", TaskTier.CUSTOM, ZoneId.NUTRITION, now - 3 * 3600_000L, 0,
                    actual = 2, done = false,
                ),
            ),
            energyScore = 3,
            stressScore = 4,
            baselineRequired = 6,
            baselineDone = 4,
            advancedDone = 1,
            customDone = 1,
            stonesEarned = 16,
            firstSubmitAt = now - 9 * 3600_000L,
            updatedAt = now - 5 * 3600_000L,
        )

        val history = (1..13).map { d ->
            val date = today.minusDays(d.toLong()).toString()
            val done = if (d % 6 == 0) 2 else 6
            // 真实存档里「完成数」来自 items；补上明细，日历与周报才是真的
            val items = baselineDefs.take(done).mapIndexed { index, def ->
                TaskItemRecord(
                    taskId = def.id,
                    tier = TaskTier.BASELINE,
                    zone = def.zone,
                    doneAt = now - d * DAY,
                    erosionDelta = -3,
                    // 4 天前那一项是事后补记的
                    backfilled = d == 4 && index == 0,
                )
            }
            DailyTaskRecord(
                logicalDate = date,
                mode = if (d % 6 == 0) DayMode.EMERGENCY else DayMode.NORMAL,
                items = items,
                energyScore = if (d % 4 == 0) 2 else 4,
                stressScore = if (d % 5 == 0) 4 else 2,
                baselineRequired = if (d % 6 == 0) 2 else 6,
                baselineDone = done,
                advancedDone = if (d % 3 == 0) 1 else 0,
                backfilledCount = if (d == 4) 1 else 0,
                stonesEarned = 12,
                firstSubmitAt = now - d * DAY,
                updatedAt = now - d * DAY,
                settled = true,
            )
        }

        val customTasks = listOf(
            TaskDef(
                id = "custom.stretch",
                tier = TaskTier.CUSTOM,
                zone = ZoneId.POSTURE,
                title = "睡前拉伸 5 分钟",
                kind = TaskKind.DURATION,
                target = 5,
                unit = "分钟",
                source = TaskSource.USER,
                erosionMilli = -1_000,
                stones = 1,
                createdAt = now - 20 * DAY,
            ),
            TaskDef(
                id = "custom.water",
                tier = TaskTier.CUSTOM,
                zone = ZoneId.NUTRITION,
                title = "喝够 4 杯水",
                kind = TaskKind.COUNT,
                target = 4,
                unit = "次",
                source = TaskSource.USER,
                erosionMilli = -1_000,
                stones = 1,
                createdAt = now - 18 * DAY,
            ),
            TaskDef(
                id = "custom.walk",
                tier = TaskTier.CUSTOM,
                zone = ZoneId.STRENGTH,
                title = "快走 3 次",
                schedule = TaskSchedule.WEEKLY_N,
                weeklyTarget = 3,
                source = TaskSource.USER,
                erosionMilli = -1_000,
                stones = 1,
                createdAt = now - 12 * DAY,
            ),
        )

        val achievements = content.achievements.mapIndexed { i, def ->
            AchievementRecord(
                achievementId = def.id,
                unlockedAt = if (i < 5) now - (10 - i) * DAY else null,
                seen = i < 3,
            )
        }

        val stories = listOf(
            StoryEntry(
                "story.level.1", StoryKind.LEVEL_PASS, "1", "第一关 · 熄灯令",
                "第十四天的夜里，你在 23:20 放下了手机。\n\n没有仪式，没有感慨。你只是困了，然后睡了。",
                now - 28 * DAY,
            ),
            StoryEntry(
                "story.ach.ach.first_step", StoryKind.ACHIEVEMENT, "ach.first_step", "第一块砖",
                "你在堡垒的地基上放下了第一块砖。\n\n它很小，小到不值得发朋友圈。但所有堡垒都是从这一块开始的。",
                now - 41 * DAY,
            ),
            StoryEntry(
                "story.ach.ach.comeback", StoryKind.ACHIEVEMENT, "ach.comeback", "回来的路",
                "你断了四天，然后回来了。\n\n堡垒没有记仇。它只是把门留着。",
                now - 17 * DAY,
            ),
            StoryEntry(
                "story.event.exam", StoryKind.EVENT_SUMMARY, "event.exam_night", "期末备考之夜",
                "你选择了先睡三小时再起来看。第二天你发现，那三小时并没有让你少背多少。",
                now - 9 * DAY,
            ),
        )

        val training = (0 until 5).map { i ->
            val date = today.minusDays((14 - i * 3).toLong()).toString()
            TrainingRecord(
                id = "tr-$i",
                date = date,
                session = if (i % 2 == 0) TrainingSession.A else TrainingSession.B,
                exercises = listOf(
                    ExerciseSet("squat", 3, 8, 60f + i * 2.5f, 7),
                    ExerciseSet("bench", 3, 8, 45f + i * 1.25f, 8),
                    ExerciseSet("row", 3, 10, 40f + i, 7),
                ),
                sharpPain = i == 4,
                painLocation = if (i == 4) "左膝" else null,
                painScale = if (i == 4) 4 else null,
                durationMin = 52,
                createdAt = now - (14 - i * 3) * DAY,
            )
        }

        val report = report(today)

        return GameSave(
            saveId = "demo-save",
            createdAt = start.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
            lastSavedAt = now - 3600_000L,
            profile = PlayerProfile(nickname = "", startedAt = now - 35 * DAY, onboardingDone = true),
            clock = ClockState(
                maxWallSeen = now, lastWall = now, lastZoneOffsetSec = 8 * 3600,
                lastSettledDate = today.minusDays(1).toString(),
            ),
            zones = zones,
            wallet = Wallet(stones = 268, lifetimeEarned = 412, spent = 144),
            dailyRecords = listOf(todayRecord) + history,
            customTasks = customTasks,
            events = emptyList(),
            pendingEvents = emptyList(),
            levels = LevelState(era = LevelEra.FOUNDATION, currentLevelId = 3, levels = levels),
            achievements = achievements,
            training = training,
            reports = listOf(report),
            emergency = EmergencyState(
                manualOn = false,
                periods = listOf(
                    EmergencyPeriod("ep-1", today.minusDays(12).toString(), today.minusDays(6).toString(), "期中考试周"),
                ),
            ),
            stories = stories,
        )
    }

    /** 红灯演示：体表防线侵蚀 86，两小时前触发，尚未确认阅读 */
    fun redSave(context: Context): GameSave {
        val base = save(context)
        val zones = base.zones.map {
            if (it.zoneId == ZoneId.SURFACE) {
                it.copy(
                    erosion = 86,
                    stateSnapshot = com.fortresslife.foundlife.data.model.ZoneState.RED,
                    redTriggeredAt = now - 2 * 3600_000L,
                )
            } else it
        }
        return base.copy(zones = zones)
    }

    fun report(today: LocalDate = FIXED_TODAY): MonthlyReport {
        val now = FIXED_NOW
        return MonthlyReport(
            id = "report-1",
            kind = ReportKind.MONTHLY,
            periodStart = today.minusDays(30).toString(),
            periodEnd = today.toString(),
            answers = ReviewAnswers(
                sleepHours = 6.5f,
                sleepOnsetDifficulty = 4,
                daytimeEnergy = 2,
                moodStability = 3,
                strengthSelfRating = 3,
                waistCm = 84,
                skinCondition = 3,
                hairCondition = 3,
                caffeineCupsPerDay = 3,
                alcoholTimesPerWeek = 2,
                note = "这个月加班多，训练断了两周。",
            ),
            suggestions = listOf(
                Suggestion(
                    ruleId = "rule.sleep.caffeine",
                    zone = ZoneId.SLEEP,
                    manualAnchor = "sleep.caffeine.cutoff",
                    headline = "先把最后一杯咖啡提前到 14:00",
                    doThisWeek = "14:00 之后只喝水或无咖啡因饮料。",
                    skipThisWeek = "这周先不要加练，也不要改训练计划。",
                    severity = 2,
                ),
                Suggestion(
                    ruleId = "rule.nutrition.protein",
                    zone = ZoneId.NUTRITION,
                    manualAnchor = "nutrition.protein.per_meal",
                    headline = "三餐各补一份蛋白质",
                    doThisWeek = "早餐加一个鸡蛋或一杯牛奶。",
                    skipThisWeek = "这周先不算热量，也不算宏量比例。",
                    severity = 1,
                ),
            ),
            redFlagHit = false,
            generatedAt = now - 2 * DAY,
            stonesAwarded = 30,
        )
    }
}
