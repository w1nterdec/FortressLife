package com.fortresslife.foundlife.data

import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.domain.economy.StoneLedger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 存档 schema 迁移（v2.0 新增，纯 JVM，可单测）。
 *
 * v1.0 的问题：`schemaVersion` 只写不读。新增带默认值的字段尚可侥幸兼容，
 * 一旦改名 / 改类型 / 改枚举，读档抛异常 → 主档与 bak 都是旧格式 → 直接进
 * 「存档损坏」页面，用户只能重开新档，**进度静默丢失**。
 *
 * 现在读档与导入统一走 [decode]：
 * - 声明版本 > 当前版本：**明确拒绝**并提示升级 App，绝不尝试用旧代码瞎读新档；
 * - 声明版本 < 当前版本：按序应用迁移步骤，写一条 MIGRATION 审计，并标记需要回写；
 * - v1→v2 的关键一步是从每日打卡与历史报告**重建基石发放幂等账本**，
 *   否则老用户升级后重复打卡 / 重复提交问卷会再拿一次基石。
 */
object SaveMigration {

    val CURRENT: Int get() = Balance.SCHEMA_VERSION

    data class Outcome(
        val save: GameSave,
        /** 实际声明的版本（缺省视为 1） */
        val declaredVersion: Int,
        /** 是否需要把升级后的存档原子写回磁盘 */
        val needsRewrite: Boolean,
        val notes: List<String> = emptyList(),
    )

    /**
     * 解析存档文本（支持「带信封」与「裸 GameSave」两种格式），必要时就地升级。
     *
     * @throws IllegalArgumentException 存档来自更高版本，或 JSON 结构非法
     */
    fun decode(raw: String, codec: Json, now: Long): Outcome {
        val root = codec.parseToJsonElement(raw).jsonObject
        val wrapped = root["save"]?.jsonObject
        val saveObject = wrapped ?: root

        // 信封上的版本优先；老档裸 JSON 则读自身字段；都没有就是 v1
        val declared = root["schemaVersion"]?.jsonPrimitive?.intOrNull
            ?: saveObject["schemaVersion"]?.jsonPrimitive?.intOrNull
            ?: 1

        require(declared <= CURRENT) {
            "这份存档来自更高版本（v$declared），当前 App 是 v$CURRENT。" +
                "请升级 App 后再导入，不要覆盖原文件。"
        }

        var obj = saveObject
        val notes = mutableListOf<String>()

        if (declared < 2) {
            obj = migrateV1toV2(obj, now, notes)
        }
        if (declared < 3) {
            obj = migrateV2toV3(obj, now, notes)
        }
        // 未来新增版本时在这里按序追加：if (declared < 4) obj = migrateV3toV4(obj, ...)

        val save = codec.decodeFromJsonElement(GameSave.serializer(), obj)
        return Outcome(
            save = save,
            declaredVersion = declared,
            needsRewrite = declared < CURRENT,
            notes = notes,
        )
    }

    private fun migrateV1toV2(
        obj: JsonObject,
        now: Long,
        notes: MutableList<String>,
    ): JsonObject {
        val existing = obj["stoneGrants"]?.jsonArray
            ?.mapNotNull { it.jsonPrimitive.content }
            .orEmpty()
        val rebuilt = (existing + legacyGrantIds(obj)).distinct()

        val audit = obj["audit"]?.jsonArray ?: JsonArray(emptyList())
        // JsonObjectBuilder 只提供 put(String, JsonElement) 重载，
        // 直接传 Long/String 会解析失败（Gradle 真编译暴露，静态检查发现不了）
        val entry: JsonElement = buildJsonObject {
            put("at", JsonPrimitive(now))
            put("type", JsonPrimitive("MIGRATION"))
            put("detail", JsonPrimitive("v1→v2：回填 ${rebuilt.size} 条基石发放记录"))
        }

        notes += "存档已从 v1 升级到 v2，历史基石发放记录已回填（${rebuilt.size} 条）"
        return JsonObject(
            obj + mapOf(
                "schemaVersion" to JsonPrimitive(2),
                "stoneGrants" to JsonArray(rebuilt.map { JsonPrimitive(it) }),
                "audit" to JsonArray((audit + entry).takeLast(Balance.MAX_AUDIT_ENTRIES)),
            )
        )
    }

    /**
 * v2 → v3：自定义任务与数量型打卡。
 *
 * v2 的打卡明细没有 `actual / done / backfilled` 字段，但它们的默认值
 * （1 / true / false）恰好就是 v2 的语义——旧记录一律是「已完成的一项」，
 * 因此这里**不逐条改写历史记录**，只补顶层的新字段。
 *
 * 内置任务的类型/频次字段来自 content.json，与存档版本无关；
 * 用户任务在 v2 里不存在，补一个空列表即可。
 */
private fun migrateV2toV3(
    obj: JsonObject,
    now: Long,
    notes: MutableList<String>,
): JsonObject {
    val existingCustom = obj["customTasks"]?.jsonArray ?: JsonArray(emptyList())
    val audit = obj["audit"]?.jsonArray ?: JsonArray(emptyList())
    val entry: JsonElement = buildJsonObject {
        put("at", JsonPrimitive(now))
        put("type", JsonPrimitive("MIGRATION"))
        put("detail", JsonPrimitive("v2→v3：新增自建任务与数量型打卡字段"))
    }
    notes += "存档已从 v2 升级到 v3，支持自建任务与历史补记"
    return JsonObject(
        obj + mapOf(
            "schemaVersion" to JsonPrimitive(3),
            "customTasks" to existingCustom,
            "audit" to JsonArray((audit + entry).takeLast(Balance.MAX_AUDIT_ENTRIES)),
        )
    )
}

/** 从 v1 存档的打卡明细与报告列表推导「已经发过基石」的键 */
    private fun legacyGrantIds(obj: JsonObject): List<String> = buildList {
        obj["dailyRecords"]?.jsonArray.orEmpty().forEach { rec ->
            val date = rec.jsonObject["logicalDate"]?.jsonPrimitive?.content ?: return@forEach
            rec.jsonObject["items"]?.jsonArray.orEmpty().forEach { item ->
                val taskId = item.jsonObject["taskId"]?.jsonPrimitive?.content ?: return@forEach
                add(StoneLedger.taskOpId(date, taskId))
            }
        }
        obj["reports"]?.jsonArray.orEmpty().forEach { report ->
            val r = report.jsonObject
            val kind = r["kind"]?.jsonPrimitive?.content ?: return@forEach
            val end = r["periodEnd"]?.jsonPrimitive?.content ?: return@forEach
            add(StoneLedger.reportOpId(kind, end))
        }
    }
}
