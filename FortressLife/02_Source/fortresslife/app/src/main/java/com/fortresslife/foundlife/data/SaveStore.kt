package com.fortresslife.foundlife.data

import android.content.Context
import android.util.Log
import com.fortresslife.foundlife.core.time.SystemTimeSource
import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.reconciled
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32

/**
 * 存档仓库：单文件 JSON + 原子写 + CRC 诊断 + 三代备份 + schema 迁移。
 *
 * 写入顺序（任一步骤被杀都不会损坏已有存档）：
 *   1. 序列化 → save.tmp
 *   2. tmp.getFD().sync() 落盘
 *   3. save.json → save.bak.1，bak.1 → bak.2，bak.2 → bak.3（三代轮转）
 *   4. save.tmp → save.json（rename 是原子的）
 *
 * 读取顺序：主档 / tmp 残留取较新者 → bak.1 → bak.2 → bak.3 → 旧版 save.bak → corrupted。
 * 绝不「检测到损坏就静默清空」——那是最容易丢档的实现。
 *
 * v2.0 修复：
 * - schemaVersion 从「只写不读」升级为真正的迁移入口（见 [SaveMigration]），
 *   并且拒绝来自更高版本的存档；
 * - 备份从 1 代扩到 3 代，避免「主档写坏 + 下一写把坏主档覆盖 bak」导致两份全坏；
 * - tmp 残留不再无条件删除：若它比主档更新，先恢复再清理（v1.0 会静默丢一版进度）；
 * - CRC 仍只作诊断（项目允许手改导出 JSON 造测试数据），但结果会通过
 *   [LoadResult.checksumMismatch] 暴露给调用方，不再只是一行日志。
 *
 * @param nowProvider 可信游戏时间源。v1.0 的 savedAt 直接用系统墙钟，
 *        时间被篡改时会出现「游戏用冻结日期、文件用真实日期」的分裂。
 */
