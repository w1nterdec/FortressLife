package com.fortresslife.foundlife

import android.app.Application
import com.fortresslife.foundlife.core.time.GameClock
import com.fortresslife.foundlife.core.time.SystemTimeSource
import com.fortresslife.foundlife.data.BackupManager
import com.fortresslife.foundlife.data.PdfExporter
import com.fortresslife.foundlife.data.SaveStore
import com.fortresslife.foundlife.data.content.ContentRepository
import com.fortresslife.foundlife.domain.economy.EconomyEngine
import com.fortresslife.foundlife.domain.engine.AchievementEngine
import com.fortresslife.foundlife.domain.engine.ErosionEngine
import com.fortresslife.foundlife.domain.engine.EventEngine
import com.fortresslife.foundlife.domain.engine.InsightEngine
import com.fortresslife.foundlife.domain.engine.LevelEngine
import com.fortresslife.foundlife.domain.engine.RedLightMachine
import com.fortresslife.foundlife.domain.engine.ReviewEngine
import com.fortresslife.foundlife.domain.engine.SettlementEngine
import com.fortresslife.foundlife.domain.engine.TaskEngine
import com.fortresslife.foundlife.domain.engine.TrainingEngine

/**
 * 应用入口。
 *
 * 只做三件事，且全部是本地操作：
 * 1. 构建依赖容器（手写 ServiceLocator，不引入 DI 框架）；
 * 2. 读取内置内容包（assets，只读）；
 * 3. 建立私有存档目录。
 *
 * 没有初始化任何统计/广告/推送 SDK —— 它们不在依赖里，
 * 而且 Manifest 没有 INTERNET 权限，进程在 Linux 层就拿不到网络 socket。
 */
class FortressApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(app: Application) {

    val content: ContentRepository = ContentRepository.load(app)
    val clock = GameClock(SystemTimeSource)
    // v2.0：savedAt 使用可信游戏时间，避免时间篡改时「游戏日期 / 文件日期」两套口径
    val store = SaveStore(app, clock::now)
    val backup = BackupManager(app, store)
    val pdf = PdfExporter(app)

    val erosion = ErosionEngine()
    val taskEngine = TaskEngine(content.bundle, erosion)
    val levelEngine = LevelEngine(content.bundle, taskEngine)
    val eventEngine = EventEngine(content.bundle, erosion)
    val reviewEngine = ReviewEngine(content.bundle, erosion)
    val trainingEngine = TrainingEngine(content.bundle, erosion)
    val settlementEngine = SettlementEngine(erosion)
    val insightEngine = InsightEngine()
    val achievementEngine = AchievementEngine(content.bundle)
    val economyEngine = EconomyEngine()
    val redLightMachine = RedLightMachine(erosion)

    init {
        java.io.File(app.filesDir, "save").mkdirs()
    }
}
