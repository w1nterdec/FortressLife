package com.fortresslife.foundlife.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.SaveFactory
import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 存档备份代际与断电恢复回归（v2.0，Robolectric）。
 *
 * v1.0 只有 1 代 save.bak，且启动时无条件删除 save.tmp：
 * 一次写盘被杀可能让主档与 bak 同时损坏，或静默丢掉最新一版进度。
 */
@RunWith(RobolectricTestRunner::class)
// Robolectric 4.13 最高支持 SDK 34，不显式指定会按 targetSdk 35 启动而直接初始化失败
@Config(sdk = [34])
class SaveStoreBackupTest {

    private val now = 1_760_000_000_000L
    private lateinit var store: SaveStore
    private lateinit var dir: File

    private val codec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
        allowStructuredMapKeys = true
    }

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        dir = File(app.filesDir, "save")
        dir.listFiles()?.forEach { it.delete() }
        store = SaveStore(app) { now }
    }

    private fun save(id: String) = SaveFactory.newSave(id, now)

    private fun readId(file: File): String =
        codec.parseToJsonElement(file.readText()).jsonObject
            .let { it["save"]?.jsonObject ?: it }["saveId"]
            .toString().trim('"')

    @Test
    fun `连续写入保留三代备份且顺序正确`() {
        repeat(4) { i -> assertThat(store.save(save("v$i"))).isTrue() }

        assertThat(readId(File(dir, "save.json"))).isEqualTo("v3")
        assertThat(readId(File(dir, "save.bak.1"))).isEqualTo("v2")
        assertThat(readId(File(dir, "save.bak.2"))).isEqualTo("v1")
        assertThat(readId(File(dir, "save.bak.3"))).isEqualTo("v0")
    }

    @Test
    fun `主档损坏时回退到最近一代备份`() {
        store.save(save("first"))
        store.save(save("second"))
        File(dir, "save.json").writeText("{ this is not json")

        val loaded = store.load()

        assertThat(loaded.save).isNotNull()
        assertThat(loaded.usedBackup).isTrue()
        assertThat(loaded.save!!.saveId).isEqualTo("first")
    }

    @Test
    fun `tmp残留比主档新时优先恢复并正式落盘`() {
        store.save(save("older"))
        val newer = save("from-tmp")
        val envelope = buildJsonObject {
            put("format", JsonPrimitive("FortressLife.Save"))
            put("schemaVersion", JsonPrimitive(2))
            put("savedAt", JsonPrimitive(now + 10_000L))
            put("checksum", JsonPrimitive("00000000"))
            put("save", codec.parseToJsonElement(codec.encodeToString(GameSave.serializer(), newer)))
        }
        File(dir, "save.tmp").writeText(envelope.toString())

        val loaded = store.load()

        assertThat(loaded.save?.saveId).isEqualTo("from-tmp")
        assertThat(File(dir, "save.tmp").exists()).isFalse()
        // 再读一次仍应是恢复后的版本（已经写回主档）
        assertThat(store.load().save?.saveId).isEqualTo("from-tmp")
    }

    @Test
    fun `v1老档读取后自动回写到当前版本`() {
        val legacy = save("legacy-v1")
        val map = codec.parseToJsonElement(
            codec.encodeToString(GameSave.serializer(), legacy)
        ).jsonObject.toMutableMap()
        map["schemaVersion"] = JsonPrimitive(1)
        map.remove("stoneGrants")
        File(dir, "save.json").writeText(
            buildJsonObject {
                put("format", JsonPrimitive("FortressLife.Save"))
                put("schemaVersion", JsonPrimitive(1))
                put("savedAt", JsonPrimitive(now))
                put("checksum", JsonPrimitive("00000000"))
                put("save", JsonObject(map))
            }.toString()
        )

        val loaded = store.load()

        assertThat(loaded.save?.schemaVersion)
            .isEqualTo(com.fortresslife.foundlife.data.model.Balance.SCHEMA_VERSION)
        assertThat(loaded.migratedFrom).isEqualTo(1)
        assertThat(loaded.save!!.audit.any { it.type == "MIGRATION" }).isTrue()
        // 回写后不再重复迁移
        assertThat(store.load().migratedFrom).isNull()
    }
}
