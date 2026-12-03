package com.fortresslife.foundlife.data

import android.content.Context
import android.net.Uri
import com.fortresslife.foundlife.data.model.GameSave
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

/**
 * 存档备份 / 恢复。
 *
 * 全程走 SAF（Storage Access Framework），因此**不需要任何存储权限**：
 * 用户自己在系统文件选择器里选位置，App 只拿到一个临时可写的 Uri。
 *
 * 导出格式就是裸 GameSave JSON（不是二进制、不加密）——用户可以用任何文本编辑器打开检查，
 * 这也符合"你的数据属于你"的产品立场。
 */
class BackupManager(
    private val context: Context,
    private val store: SaveStore,
) {

    private val pretty = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun exportTo(uri: Uri, save: GameSave): Result<Long> = runCatching {
        val payload = pretty.encodeToString(GameSave.serializer(), save)
        // 校验一次自身可解析，避免导出坏档
        store.parseImported(payload).getOrThrow()
        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(payload.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: error("无法写入所选位置")
        payload.toByteArray(Charsets.UTF_8).size.toLong()
    }

    fun importFrom(uri: Uri): Result<GameSave> = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("无法读取所选文件")
        require(bytes.size <= 8 * 1024 * 1024) { "文件超过 8MB，可能不是本作存档" }
        val text = String(bytes, Charsets.UTF_8)
        store.parseImported(text).getOrThrow()
    }

    /**
     * v2.0 P1：日期改为必填。调用方必须传游戏时钟口径的逻辑日，
     * 不能让文件名偷偷用系统墙钟——时间被篡改时会出现「游戏冻结日期 /
     * 导出文件真实日期」两套口径。
     */
    fun suggestedFileName(prefix: String, ext: String, date: LocalDate): String =
        "fortresslife-$prefix-${date}.$ext"

    /**
     * 清除全部本地数据。
     * 只删除 App 私有目录下的存档文件，不动系统相册里的任何图片
     * （本作只保存 Uri 索引，图片本体始终属于用户相册）。
     */
    fun clearEverything(): Boolean = runCatching {
        store.clearAll()
        true
    }.getOrDefault(false)
}
