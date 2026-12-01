# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 项目概览

「筑基人生 FortressLife」是一款**单机离线**的现实健康习惯养成 Android App。包名 `com.fortresslife.foundlife`，Kotlin 2.0 + Jetpack Compose，minSdk 26 / targetSdk 35，单模块 `:app`，无 DI 框架（`FortressApp.AppContainer` 手写 ServiceLocator）。

当前源码为 v3.0 Phase B：Phase A 的极简数据视觉样板 + schema v3（自建任务 / 数量型 / 周频次）、最近 7 天补记、周报趋势、WorkManager 本地提醒与 Glance 小组件。交付包根目录是 `D:\health for ad\FortressLife`，含 `01_APK/`、`02_Source/fortresslife/`（本工程）、`03_Screenshots/`、`04_Docs/`。v3 方向、Phase B 交付明细与红线政策调整见 `04_Docs/FortressLife_v3.0_UI改造方向.md` 第九节。

文档口径注意：
- `04_Docs/PROJECT_README.md`、`00_请先读我.txt` 主要描述 v1.0 基线。
- 当前状态以本目录 `README.md` 和 `04_Docs/FortressLife_v2.0_*.md`、`FortressLife_v2.0_B2-B6_视觉与质量收官.md`、`FortressLife_v2.0_打包验收报告.md` 为准。

## 构建与测试

本机可在 Git Bash 中使用一键脚本，它会自动采用工作区的便携工具链（`D:\health for ad\.build-tools\jdk17`、`.build-tools\sdk`），重写 `local.properties`，并把 APK 收集到 `01_APK/`：

```bash
bash build-apk.sh                                  # :app:assembleDebug
bash build-apk.sh :app:testDebugUnitTest           # 跑测试
bash build-apk.sh :app:verifyOffline :app:lintDebug
```

直接用 Gradle（PowerShell）时需先设置 JDK 17 / SDK：

```powershell
$env:JAVA_HOME = "D:\health for ad\.build-tools\jdk17"
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest               # 当前 192 条测试
.\gradlew.bat :app:lintDebug
.\gradlew.bat :app:verifyOffline                   # 红线网关，亦挂在 preBuild / check
```

常用变体：

```powershell
# 单个测试类 / 单个用例
.\gradlew.bat :app:testDebugUnitTest --tests "com.fortresslife.foundlife.domain.engine.ErosionEngineTest"
.\gradlew.bat :app:testDebugUnitTest --tests "*RedLightMachineTest*"

# 截图产物导出目录（默认 build/screenshots）
.\gradlew.bat :app:testDebugUnitTest -PshotDir=.\screenshots

# 仅在有意改动 UI 后重新生成 golden 指纹基线，并提交 app/src/test/resources/golden/*.fp
.\gradlew.bat :app:testDebugUnitTest -PupdateGolden=true
```

关键构建事实：
- JDK 17、compileSdk 35、Gradle wrapper 声明 8.9；本机便携流程会优先复用已缓存的 Gradle 8.13。
- 版本号在 `gradle.properties`（`fortresslife.versionCode/versionName`），可用 `-P` 覆盖。
- debug 包**不带** `.debug` applicationId 后缀，交付包名固定为 `com.fortresslife.foundlife`。
- `assembleRelease` 必须有签名材料（环境变量 `FORTRESSLIFE_KEYSTORE*` 或 gitignore 的 `keystore.properties`），否则 `assertReleaseSigning` 会故意让构建失败；不要提交任何 `.jks`/口令。
- `org.gradle.configuration-cache=false` 是刻意关闭的：`verifyOffline` 的 `doLast` 捕获脚本对象，与配置缓存不兼容。除非先把网关迁到 `buildSrc`，不要打开。
- 生成 APK 后若需要交付副本，用 `build-apk.sh`，它会复制为 `01_APK/FortressLife_v2.0-debug.apk`。

## 架构

### 数据流（单入口）

`GameViewModel` 是唯一的状态与动作入口：

1. 每个动作先用持久化的 `ClockState` 刷新 `GameClock`（拒绝篡改时间）；
2. 修改不可变 `GameSave`（引擎返回新副本）；
3. 跑 `AchievementEngine.evaluate`；
4. `commit` 到 `UiState`（`StateFlow`），并通过 `CONFLATED` channel 异步交给 `SaveStore.save`。

UI 层只读 `vm.state` 并调用 ViewModel 方法；没有 Repository 层之外的网络/后台服务。

### 分层

