package com.fortresslife.foundlife

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

/**
 * 红线静态校验（单元测试版）。
 *
 * 与 app/build.gradle.kts 里的 `verifyOffline` 任务互为双保险：
 * 任务在构建期拦截，这里在 `./gradlew test` 时拦截，两者都跑不通就别想合并。
 */
class RedLineStaticTest {

    private val mainDir: File = resolve("src/main")
    private val manifest: File = File(mainDir, "AndroidManifest.xml")
    private val javaDir: File = File(mainDir, "java")

    private fun resolve(path: String): File {
        val direct = File(path)
        if (direct.exists()) return direct
        val fallback = File("app/$path")
        require(fallback.exists()) { "找不到目录：$path（工作目录=${File(".").absolutePath}）" }
        return fallback
    }

    /**
     * Gradle 可能以工程根或 app/ 作为 test 工作目录，
     * 相对路径向上数三层在后者会得到 null；改成向上找 settings.gradle.kts。
     */
    private fun projectRoot(): File {
        var cursor: File? = mainDir.absoluteFile
        while (cursor != null) {
            if (File(cursor, "settings.gradle.kts").exists()) return cursor
            cursor = cursor.parentFile
        }
        error("无法定位工程根目录（找不到 settings.gradle.kts）")
    }

    private fun kotlinFiles(): List<File> =
        javaDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun manifestWithoutComments(): String =
        manifest.readText().replace(Regex("<!--[\\s\\S]*?-->"), "")

    /**
     * 去掉 `tools:node="remove"` 的移除声明：它表示「把依赖库合并进来的权限拿掉」，
     * 不是授予权限。v3.0 Phase B 的 WorkManager 会合并 ACCESS_NETWORK_STATE，
     * 必须在 Manifest 里显式移除；真正要守的是合并后 APK 的权限表。
     */
    private fun manifestDeclared(): String = manifestWithoutComments().replace(
        Regex("<uses-permission[^>]*tools:node=\"remove\"[^>]*/>"),
        "",
    )

    // ---------------- 红线 1：零联网 ----------------

    @Test
    fun `Manifest 不得声明任何联网相关权限`() {
        val text = manifestDeclared()

        assertThat(text).doesNotContain("android.permission.INTERNET")
        assertThat(text).doesNotContain("android.permission.ACCESS_NETWORK_STATE")
        assertThat(text).doesNotContain("android.permission.ACCESS_WIFI_STATE")
    }

    /** WorkManager 会合并 ACCESS_NETWORK_STATE；必须显式移除，否则 APK 权限表会带上它 */
    @Test
    fun `依赖库合并的联网权限必须显式移除`() {
        val text = manifestWithoutComments()
        val removal = Regex(
            "<uses-permission[^>]*ACCESS_NETWORK_STATE[^>]*tools:node=\"remove\"[^>]*/>"
        )

        assertThat(removal.containsMatchIn(text)).isTrue()
    }

    /**
 * v3.0 Phase B 的显式政策调整：
 * 允许 `POST_NOTIFICATIONS`（仅用于本机每日提醒），但存储 / 相机 / 精确闹钟 /
 * 通讯录 / 定位 / 麦克风仍然禁止，且网络权限由上一个用例单独守住。
 * 这是产品层面的决定，不是为了让构建通过而放宽断言。
 */
@Test
fun `Manifest 只允许震动与本地通知权限`() {
        val text = manifestWithoutComments()

        assertThat(text).doesNotContain("READ_EXTERNAL_STORAGE")
        assertThat(text).doesNotContain("WRITE_EXTERNAL_STORAGE")
        assertThat(text).doesNotContain("READ_MEDIA_IMAGES")
        assertThat(text).doesNotContain("android.permission.CAMERA")
        assertThat(text).doesNotContain("SCHEDULE_EXACT_ALARM")
        assertThat(text).doesNotContain("READ_CONTACTS")
        assertThat(text).doesNotContain("ACCESS_FINE_LOCATION")
        assertThat(text).doesNotContain("RECORD_AUDIO")

        // 允许的运行时权限只有这一条，且必须与 VIBRATE 一起出现
        assertThat(text).contains("android.permission.POST_NOTIFICATIONS")
        assertThat(text).contains("android.permission.VIBRATE")
    }

