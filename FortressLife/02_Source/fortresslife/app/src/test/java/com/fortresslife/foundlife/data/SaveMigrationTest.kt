package com.fortresslife.foundlife.data

import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.DailyTaskRecord
import com.fortresslife.foundlife.data.model.DayMode
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.MonthlyReport
import com.fortresslife.foundlife.data.model.ReportKind
import com.fortresslife.foundlife.data.model.ReviewAnswers
import com.fortresslife.foundlife.data.model.SaveFactory
import com.fortresslife.foundlife.data.model.TaskItemRecord
import com.fortresslife.foundlife.data.model.TaskTier
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.domain.economy.StoneLedger
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Test

/**
 * 存档 schema 迁移的纯 JVM 回归（v2.0）。
 *
 * v1.0 的 schemaVersion 只写不读：改名/改类型即静默丢档；
 * 而且即使只是加字段，老档也没有迁移审计，更不会为新引入的基石账本建立基线。
 */
class SaveMigrationTest {

    private val codec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
        allowStructuredMapKeys = true
    }

    private val now = 1_760_000_000_000L

    private fun sample(): GameSave {
        val base = SaveFactory.newSave("legacy-save", now)
        val record = DailyTaskRecord(
            logicalDate = "2026-11-13",
            mode = DayMode.NORMAL,
            items = listOf(
                TaskItemRecord(
                    taskId = "baseline.sleep.lights_out",
                    tier = TaskTier.BASELINE,
                    zone = ZoneId.SLEEP,
                    doneAt = now,
                    erosionDelta = -3,
                ),
            ),
            baselineRequired = 6,
            baselineDone = 1,
            stonesEarned = 3,
            firstSubmitAt = now,
            updatedAt = now,
        )
        val report = MonthlyReport(
            id = "report-legacy",
            kind = ReportKind.MONTHLY,
            periodStart = "2026-10-15",
            periodEnd = "2026-11-13",
            answers = ReviewAnswers(
                sleepHours = 7f,
                sleepOnsetDifficulty = 2,
                daytimeEnergy = 3,
                moodStability = 4,
                strengthSelfRating = 3,
            ),
            generatedAt = now,
        )
        return base.copy(dailyRecords = listOf(record), reports = listOf(report))
    }

    /** 把当前 GameSave 序列化成「v1 信封」：版本 1、无 stoneGrants 字段 */
    private fun v1Text(save: GameSave, wrapped: Boolean = true): String {
        val map = codec.parseToJsonElement(
            codec.encodeToString(GameSave.serializer(), save)
        ).jsonObject.toMutableMap()
        map["schemaVersion"] = JsonPrimitive(1)
        map.remove("stoneGrants")
        val inner = JsonObject(map)
        if (!wrapped) return inner.toString()
        return buildJsonObject {
            put("format", JsonPrimitive("FortressLife.Save"))
            put("schemaVersion", JsonPrimitive(1))
            put("savedAt", JsonPrimitive(now))
            put("checksum", JsonPrimitive("00000000"))
            put("save", inner)
        }.toString()
    }

    @Test
    fun `v1信封存档自动升级并回填基石账本`() {
        val outcome = SaveMigration.decode(v1Text(sample()), codec, now)

        assertThat(outcome.declaredVersion).isEqualTo(1)
        assertThat(outcome.needsRewrite).isTrue()
        assertThat(outcome.save.schemaVersion).isEqualTo(Balance.SCHEMA_VERSION)
        assertThat(outcome.save.stoneGrants).contains(
            StoneLedger.taskOpId("2026-11-13", "baseline.sleep.lights_out")
        )
        assertThat(outcome.save.stoneGrants).contains(
            StoneLedger.reportOpId("MONTHLY", "2026-11-13")
        )
        assertThat(outcome.save.audit.any { it.type == "MIGRATION" }).isTrue()
        assertThat(outcome.notes).isNotEmpty()
    }

    @Test
    fun `裸v1存档同样可以迁移`() {
        val outcome = SaveMigration.decode(v1Text(sample(), wrapped = false), codec, now)

        assertThat(outcome.save.schemaVersion).isEqualTo(Balance.SCHEMA_VERSION)
        assertThat(outcome.save.saveId).isEqualTo("legacy-save")
        assertThat(outcome.save.levels.levels).hasSize(6)
    }

    @Test
    fun `回填后重复发放被账本拒绝`() {
        val migrated = SaveMigration.decode(v1Text(sample()), codec, now).save
        val opId = StoneLedger.taskOpId("2026-11-13", "baseline.sleep.lights_out")

        val again = StoneLedger.grant(migrated, opId, 3)

        assertThat(again.granted).isEqualTo(0)
        assertThat(again.duplicate).isTrue()
        assertThat(again.save.wallet.stones).isEqualTo(migrated.wallet.stones)
    }

    @Test
    fun `当前版本存档不走迁移也不写审计`() {
        val text = codec.encodeToString(GameSave.serializer(), sample())
        val outcome = SaveMigration.decode(text, codec, now)

        assertThat(outcome.needsRewrite).isFalse()
        assertThat(outcome.save.audit.any { it.type == "MIGRATION" }).isFalse()
    }

    /** 构造一份「v2 形态」的 JSON：无 customTasks，打卡明细没有 v3 字段 */
    private fun v2Text(): String {
        val map = codec.parseToJsonElement(
            codec.encodeToString(GameSave.serializer(), sample())
        ).jsonObject.toMutableMap()
        map["schemaVersion"] = JsonPrimitive(2)
        map.remove("customTasks")
        val records = map["dailyRecords"]!!.jsonArray.map { element ->
            val rec = element.jsonObject.toMutableMap()
            val items = rec["items"]!!.jsonArray.map { item ->
                val obj = item.jsonObject.toMutableMap()
                obj.remove("actual")
                obj.remove("done")
                obj.remove("backfilled")
                JsonObject(obj)
            }
            rec["items"] = kotlinx.serialization.json.JsonArray(items)
            rec.remove("customDone")
            rec.remove("backfilledCount")
            JsonObject(rec)
        }
        map["dailyRecords"] = kotlinx.serialization.json.JsonArray(records)
        return JsonObject(map).toString()
    }

    @Test
    fun `v2存档升级到v3并补齐自建任务与打卡字段`() {
        val outcome = SaveMigration.decode(v2Text(), codec, now)

        assertThat(outcome.declaredVersion).isEqualTo(2)
        assertThat(outcome.needsRewrite).isTrue()
        assertThat(outcome.save.schemaVersion).isEqualTo(3)
        assertThat(outcome.save.customTasks).isEmpty()
        assertThat(outcome.save.audit.any {
            it.type == "MIGRATION" && it.detail.contains("v2→v3")
        }).isTrue()
        assertThat(outcome.notes).isNotEmpty()

        // v2 的每一项打卡都等价于「完成 1 次、当天记录」
        val item = outcome.save.dailyRecords.single().items.single()
        assertThat(item.actual).isEqualTo(1)
        assertThat(item.done).isTrue()
        assertThat(item.backfilled).isFalse()
    }

    @Test
    fun `未来版本存档被明确拒绝而不是静默丢档`() {
        val map = codec.parseToJsonElement(
            codec.encodeToString(GameSave.serializer(), sample())
        ).jsonObject.toMutableMap()
        map["schemaVersion"] = JsonPrimitive(999)
        val text = JsonObject(map).toString()

        val error = runCatching { SaveMigration.decode(text, codec, now) }.exceptionOrNull()

        assertThat(error).isInstanceOf(IllegalArgumentException::class.java)
        assertThat(error?.message).contains("更高版本")
    }

    @Test
    fun `重复迁移不会产生重复的账本条目`() {
        val first = SaveMigration.decode(v1Text(sample()), codec, now).save
        // 模拟「迁移回写后又读了一次」，此时声明版本已是 2
        val second = SaveMigration.decode(
            codec.encodeToString(GameSave.serializer(), first), codec, now
        ).save

        val ids = second.stoneGrants
        assertThat(ids.distinct().size).isEqualTo(ids.size)
        // v1 老档会连走 v1→v2→v3 两步，产生两条迁移审计；
        // 「不重复」的判据是第二次解码不再新增任何审计条目。
        assertThat(second.audit.count { it.type == "MIGRATION" })
            .isEqualTo(first.audit.count { it.type == "MIGRATION" })
        assertThat(second.audit.count { it.type == "MIGRATION" }).isAtLeast(1)
    }
}