- `core/time/`：`GameClock`（全局游戏时钟）、`ClockGuard`（`drift = Δwall − Δelapsed` 防篡改）、`TimeSource`、`GameToday`（`LocalGameToday` CompositionLocal）。
- `data/model/GameModels.kt`：全部数据模型、`Balance` 阈值常量、状态机纯函数。**该文件不得 import Android SDK**，以保持纯 JVM 单测。
- `data/content/`：从 `assets/content/content.json` 解码只读内容包（任务/事件/关卡/成就/知识库/检修建议规则）。
- `data/SaveStore.kt`：单文件 JSON 存档，`tmp → fsync → rename` 原子写、CRC 诊断、三代备份 `save.bak.1..3`、`SaveMigration` v1→v2→v3。损坏时按备份逐级回退，**绝不静默清档**。schema v3 新增 `GameSave.customTasks` 与打卡明细的 `actual` / `done` / `backfilled`。
- `data/BackupManager.kt` / `PdfExporter.kt`：SAF 导入导出、平台 `PdfDocument` 自绘 PDF（零第三方 PDF 库）。
- `domain/engine/`：纯业务引擎。`ErosionEngine` 是**全 App 唯一的侵蚀写入口**；`RedLightMachine` 管红灯生命周期；其余为任务、关卡、事件、检修、训练、结算、成就、周报洞察（`InsightEngine`，只读 `dailyRecords` / `zones` / `training` / `events`）。
- `work/ReminderScheduler.kt`：WorkManager 每日 20:00 本地提醒（达标日跳过），不联网、不用精确闹钟。`widget/FortressWidget.kt`：Glance 2×2 / 4×2 只读小组件（今日进度 + 前 3 项基础任务，点击打开 App；不做跨进程写存档）。
- `domain/economy/`：`EconomyEngine` + `StoneLedger`。基石皮肤购买刻意**不 import 任何侵蚀类型**；`StoneLedger` 是唯一基石发放入口。
- `ui/`：`GameViewModel`、`FortressNav.kt`（路由 + 弹窗仲裁，优先级：红灯 > 时间篡改 > 事件）、`screens/`、`components/`（新数据组件在 `components/data/`）、`theme/`（`FortressType` 字体、`DesignTokens`、`FortressPalette` 与主题感知的 `LocalFortressColors`）、`art/Art.kt`（drawable 回落 Canvas 插画）。

### 必须保持的领域不变量

- 红灯（侵蚀 ≥ 80）期间：`TASK_BASELINE` / `TASK_ADVANCED` 增量恒为 0；事件负向减免归零；只有 `MONTHLY_REVIEW`（≤ -8）与 `MEDICAL_FOLLOWUP`（≤ -5）能实质下调；侵蚀有地板 80，防止把红灯刷黄。
- 红灯解除只能走 `RedLightMachine.tryClear`：已读指引 → 已就医 → ≥72h → 侵蚀 < 80 → `RED_CLAMP` 到 79。**它不读任何打卡/基石/道具数据。**
- 侵蚀用整数千分位 + `fractionCarry` 累积，禁止浮点；单次变化默认限幅 -15/+20；同一 `opId` 只生效一次。
- 冻结态（时间篡改）跳过每日结算与关卡推进，但不禁用 App。

### 时间纪律

业务层与 UI 层**禁止直接调用系统时钟**（`System.currentTimeMillis()`、`LocalDate.now()`、`YearMonth.now()` 等）。统一用 `GameClock.now()/today()`；UI 通过 `LocalGameToday` 拿到可信逻辑日（`MainActivity` 提供 `ui.today`）。唯一例外是 `work/ReminderScheduler.kt`：WorkManager 冷启动时没有可信游戏时钟，它只读墙钟计算到下一个 20:00 的延迟，不参与任何业务判定，且已在 `RedLineStaticTest` 单独登记。`ClockGuard` 的冻结/追赶规则是产品红线，改动前先读 `FortressLife_v2.0_P0_变更说明.md` 并补 `ClockGuardV2Test`。

### 内容驱动

所有任务、事件、关卡、成就、知识库条目与 12 条检修建议规则都在 `assets/content/content.json`。每条任务/事件/建议的 `manualAnchor` 必须命中知识库锚点；`ContentIntegrityTest`、`ContentSchemaTest` 会逐条断言。改内容后必须跑测试，不要绕过或放宽断言。

### UI 约定

- 新界面遵循「极简数据」：中性底 + `LocalFortressColors` 主题色，发丝线代替卡片，主界面不写解释性长文案；旧页面暂用 `FortressPalette`。底栏固定「今日 / 记录 / 堡垒 / 知识 / 我的」（`home/records/fortress/knowledge/me`），旧 route 保留但不再占底栏。
- 字体：`FortressType.Sans` = Noto Sans SC 子集，`Mono` = Fortress Data Mono（IBM Plex Mono 子集，OFL，内部已改名）。改文案后新增的生僻字会回退系统字体；大量新增文案需重跑 `04_Docs/FortressLife_v3.0_UI改造方向.md` 里的子集脚本。
- 使用 `DesignTokens`（4dp 栅格、圆角、44dp 触控、600dp 内容宽、动效时长）；不要写裸颜色或跳过 token（`UiDesignGuardTest` 会校验 WCAG 对比度）。
- 插图通过 `Art.kt` 查找同名 drawable（状态图 → 分区基图 → Canvas 兜底）；`res/raw/keep.xml` 保护 `getIdentifier` 动态资源，新增插图命名需同步 `res_readme.md`。
- 截图测试直接调用 Screen composable；改动 Screen 签名会波及 32 张 golden 用例，谨慎处理。
- 用户可见文案为简体中文，`resConfigs("zh")`。