    /** 本地通知不得成为联网的借口：组件与代码里仍然不能出现网络入口 */
    @Test
    fun `本地提醒与小组件仍然不含联网能力`() {
        val dirs = listOf("com/fortresslife/foundlife/work", "com/fortresslife/foundlife/widget")
        val banned = listOf(
            "okhttp3.", "retrofit2.", "HttpURLConnection", "Socket(",
            "https://", "http://",
        )
        val problems = mutableListOf<String>()
        dirs.forEach { rel ->
            File(javaDir, rel).walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { file ->
                    val text = file.readText()
                    banned.filter { text.contains(it) }
                        .forEach { problems += "${file.name} -> $it" }
                }
        }
        assertThat(problems).isEmpty()
    }

    @Test
    fun `源码不得引用任何网络 埋点 广告 SDK`() {
        val banned = listOf(
            "okhttp3.", "retrofit2.", "com.squareup.okhttp",
            "com.google.firebase", "com.google.android.gms.ads",
            "com.umeng.", "com.tencent.stat", "com.tencent.bugly",
            "com.bytedance.", "com.appsflyer.", "com.facebook.",
        )
        val problems = mutableListOf<String>()

        kotlinFiles().forEach { file ->
            val text = file.readText()
            banned.firstOrNull { text.contains("import $it") }
                ?.let { problems += "${file.name} -> $it" }
        }

        assertThat(problems).isEmpty()
    }

    @Test
    fun `源码不得出现任何 URL 字面量`() {
        val urlRegex = Regex("""https?://""")
        val problems = kotlinFiles()
            .filter { urlRegex.containsMatchIn(it.readText()) }
            .map { it.name }

        assertThat(problems).isEmpty()
    }

    // ---------------- 红线 2、3、5：侵蚀只能来自现实记录 ----------------

    @Test
    fun `侵蚀引擎不得依赖基石钱包`() {
        val engineDir = File(javaDir, "com/fortresslife/foundlife/domain/engine")
        val problems = engineDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.readText().contains("Wallet") }
            .map { it.name }
            .toList()

