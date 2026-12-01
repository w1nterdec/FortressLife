package com.fortresslife.foundlife.data.content

import android.content.Context
import android.util.Log

/**
 * 内容仓库：只读，全部来自 APK 内置 assets。
 * 没有网络加载、没有热更新、没有远程配置——飞行模式下与联网时表现完全一致。
 */
class ContentRepository private constructor(val bundle: ContentBundle) {

    companion object {
        private const val TAG = "ContentRepository"

        fun load(context: Context): ContentRepository {
            val bundle = runCatching {
                context.assets.open("content/content.json").use { input ->
                    val text = input.readBytes().toString(Charsets.UTF_8)
                    ContentCodec.decode(text)
                }
            }.getOrElse {
                Log.e(TAG, "内容包加载失败，使用内置兜底", it)
                fallback()
            }
            return ContentRepository(bundle)
        }

        /** 极端兜底：assets 被裁剪时仍保证 App 能启动，只是内容为空 */
        private fun fallback(): ContentBundle = ContentBundle()
    }
}