## 红线（硬约束，构建期即拦截）

| 红线 | 保障 |
|---|---|
| 无网络 | Manifest 不得声明 `INTERNET` / `ACCESS_NETWORK_STATE` / `ACCESS_WIFI_STATE`；源码、assets、构建脚本不得出现被禁 SDK token 或 `http(s)://` 字面量（**连注释也会被扫**）；依赖坐标必须在 `app/build.gradle.kts` 的白名单前缀内。`verifyOffline` 挂在 `preBuild` 与 `check`，`RedLineStaticTest` 再扫一遍。 |
| 本地通知（Phase B 政策调整） | 只允许 `POST_NOTIFICATIONS`（仅本机每日提醒）与既有 `VIBRATE`；WorkManager 另合并 `WAKE_LOCK` / `RECEIVE_BOOT_COMPLETED` / `FOREGROUND_SERVICE` 三条普通权限；存储 / 相机 / 精确闹钟 / 通讯录 / 定位 / 麦克风仍禁止。WorkManager 合并的 `ACCESS_NETWORK_STATE` 必须在 Manifest 用 `tools:node="remove"` 移除（`verifyOffline` / `RedLineStaticTest` 反向断言）；`work/` 与 `widget/` 另有独立断网扫描。 |
| 基石不降侵蚀 | `EconomyEngine` 不 import `Erosion*`；`domain/engine` 不得出现 `wallet.copy(`；`StoneLedger` 唯一发放。 |
| 打卡不解除红灯 | `RedLightMachine.tryClear` 只读「已就医 + 72h」。 |
| 无完美主义成就 | 不存在 `STREAK` / `PERFECT` / `ZERO_EROSION` 条件；`AchievementConditions` 是引擎与内容包共同真相。 |
| 不编造手册说法 | 检修建议与任务的锚点必须命中知识库；`ReviewEngine` 不得硬编码文案/锚点；违禁词扫描覆盖 `res/values`。 |

新增依赖、权限、网络地址或降低任一红线都会让 CI/构建失败。这是刻意设计，不要通过改测试、注释掉网关或扩白名单来「修复」。

## 测试

- JUnit4 + Truth + Robolectric（`@Config(sdk = [34])`）+ Compose UI test。静态守卫测试（`RedLineStaticTest`、`ContentSchemaTest`、`UiDesignGuardTest`）会读源码/资源文件，改架构或 UI 后先看它们。
- 截图测试在 JVM 内用 Robolectric Skia 真实光栅化（`@GraphicsMode(NATIVE)`），基线不是 PNG 而是指纹（尺寸 + 64 位 dHash + 48 位颜色签名），位于 `app/src/test/resources/golden/*.fp`。默认模式做比对；只有有意改 UI 时才 `-PupdateGolden=true`。
- 截图/演示数据的时间固定为 `2026-11-13`（`Demo.FIXED_TODAY`），不要改回 `now()`，否则 golden 会漂移。
- 测试可能在工程根或 `app/` 作为工作目录运行，定位文件的测试已做双路径回退。

## 当前能力边界

- 已有真实编译/测试验证（192 条全绿）与可安装 debug APK；release 包尚未实际产出（缺签名材料）。
- 无二进制插图（仅 6 张矢量 drawable；事件插图由 Canvas 按分区绘制）、无音效。
- 真机专属项尚未验证：TalkBack、200% 字体、深色逐屏、PDF 中文字体（需 `assets/fonts/noto_sans_sc_subset.ttf`）、SAF 文件选择器、edge-to-edge。
- `01_APK/app-debug.apk` 是 v1.0 基线，不要用它验收当前代码；最新产物是 `FortressLife_v3.0.0-PhaseB-debug.apk`（由 `build-apk.sh` 按 `versionName` 命名），权限为 `VIBRATE` + `POST_NOTIFICATIONS` + WorkManager 的 `WAKE_LOCK` / `RECEIVE_BOOT_COMPLETED` / `FOREGROUND_SERVICE`，仍无 `INTERNET` / `ACCESS_NETWORK_STATE`。
- 小组件与提醒只做过编译 / 静态守卫 / Robolectric 验证；桌面启动器渲染、国产 ROM 后台限制、通知权限弹窗需真机确认。小组件刻意不做一键完成（跨进程写存档尚无单一写入队列）。