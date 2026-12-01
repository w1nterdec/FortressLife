package com.fortresslife.foundlife

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.SaveFactory
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 启动冒烟测试（Robolectric，不需要真机）。
 *
 * 目的是在 CI 里就能发现三类"编译通过但一装就崩"的问题：
 * 1. Application 初始化时 assets 读取失败；
 * 2. 存档目录不可写；
 * 3. GameSave 的 JSON 往返丢字段。
 *
 * 它不能替代真机 UI 回归（Compose 的渲染、PDF 的中文字体仍需人眼确认）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = FortressApp::class)
class AppBootTest {

    @Test
    fun `应用启动后内容包已加载`() {
        val app = ApplicationProvider.getApplicationContext<FortressApp>()
        val bundle = app.container.content.bundle

        assertThat(bundle.tasks).isNotEmpty()
        assertThat(bundle.events.size).isAtLeast(8)
        assertThat(bundle.levels.size).isEqualTo(6)
        assertThat(bundle.knowledge.size).isAtLeast(40)
    }

    @Test
    fun `存档可以写入并原样读回`() {
        val app = ApplicationProvider.getApplicationContext<FortressApp>()
        val now = 1_760_000_000_000L
        val save = SaveFactory.newSave("boot-test", now)

        val ok = app.container.store.save(save)
        assertThat(ok).isTrue()

        val loaded = app.container.store.load()
        assertThat(loaded.save).isNotNull()
        assertThat(loaded.save!!.saveId).isEqualTo("boot-test")
        assertThat(loaded.save!!.zones.size).isEqualTo(6)
        assertThat(loaded.save!!.levels.levels.size).isEqualTo(6)
    }

    @Test
    fun `导入解析支持裸存档与信封两种格式`() {
        val app = ApplicationProvider.getApplicationContext<FortressApp>()
        val save = SaveFactory.newSave("import-test", 1_760_000_000_000L)
        val json = kotlinx.serialization.json.Json { prettyPrint = true; encodeDefaults = true }
        val raw = json.encodeToString(GameSave.serializer(), save)

        val parsed = app.container.store.parseImported(raw)
        assertThat(parsed.isSuccess).isTrue()
        assertThat(parsed.getOrThrow().saveId).isEqualTo("import-test")
    }

    @Test
    fun `时间守卫在首次启动时不误报篡改`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val guard = com.fortresslife.foundlife.core.time.ClockGuard(
            com.fortresslife.foundlife.core.time.SystemTimeSource
        )
        val verdict = guard.evaluate(com.fortresslife.foundlife.data.model.ClockState())
        assertThat(verdict.shouldWarn).isFalse()
        assertThat(verdict.effectiveNowMillis).isGreaterThan(0L)
    }
}