class SaveStore(
    private val context: Context,
    private val nowProvider: () -> Long = { SystemTimeSource.wallMillis() },
) {

    private val dir: File get() = File(context.filesDir, "save").apply { mkdirs() }
    private val mainFile: File get() = File(dir, "save.json")
    private val tmpFile: File get() = File(dir, "save.tmp")
    private val legacyBackup: File get() = File(dir, "save.bak")
    private val generations: List<File>
        get() = (1..BACKUP_GENERATIONS).map { File(dir, "save.bak.$it") }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
        allowStructuredMapKeys = true
    }

    @Serializable
    private data class Envelope(
        val format: String = "FortressLife.Save",
        val schemaVersion: Int,
        val savedAt: Long,
        val checksum: String,
        val save: GameSave,
    )

    data class LoadResult(
        val save: GameSave?,
        val corrupted: Boolean = false,
        val usedBackup: Boolean = false,
        val message: String? = null,
        /** v2.0：非 null 表示本次读取把老档升级了 */
        val migratedFrom: Int? = null,
        /** v2.0：CRC 不匹配（只诊断，不拒读） */
        val checksumMismatch: Boolean = false,
        /** 信封上的物理写入时间，用于比较 tmp 残留与主档谁更新 */
        val savedAt: Long = 0L,
    )

    fun exists(): Boolean =
        mainFile.exists() || legacyBackup.exists() || generations.any { it.exists() }

    fun load(): LoadResult {
        // tmp 可能是上次进程死在 rename 之前留下的「更新一版」，先尝试解析
        val fromTmp = tmpFile.takeIf { it.exists() }?.let { readFile(it, allowRewrite = false) }
        val primary = readFile(mainFile, allowRewrite = true)

        val candidates = listOfNotNull(primary, fromTmp)
        if (candidates.isNotEmpty()) {
            // 比较信封的 savedAt（GameSave.lastSavedAt 是建档时间，从不更新）
            val best = candidates.maxByOrNull { it.savedAt }!!
            // 若 tmp 更新，先把它正式落盘，避免下次启动又被当成残留
            if (best === fromTmp && best.save != null) {
                save(best.save)
            }
            runCatching { if (tmpFile.exists()) tmpFile.delete() }
            val usedTmpOnly = primary == null && fromTmp != null
            return best.copy(
                usedBackup = usedTmpOnly,
                message = best.message
                    ?: if (usedTmpOnly) "主存档缺失，已从上次写入残留恢复" else null,
            )
        }

        // 依次回退三代备份，最后兼容 v1 的 save.bak
        (generations + legacyBackup).forEachIndexed { index, file ->
            val recovered = readFile(file, allowRewrite = false) ?: return@forEachIndexed
            return recovered.copy(
                usedBackup = true,
                message = "主存档校验失败，已回退到第 ${index + 1} 代备份",
            )
        }

        return if (exists()) {
            LoadResult(save = null, corrupted = true, message = "存档文件存在但无法解析")
        } else {
            LoadResult(save = null)
        }
    }

    private fun readFile(file: File, allowRewrite: Boolean): LoadResult? {
        if (!file.exists()) return null
        return runCatching {
            val text = file.readText()
            val outcome = SaveMigration.decode(text, json, nowProvider())

            // CRC 只作诊断：手改导出 JSON 是本项目官方的构造测试数据手段，
            // 因为编码细节差异把好档判死会导致整档丢失，代价远大于收益。
            val envelope = runCatching {
                json.decodeFromString(Envelope.serializer(), text)
            }.getOrNull()
            val mismatch = envelope?.let {
                val actual = crc(json.encodeToString(GameSave.serializer(), it.save))
                !actual.equals(it.checksum, ignoreCase = true)
            } ?: false
            if (mismatch) {
                Log.w(TAG, "${file.name} CRC 不匹配（可能被手工编辑过）")
            }

            // 老档迁移后立即原子写回，避免每次启动重复迁移、CRC 持续报警
            if (allowRewrite && outcome.needsRewrite && !save(outcome.save)) {
                Log.w(TAG, "迁移回写失败，下次启动会再次尝试")
            }

            LoadResult(
                save = outcome.save.reconciled(),
                message = outcome.notes.firstOrNull(),
                migratedFrom = outcome.declaredVersion.takeIf { outcome.needsRewrite },
                checksumMismatch = mismatch,
                savedAt = envelope?.savedAt ?: 0L,
            )
        }.getOrElse {
            Log.w(TAG, "解析 ${file.name} 失败", it)
            null
        }
    }

    fun save(save: GameSave): Boolean = runCatching {
        val payload = json.encodeToString(GameSave.serializer(), save)
        val envelope = Envelope(
            schemaVersion = save.schemaVersion,
            savedAt = nowProvider(),
            checksum = crc(payload),
            save = save,
        )
        val text = json.encodeToString(Envelope.serializer(), envelope)

        FileOutputStream(tmpFile).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
            out.fd.sync()
        }
        rotateBackups()
        val ok = tmpFile.renameTo(mainFile)
        if (!ok) {
            // rename 失败（极少数文件系统）时退化为直接覆盖
            mainFile.writeText(text)
            tmpFile.delete()
        }
        true
    }.getOrElse {
        Log.e(TAG, "写存档失败", it)
        false
    }

    /** 三代轮转：bak.2→bak.3，bak.1→bak.2，主档→bak.1 */
    private fun rotateBackups() {
        val files = generations
        for (i in files.size - 1 downTo 1) {
            val newer = files[i - 1]
            if (newer.exists()) newer.copyTo(files[i], overwrite = true)
        }
        if (mainFile.exists()) mainFile.copyTo(files[0], overwrite = true)
    }

    fun clearAll() {
        dir.listFiles()?.forEach { runCatching { it.delete() } }
    }

    fun rawJson(): String? = runCatching { mainFile.takeIf { it.exists() }?.readText() }.getOrNull()

    /** 导入：解析文本（支持信封或裸 GameSave），自动迁移老版本，失败返回原因 */
    fun parseImported(text: String): Result<GameSave> = runCatching {
        require(text.length.toLong() <= Balance.MAX_BACKUP_BYTES) { "文件超过 8MB，可能不是本作存档" }
        val save = SaveMigration.decode(text, json, nowProvider()).save
        require(save.zones.isNotEmpty()) { "存档缺少堡垒分区数据" }
        require(save.levels.levels.isNotEmpty()) { "存档缺少关卡进度" }
        save.reconciled()
    }

    private fun crc(text: String): String {
        val c = CRC32()
        c.update(text.toByteArray(Charsets.UTF_8))
        return c.value.toString(16).padStart(8, '0')
    }

    companion object {
        private const val TAG = "SaveStore"
        const val BACKUP_GENERATIONS = 3
    }
}
