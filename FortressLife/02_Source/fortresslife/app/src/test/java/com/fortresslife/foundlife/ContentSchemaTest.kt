package com.fortresslife.foundlife

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import java.io.File

/**
 * 内容包结构 hygiene（v2.0 P1，补齐工程方案附录 D 承诺的 ContentSchemaTest）。
 *
 * 与 ContentIntegrityTest 的分工：
 * - ContentIntegrityTest 校验**语义**（锚点命中、数量对齐、反完美主义）；
 * - 本类校验**原始 JSON 卫生**（未回填槽位、URL、商业/药剂字段、空串、超长、
 *   命名规范、数值范围）。二者都在 CI 里跑，任何一条不合规都不允许出包。
 *
 * 特别地：附录 D 要求「任何未替换的 [[MANUAL: 前缀即测试失败」，v1.0 从未实现。
 */
class ContentSchemaTest {

    private val file: File by lazy {
        listOf(
            File("src/main/assets/content/content.json"),
            File("app/src/main/assets/content/content.json"),
        ).firstOrNull { it.exists() } ?: error("找不到 content.json，工作目录=${File(".").absolutePath}")
    }

    private val raw: String by lazy { file.readText() }
    private val root: JsonObject by lazy { Json.parseToJsonElement(raw).jsonObject }

    /** 递归收集 (键, 字符串值)，用于按字段做校验 */
    private fun pairs(element: JsonElement, key: String = ""): List<Pair<String, String>> =
        when (element) {
            is JsonObject -> element.flatMap { (k, v) -> pairs(v, k) }
            is JsonArray -> element.flatMap { pairs(it, key) }
            is JsonPrimitive -> if (element.isString) listOf(key to element.content) else emptyList()
            else -> emptyList()
        }

    private fun keys(element: JsonElement): List<String> = when (element) {
        is JsonObject -> element.keys.toList() + element.values.flatMap { keys(it) }
        is JsonArray -> element.flatMap { keys(it) }
        else -> emptyList()
    }

    private fun array(name: String): JsonArray = root[name] as? JsonArray ?: error("缺少数组段 $name")

    // ---------------- 附录 D 的核心断言 ----------------

    @Test
    fun `内容包不含未回填的手册文本槽位`() {
        assertThat(raw).doesNotContain("[[MANUAL:")
        assertThat(raw).doesNotContain("[[manual:")
        assertThat(raw).doesNotContain("TODO")
    }

    @Test
    fun `内容包不含任何网络地址`() {
        assertThat(raw).doesNotContain("http://")
        assertThat(raw).doesNotContain("https://")
        assertThat(raw).doesNotContain("www.")
    }

    @Test
    fun `内容包不存在商业化或药剂字段`() {
        // 只查 JSON key：知识库正文里「成分表不标剂量」是反面警示，属于合规内容
        val banned = listOf("price", "buy", "dose", "dosage", "purchase", "iap", "payment", "orderId")
        val hits = keys(root).filter { k -> banned.any { k.equals(it, ignoreCase = true) } }
        assertThat(hits).isEmpty()
    }

    @Test
    fun `关键文本字段非空且不过长`() {
        val required = setOf(
            "id", "title", "anchor", "body", "headline", "description",
            "manualHint", "narrative", "passNarrative", "doThisWeek",
            "skipThisWeek", "manualAnchor", "resultText",
        )
        val all = pairs(root)
        val blanks = all.filter { it.first in required && it.second.isBlank() }
            .map { "${it.first} 为空" }
        val tooLong = all.filter { it.second.length > 4000 }
            .map { "${it.first} 超长(${it.second.length})" }
        assertThat(blanks + tooLong).isEmpty()
    }

    @Test
    fun `id与anchor使用点分小写命名`() {
        val legal = Regex("^[a-z0-9_.-]+$")
        val illegal = pairs(root)
            .filter { it.first in setOf("id", "anchor", "manualAnchor", "ruleId") }
            .filterNot { legal.matches(it.second) }
            .map { "${it.first}=${it.second}" }
        assertThat(illegal).isEmpty()
    }

    @Test
    fun `事件插图资源名可被Resources动态查找`() {
        val legal = Regex("^event_[a-z0-9_]+$")
        val names = array("events").map { it as JsonObject }
            .map { it["illustration"] as JsonPrimitive }
            .map { it.content }
        assertThat(names).isNotEmpty()
        assertThat(names.filterNot { legal.matches(it) }).isEmpty()
    }

    @Test
    fun `任务与事件的数值都在合理范围内`() {
        array("tasks").map { it as JsonObject }.forEach { task ->
            val erosionMilli = (task["erosionMilli"] as JsonPrimitive).content.toInt()
            val stones = (task["stones"] as JsonPrimitive).content.toInt()
            assertThat(erosionMilli).isIn(-20_000..20_000)
            assertThat(stones).isAtLeast(0)
            assertThat(stones).isAtMost(10)
        }
        array("events").map { it as JsonObject }.forEach { event ->
            val options = event["options"] as JsonArray
            assertThat(options.size).isAtLeast(2)
            options.map { it as JsonObject }.forEach { option ->
                val deltas = option["deltas"] as JsonObject
                deltas.values.map { (it as JsonPrimitive).content.toInt() }.forEach { points ->
                    assertThat(points).isIn(-10..10)
                }
            }
        }
    }

    @Test
    fun `事件冷却与建议规则字段合法`() {
        array("events").map { it as JsonObject }.forEach { event ->
            val gap = (event["minGapDays"] as JsonPrimitive).content.toInt()
            assertThat(gap).isAtLeast(1)
            assertThat(gap).isAtMost(60)
        }
        val metrics = setOf(
            "SLEEP_HOURS", "SLEEP_ONSET", "CAFFEINE_CUPS", "ALCOHOL_TIMES", "WAIST_CM",
            "STRENGTH_RATING", "MOOD_STABILITY", "DAYTIME_ENERGY",
            "SKIN_CONDITION", "HAIR_CONDITION",
        )
        array("suggestionRules").map { it as JsonObject }.forEach { rule ->
            val role = (rule["role"] as JsonPrimitive).content
            val metric = rule["metric"] as JsonPrimitive?
            if (role == "STANDARD") {
                assertThat(metric).isNotNull()
                assertThat(metric!!.content).isIn(metrics)
            } else {
                assertThat(metric).isNull()
            }
            assertThat((rule["baseScore"] as? JsonPrimitive)?.content?.toInt() ?: 0).isAtLeast(0)
        }
    }

    @Test
    fun `顶层段落固定且都为数组`() {
        val expected = setOf(
            "version", "tasks", "events", "levels", "achievements",
            "knowledge", "exercises", "suggestionRules",
        )
        assertThat(root.keys).containsExactlyElementsIn(expected)
        expected.minus("version").forEach { assertThat(root[it]).isInstanceOf(JsonArray::class.java) }
    }
}