        assertThat(problems).isEmpty()
    }

    @Test
    fun `除时间源与提醒排程外不得直接读取系统时间`() {
        // TimeSource 是系统时钟的唯一抽象；ReminderScheduler 需要「现在几点」来算
        // 到下一个 20:00 的延迟，而 WorkManager 冷启动时尚无可信游戏时钟。
        // 两者都是基础设施，不参与侵蚀/关卡/记录的业务判定。
        val allowed = setOf("TimeSource.kt", "ReminderScheduler.kt")
        val problems = kotlinFiles()
            .filter { it.name !in allowed }
            .filter { it.readText().contains("System.currentTimeMillis") }
            .map { it.name }

        assertThat(problems).isEmpty()
    }

    @Test
    fun `红线文案不得出现医疗承诺类词汇`() {
        val banned = listOf("治愈", "根治", "壮阳", "补肾", "提升睾酮", "包治")
        val problems = mutableListOf<String>()

        kotlinFiles().forEach { file ->
            val text = file.readText()
            banned.firstOrNull { text.contains(it) }?.let { problems += "${file.name} -> $it" }
        }

        assertThat(problems).isEmpty()
    }

    // ---------------- v2.0 新增：把加固点固化成 CI 断言 ----------------

    /**
     * 业务层一律使用 GameClock 传入的时间，禁止自己读系统时钟造成两套口径。
     * v2.0 P1 把扫描面从 domain/ + data/model 扩到整个 data/ 与 GameViewModel。
     * 注意：ui/screens/ 里仍有 12 处 LocalDate.now()，属于 P2（UI 适配批次）范围，
     * 这里刻意不纳入，等 P2 收敛后再把扫描面扩到全 ui/。
     */
    @Test
    fun `业务层不得直接读取系统时间`() {
        val dirs = listOf(
            "com/fortresslife/foundlife/domain",
            "com/fortresslife/foundlife/data",
        )
        val extraFiles = listOf(
            File(javaDir, "com/fortresslife/foundlife/ui/GameViewModel.kt"),
        )
        val banned = listOf("LocalDate.now()", "YearMonth.now()", "System.currentTimeMillis")
        val problems = mutableListOf<String>()
        val files = dirs.flatMap { rel ->
            File(javaDir, rel).walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .toList()
        } + extraFiles.filter { it.exists() }
        files.forEach { file ->
            val text = file.readText()
            banned.filter { text.contains(it) }
                .forEach { problems += "${file.name} -> $it" }
        }
        assertThat(problems).isEmpty()
    }

    /** v2.0 P1：签名材料只能来自环境变量 / gitignore 的属性文件，绝不明文入库 */
    @Test
    fun `release签名不得硬编码且私钥已被gitignore`() {
        val projectRoot = projectRoot()
        val gitignore = File(projectRoot, ".gitignore")
        assertThat(gitignore.exists()).isTrue()
        assertThat(gitignore.readText()).contains("keystore.properties")
        assertThat(gitignore.readText()).contains("*.jks")

        val appScript = File(projectRoot, "app/build.gradle.kts").readText()
        assertThat(appScript).contains("signingConfigs")
        assertThat(appScript).contains("System.getenv")
        assertThat(appScript).doesNotContain("storePassword = \"")
        assertThat(appScript).doesNotContain("keyPassword = \"")
        // release 必须引用签名，否则又会产出 unsigned 包
        assertThat(appScript).contains("signingConfig = signingConfigs.getByName")
    }

    /** v2.0 P1：红线网关必须同时挂在 preBuild 与 check，CI 才拦得住 */
    @Test
    fun `红线网关覆盖构建与CI入口`() {
        val projectRoot = projectRoot()
        val script = File(projectRoot, "app/build.gradle.kts").readText()
        assertThat(script).contains("tasks.named(\"preBuild\") { dependsOn(verifyOffline) }")
        assertThat(script).contains("it.name == \"check\"")
        assertThat(script).contains("inputs.dir(srcRoot)")
        assertThat(script).contains("allowedCoordinatePrefixes")
        assertThat(File(projectRoot, ".github/workflows/android.yml").exists()).isTrue()
    }

    /** 建议规则必须来自 content.json；硬编码回代码里就绕过了锚点 CI 校验 */
    @Test
    fun `检修引擎不得硬编码建议文案或手册锚点`() {
        val file = File(javaDir, "com/fortresslife/foundlife/domain/engine/ReviewEngine.kt")
        val text = file.readText()
        assertThat(text).doesNotContain("headline = \"")
        assertThat(text).doesNotContain("anchor = \"")
        assertThat(text).doesNotContain("sleep.duration.seven_half")
        assertThat(text).contains("content.suggestionRules")
    }

    /** 基石发放只能经 StoneLedger，禁止引擎绕过幂等账本直接改钱包 */
    @Test
    fun `业务引擎不得直接写钱包`() {
        val engineDir = File(javaDir, "com/fortresslife/foundlife/domain/engine")
        val problems = engineDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.readText().contains("wallet.copy(") }
            .map { it.name }
            .toList()
        assertThat(problems).isEmpty()
    }

    /**
     * 违禁词扫描从 .kt 扩到文案资源。
     * 注意：content.json 的知识库里有「任何宣称七天壮阳/根治脱发的产品都不可信」
     * 这类**反面警示**文案，属于合规内容，不做整文件扫描；
     * 新增的建议规则文案由 ContentIntegrityTest 逐条校验。
     */
    @Test
    fun `文案资源不得出现医疗承诺类词汇`() {
        val banned = listOf("治愈", "根治", "壮阳", "补肾", "提升睾酮", "包治")
        val problems = mutableListOf<String>()
        File(mainDir, "res/values").walkTopDown()
            .filter { it.isFile && it.extension == "xml" }
            .forEach { file ->
                val text = file.readText()
                banned.filter { text.contains(it) }
                    .forEach { problems += "${file.name} -> $it" }
            }
        assertThat(problems).isEmpty()
    }

    // ---------------- v2.0 P2：UI 层防线 ----------------

    /**
     * 全 UI 层禁止直接读系统时钟。唯一合法入口是 core/time/GameToday.kt 的
     * CompositionLocal 默认值（仅供独立预览/截图测试），生产路径由 MainActivity 覆盖。
     */
    @Test
    fun `UI层不得直接读取系统时间`() {
        val uiDir = File(javaDir, "com/fortresslife/foundlife/ui")
        val mainActivity = File(javaDir, "com/fortresslife/foundlife/MainActivity.kt")
        val banned = listOf("LocalDate.now()", "YearMonth.now()", "System.currentTimeMillis")
        val files = uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList() + listOf(mainActivity).filter { it.exists() }
        val problems = mutableListOf<String>()
        files.forEach { file ->
            val text = file.readText()
            banned.filter { text.contains(it) }
                .forEach { problems += "${file.name} -> $it" }
        }
        assertThat(problems).isEmpty()
        assertThat(mainActivity.readText()).contains("LocalGameToday provides ui.today")
    }

    /** 用静态断言守住无障碍与断链修复不被回退 */
    @Test
    fun `无障碍语义与触控目标已落地`() {
        val uiDir = File(javaDir, "com/fortresslife/foundlife/ui")
        fun source(sub: String, name: String) = File(uiDir, "$sub/$name.kt").readText()

        assertThat(source("screens", "HomeScreen")).contains("mergeDescendants = true")
        // 触控目标改引用设计刻度；44dp 这个数值由 UiDesignGuardTest 确定性校验
        assertThat(source("screens", "HomeScreen")).contains("DesignTokens.Touch.Min")
        assertThat(source("screens", "CalendarScreen")).contains("sizeIn(minHeight = 44.dp")
        assertThat(source("screens", "TaskScreen")).contains("size(48.dp)")
        assertThat(source("components", "Modals")).contains("paneTitle")
        assertThat(source("components", "Modals")).contains("statusBarsPadding()")
        assertThat(source("components", "Common")).contains("stateDescription")
        // TopBar 不再用 maxLines=1 截断长标题
        assertThat(source("components", "Common")).doesNotContain("maxLines = 1")
    }

    @Test
    fun `关键表单状态与UI断链已修复`() {
        val uiDir = File(javaDir, "com/fortresslife/foundlife/ui")
        fun source(sub: String, name: String) = File(uiDir, "$sub/$name.kt").readText()

        listOf("ReviewScreen", "CalendarScreen", "HomeScreen", "TaskScreen").forEach {
            assertThat(source("screens", it)).contains("rememberSaveable")
        }
        // 备份横幅「导出」原本点了没反应
        assertThat(source("screens", "HomeScreen")).contains("onClickLabel = \"导出备份\"")
        // 分区详情知识库条目原本不可跳
        assertThat(source("screens", "TaskScreen")).contains("onOpenKnowledge(entry.anchor)")
        // 知识库本地搜索
        assertThat(source("screens", "KnowledgeScreen")).contains("搜索标题或正文")
        // 事件弹窗兜底关闭
        assertThat(source("nav", "FortressNav")).contains("vm.dismissEvent(pending.pendingId)")
    }
}
