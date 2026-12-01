# 筑基人生 FortressLife — 安卓客户端工程方案 v1.0

| 项 | 值 |
|---|---|
| 包名 | `com.fortresslife.foundlife` |
| minSdk / targetSdk / compileSdk | 26 / 35 / 35 |
| 架构 | 单模块 `:app` ｜ 单 Activity + Compose Navigation ｜ MVVM + UDF |
| 持久化 | App 私有目录单文件 JSON（原子写 + 轮转备份 + CRC32） |
| 网络能力 | **零**（Manifest 不声明 `INTERNET`，物理上无法联网） |
| 文档状态 | 可直接进入编码；文中 `[[MANUAL:xxx]]` 为需从《男性长期保养手册_20岁》原文逐字回填的文本槽位 |

> 全文所有健康类文案一律走 `[[MANUAL:*]]` 槽位，**本方案不自行编写任何手册之外的医学/养生表述**。编码前需由内容负责人把槽位替换为手册原文（见附录 D 槽位清单）。

---

## 一、项目技术选型

### 1.1 版本矩阵

| 类别 | 选型 | 版本 | 选型理由 |
|---|---|---|---|
| 语言 | Kotlin | 2.0.21 | 协程 + 密封类状态机表达力最强 |
| 构建 | AGP / Gradle / JDK | 8.5.2 / 8.7 / 17 | 与 AGP 8.5 稳定组合 |
| UI | Jetpack Compose（BOM 2024.09.02）+ Material3 | — | 堡垒全景的分区动效、侵蚀进度条、模态阻断用声明式状态最省代码；`Dialog` 原生支持不可取消 |
| 导航 | `navigation-compose` 2.8.x | — | 单 NavHost，路由即页面；`popUpTo` 精确控制模态返回栈 |
| 状态 | ViewModel + `StateFlow` + 单向数据流 | — | 单一 `GameState` 由 `GameEngine` 纯函数归约产生，便于单测 |
| 序列化 | `kotlinx-serialization-json` 1.7.3 | — | 存档即 JSON，导出=直接落盘，无需 ORM 映射 |
| 存储 | 私有目录 JSON 文件（非 Room / 非 DataStore） | — | 见 1.3 |
| 偏好 | `datastore-preferences` 1.1.1 | — | 仅存 UI 偏好（主题、字号、引导已读），与存档解耦 |
| 时间 | `java.time`（API 26+ 原生） | — | 无需 desugaring，`LocalDate`/`ZoneId` 直接可用 |
| PDF | 平台 `android.graphics.pdf.PdfDocument` + 自绘 Canvas 排版 | — | 零依赖、零许可风险、体积可控；见 1.4 |
| 文件 | Storage Access Framework（`CreateDocument` / `OpenDocument`） | — | 导出/导入零权限 |
| 图片 | `ContentResolver.loadThumbnail()` + `LruCache` | — | 只读缩略图，不引入 Coil/Glide（避免任何网络 Fetcher 被误用） |
| 音频 | `SoundPool`（OGG，≤6 个短音效） | — | 内存占用低，无 MediaPlayer 焦点抢占问题 |
| 依赖注入 | 手写 `AppContainer`（ServiceLocator） | — | 单模块、约 12 个依赖，Hilt 的 KSP 编译成本不划算 |
| 测试 | JUnit4 + Truth + `kotlinx-coroutines-test` + Robolectric | — | 业务引擎不依赖 Android SDK，纯 JVM 单测覆盖状态机 |
| 静态检查 | Android Lint + detekt + 自定义红线规则 | — | 见第八章工程化保障 |

### 1.2 工程结构

```
app/src/main/java/com/fortresslife/foundlife/
├── FortressApp.kt                 // Application，持有 AppContainer
├── MainActivity.kt                // 唯一 Activity，setContent { FortressNavHost() }
├── core/
│   ├── time/  GameClock.kt  ClockGuard.kt  LogicalDay.kt
│   ├── id/    Ids.kt              // opId 生成（uuid + 幂等键）
│   ├── result/ Outcome.kt         // sealed Result，禁止业务层抛异常穿透
│   └── ui/    UiBlock.kt  Theme.kt  Components.kt
├── data/
│   ├── model/ GameModels.kt       // 第 4 章全部实体
│   ├── store/ SaveStore.kt        // 原子写 / 轮转备份 / CRC
│   ├── store/ SaveRepository.kt   // 内存 StateFlow + 防抖落盘
│   ├── backup/ BackupService.kt   // JSON 导入导出
│   ├── pdf/    PdfEngine.kt  MonthlyReportDoc.kt  PaperTemplateDoc.kt
│   └── content/ ContentRepository.kt  // assets/content/*.json 只读加载
├── domain/
│   ├── engine/ ErosionEngine.kt  ZoneStateMachine.kt
│   ├── engine/ LevelEngine.kt    EventEngine.kt  AchievementEngine.kt
│   ├── engine/ ReportAdvisor.kt  EconomyEngine.kt
│   └── content/ Balance.kt        // 全部数值常量集中一处
└── ui/
    ├── nav/ FortressNavHost.kt  Routes.kt
    ├── home/  onboarding/  zone/  tasks/  calendar/
    ├── review/ training/  level/  event/  redalert/
    ├── knowledge/ stories/  decoration/  settings/
    └── common/ ModalHost.kt       // 全局模态优先级仲裁
```

### 1.3 存储方案（关键决策）

**不选 Room 的理由**：本作数据量上限约 3 年 × 365 天 ≈ 1 万条记录、单存档 < 2 MB；PRD 硬性要求"导出存档 = GameSave 对象的 JSON"，Room 需额外写 `ExportDto` 并维护两套 schema，反而增加漂移风险。JSON 单文件还让用户可自行阅读/备份，契合"单机可信"的产品调性。

```
filesDir/save/
├── save.json          // 当前存档（写成功后才有意义）
├── save.json.bak      // 上一次成功版本
├── save.json.tmp      // 写入中间态（崩溃后残留，启动时清理）
└── audit/clock.log    // 时间审计，append-only，环形保留 200 条
```

写入算法（必须按序，任一步失败都不可破坏 `save.json`）：

```kotlin
suspend fun write(save: GameSave): Outcome<Unit> = withContext(Dispatchers.IO) {
    val bytes = json.encodeToString(save).toByteArray()
    val crc = CRC32().apply { update(bytes) }.value
    tmp.writeBytes(bytes)                       // 1. 写 tmp
    FileOutputStream(tmp, true).use { it.fd.sync() }  // 2. fsync 落盘
    if (current.exists()) current.renameTo(bak) // 3. 旧档降级为 bak
    if (!tmp.renameTo(current)) return@withContext Outcome.Fail(IO_RENAME)  // 4. 原子替换
    crcFile.writeText("$crc|${save.schemaVersion}")
    Outcome.Ok(Unit)
}
```

- 落盘时机：普通变更 800 ms 防抖；**通关、红灯触发、导入恢复、清除数据、导出前** 立即同步写。
- 读取顺序：`save.json` 校验 CRC + `schemaVersion ≤ CURRENT` → 失败则回退 `save.json.bak` → 仍失败则进入"存档损坏"恢复页（允许导入备份或新建，**绝不静默清空**）。
- 容量保护：`dailyRecords` 超过 1200 条时按"整年归档"压缩为 `YearSummary`（保留统计值，丢弃逐项明细），防止 JSON 无限膨胀。

### 1.4 PDF 方案

| 方案 | 结论 |
|---|---|
| `android.graphics.pdf.PdfDocument` | **采用**。API 19+，无第三方依赖，直接 Canvas 排版，中文字体可自带 |
| iText 7 | 否决：AGPL，商用需付费授权；包体 +8 MB |
| PdfBox-Android | 否决：包体大、中文字体嵌入繁琐 |

- 纸张 A4（595×842 pt），页边距 40pt，正文 10.5pt / 行高 16pt，标题 18pt。
- 中文字体：`res/font/noto_sans_sc_subset.ttf`（GB2312 3500 常用字子集，约 1.6 MB，OFL 许可，许可文件随包）。**禁止依赖系统字体**，否则部分 ROM 缺字变方框。
- 自研最小排版器：`measure(text, paint) → lineBreak → 分页 → 页脚"N / M"`；表格用固定列宽 + 行高自适应。
- 三类文档：`MonthlyReportDoc`（月度检修报告）、`QuarterlyReportDoc`（二周目季度评估）、`PaperTemplateDoc`（空白打卡表格，30 天 × 任务列，供打印）。
- 输出：`ActivityResultContracts.CreateDocument("application/pdf")` → `openOutputStream()` 写入 → `flush + close`；用户在系统面板取消时**不得报错**，静默回到设置页。

### 1.5 依赖白名单（除此之外一律不引入）

```
androidx.core:core-ktx, activity-compose, lifecycle-viewmodel-compose,
compose-bom, material3, navigation-compose, datastore-preferences,
kotlinx-serialization-json, kotlinx-coroutines-android
test: junit4, truth, coroutines-test, robolectric
```

**明确不引入**：OkHttp / Retrofit / Volley / Firebase / 友信 / 腾讯统计 / MMKV / Room / Glide / Coil / 任何广告或支付 SDK。

---

## 二、AndroidManifest 权限清单

### 2.1 权限决策表

| 权限 | 是否声明 | 用途 / 理由 |
|---|---|---|
| `android.permission.INTERNET` | **绝对不声明** | 不声明即无法建立任何 socket，这是"零联网"的**编译期物理保证**，比口头承诺可靠 |
| `ACCESS_NETWORK_STATE` | **不声明** | 无联网逻辑，无需感知网络 |
| `READ_EXTERNAL_STORAGE` | **不声明** | 导入走 SAF，系统授予单文件读权限 |
| `WRITE_EXTERNAL_STORAGE` | **不声明** | 导出走 SAF `CreateDocument`，由用户选择落点（含 Download），无需权限 |
| `READ_MEDIA_IMAGES` / `READ_MEDIA_VISUAL_USER_SELECTED` | **不声明** | 见 2.3：只用 SAF `OpenDocument` 拿单张图 Uri + 持久化授权，不遍历相册 |
| `CAMERA` | **不声明** | PRD 明确：用户用系统相机拍照，App 只选图 |
| `POST_NOTIFICATIONS` | **不声明（v1）** | 无远程推送；月度检修提醒在 App 内日历高亮完成。若后续加本地提醒需单独评审 |
| `VIBRATE` | 可选声明（normal） | 仅红灯告警时震动一次，无运行时弹窗；若追求"零权限"可删除 |
| `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM` | **不声明** | 不做闹钟，全部结算在 App 前台触发 |
| `QUERY_ALL_PACKAGES` | **不声明** | 不检测已安装应用 |

> 结论：**运行时权限请求数 = 0**。App 首次启动不弹任何系统授权框，这是本作"低打扰"体验的一部分。

### 2.2 完整 AndroidManifest.xml

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <!-- 刻意留空：本项目不声明任何危险权限，也不声明 INTERNET -->
    <uses-permission android:name="android.permission.VIBRATE" />

    <application
        android:name=".FortressApp"
        android:allowBackup="false"
        android:fullBackupContent="false"
        android:dataExtractionRules="@xml/data_extraction_rules"
        android:hasFragileUserData="false"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:usesCleartextTraffic="false"
        android:enableOnBackInvokedCallback="true"
        android:theme="@style/Theme.FortressLife">

        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:configChanges="orientation|screenSize|keyboardHidden|uiMode"
            android:screenOrientation="portrait"
            android:windowSoftInputMode="adjustResize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <!-- 若提供"分享 PDF"能力才需要；仅 SAF 导出则整段删除 -->
        <provider
            android:name="androidx.core.content.FileProvider"
            android:authorities="${applicationId}.fileprovider"
            android:exported="false"
            android:grantUriPermissions="true">
            <meta-data
                android:name="android.support.FILE_PROVIDER_PATHS"
                android:resource="@xml/file_paths" />
        </provider>
    </application>
</manifest>
```

`res/xml/data_extraction_rules.xml`（Android 12+ 云备份 / 换机迁移全量排除，防止健康数据被系统上传）：

```xml
<data-extraction-rules>
    <cloud-backup><exclude domain="root" path="." /></cloud-backup>
    <device-transfer><exclude domain="root" path="." /></device-transfer>
</data-extraction-rules>
```

> `allowBackup="false"` + 排除规则必须同时配置：12+ 上 `allowBackup=false` 不再完全阻断 D2D 迁移，只写其一仍可能把 `save.json` 搬去新机（虽非上传服务器，但与"数据只在本机"的承诺不符）。

### 2.3 相册图片索引方案（无权限实现）

```
用户点"添加照片记录" → ActivityResultContracts.OpenDocument("image/*")
  → 得到 content:// Uri
  → contentResolver.takePersistableUriPermission(uri, FLAG_GRANT_READ_URI_PERMISSION)
  → 存档只存 uri.toString() + takenAt + tag，绝不复制像素数据
  → 展示时 contentResolver.loadThumbnail(uri, Size(320,320), null)
      ├─ API 29+ 直接可用
      └─ API 26–28 降级：openInputStream + BitmapFactory.Options.inSampleSize
  失败（SecurityException / FileNotFoundException / 用户删图）→ 占位图 + "图片已失效，重新选择"
```

不使用 `PickVisualMedia`：Photo Picker 的读权限**不可持久化**，重启后 Uri 失效，与本作"长期记录"冲突。

---

## 三、页面架构（Activity / Fragment / Composable）

### 3.1 承载方式

- **Activity 仅 1 个**：`MainActivity`，职责为 `setContent` + 持有 `AppContainer` + 处理 `onNewIntent`/进程恢复。所有页面是 NavHost 内的 Composable 目的地。
- **Fragment 0 个**：本项目不采用 XML + Fragment。若团队硬性要求 XML 体系，见 3.3 的 1:1 映射表，架构层（Repository / Engine / StateFlow）完全不变。
- 页面分两类：`SCREEN`（全屏，可返回）与 `MODAL`（全屏遮罩或 Dialog，受 `UiBlock` 仲裁，可能禁止返回）。

### 3.2 页面总表

| # | 页面 | 路由 | 承载 | 类型 | 关键组件 |
|---|---|---|---|---|---|
| 1 | 启动页 | `splash` | Composable | SCREEN | Logo、标语、`ClockGuard` 校验、存档加载 |
| 2 | 新手引导 | `onboarding` | Composable | SCREEN | 4 页 Pager + 风险提示勾选 |
| 3 | 堡垒家园（首页） | `home` | Composable | SCREEN | 六大分区插画、侵蚀条、顶部工具条、底部导航、待办事件角标 |
| 4 | 分区详情 | `zone/{zoneId}` | Composable | SCREEN | 状态卡、侵蚀环形图、本周变动流水、知识库跳转 |
| 5 | 今日任务 | `tasks` | Composable | SCREEN | 基础防守组 / 进阶演练组、滑动条、问号按钮 |
| 6 | 日历日志 | `calendar` | Composable | SCREEN | 月视图、标记图例、日详情抽屉、忙碌期标记 |
| 7 | 月度检修副本 | `review/monthly` | Composable | SCREEN | 10 字段问卷（分 3 步）、提交、报告页 |
| 8 | 检修报告 | `review/report/{id}` | Composable | SCREEN | 结论卡、≤2 条建议、PDF 导出 |
| 9 | 肌力训练副本 | `training` | Composable | SCREEN | A/B 课表、组次录入、锐痛开关、趋势图 |
| 10 | 主线关卡 | `levels` | Composable | SCREEN | 6 关卡时间轴、达成率、叙事 |
| 11 | 关卡详情 | `level/{id}` | Composable | SCREEN | 叙事、达成率进度、条件说明 |
| 12 | 抉择事件 | `modal/event/{eventId}` | Composable Dialog | MODAL（阻断） | 插图、描述、2–3 选项、侵蚀预览 |
| 13 | 红灯强制弹窗 | `modal/red/{zoneId}` | Composable 全屏 | MODAL（强阻断） | 告警头、就医导航原文、阅读确认 |
| 14 | 知识库 | `knowledge?tab={0..3}` | Composable | SCREEN | 4 Tab + 搜索（本地全文） |
| 15 | 故事集 & 成就 | `stories` | Composable | SCREEN | 2 Tab、成就网格、叙事详情 |
| 16 | 装饰收藏 | `decoration` | Composable | SCREEN | 皮肤卡、基石余额、顺序解锁 |
| 17 | 设置 | `settings` | Composable | SCREEN | 5 项功能列表、版本信息 |
| 18 | 备份/恢复 | `settings/backup` | Composable | SCREEN | 导出、导入、覆盖确认 |
| 19 | 存档损坏恢复 | `recovery` | Composable | SCREEN | 重建 / 从备份导入 |

### 3.3 Fragment 映射（仅当强制 XML 体系）

| 路由 | Fragment 类 | 布局 |
|---|---|---|
| home | `HomeFragment` | `fragment_home.xml` |
| tasks | `DailyTasksFragment` | `fragment_daily_tasks.xml` |
| calendar | `CalendarFragment` | `fragment_calendar.xml` |
| review/monthly | `MonthlyReviewFragment` | `fragment_monthly_review.xml` |
| training | `TrainingFragment` | `fragment_training.xml` |
| levels / level/{id} | `LevelListFragment` / `LevelDetailFragment` | 同名 |
| knowledge | `KnowledgeFragment` + 4 个 `ChildFragment` | `fragment_knowledge.xml` |
| stories | `StoriesFragment`（ViewPager2 + 2 Fragment） | 同名 |
| decoration / settings | `DecorationFragment` / `SettingsFragment` | 同名 |
| modal/event | `EventDialogFragment`（`isCancelable=false`） | `dialog_event.xml` |
| modal/red | `RedAlertDialogFragment`（`isCancelable=false`） | `dialog_red_alert.xml` |

### 3.4 页面详述

#### 1) Splash（启动页）
- 布局：垂直居中 Logo（120dp）+ 应用名 + 标语"一座属于你的身体堡垒"；底部 12dp 版本号。
- 交互：**无任何网络校验**。`LaunchedEffect` 内并行执行：①`SaveStore.load()`；②`ClockGuard.evaluate()`；③`ContentRepository.warmUp()`。三者完成且 ≥600 ms（避免闪屏）后路由分发：
  - 首次启动 → `onboarding`
  - 存档损坏 → `recovery`
  - 存在未处理红灯 → `home` + 立即压入 `modal/red/*`
  - 存在隔日未结算 → 先跑离线结算，再进 `home`
  - 其余 → `home`
- 状态：加载失败时不允许白屏，显示"存档读取失败"卡片 + 两个按钮（重试 / 从备份恢复）。

#### 2) Onboarding（新手引导，4 页）
| 页 | 内容 | 交互 |
|---|---|---|
| 1 | 六大分区示意图（可点每个分区看一句话说明） | 点分区高亮 |
| 2 | 侵蚀是什么：缓慢累积、不是怪物、不追求零 | 无操作 |
| 3 | 应急堡垒模式：考试周/忙碌期一键收缩任务池 | 演示开关（真实写入偏好） |
| 4 | 风险提示（原文见 6.3）：两个必勾复选框 | 两项都勾选后"进入堡垒"才可点 |

- 返回键在第 4 页不退出（`BackHandler` 拦截），前 3 页可返回上一页。

#### 3) 堡垒家园（首页）
- 布局（自上而下）：
  1. **安全横幅**（常驻，不可关闭，高 36dp，琥珀底）：`⚠️ 本为单机离线App，请定期手动导出备份存档，卸载/清除App数据会丢失全部进度` + 右侧"去备份"文字按钮。
  2. **顶部工具条**：`📅 11月13日`（点进日历）｜`🪨 320`（基石，点进装饰页）｜`🛡 应急模式` 开关｜`⤓` 备份。
  3. **堡垒全景**（占屏 55%）：手绘静态底图 + 6 个分区热区，叠三态视觉：
     - GREEN：常态插画 + 暖色氛围粒子（可选）
     - YELLOW：插画叠 15% 琥珀色蒙版 + 右上角 `⚠` 角标 + 缓慢呼吸动画
     - RED：插画叠 20% 红蒙版 + 红色描边脉冲 + `!` 高亮标记 + 该区域其余分区降饱和（聚焦）
     - 每个热区底部一条 6dp 侵蚀条（0–100，颜色随状态），长按显示浮层"侵蚀 63/100 · 黄灯"。
  4. **当前关卡卡**：`第 3 关 · 营养食堂` + 达成率环形（`62%`）+ "距离通关还差 5 天"。
  5. **今日任务入口**（主 CTA，56dp 高）：`今日任务 · 基础防守 0/5` → `tasks`；若已全部完成显示 `✅ 今日防守已完成`。
  6. **待处理事件条**（条件显示）：`有 1 个抉择等待处理`，红色圆点。
  7. **底部导航**（5 项）：堡垒家园 / 日历日志 / 知识库 / 故事集&成就 / 装饰收藏。
- 交互：
  - 点分区 → `zone/{zoneId}`；若该分区为 RED 且未 ack → 直接压入 `modal/red/{zoneId}`，不进详情。
  - 应急模式开关：开启弹二次确认（6.4），关闭需再次确认；开启后首页顶部出现窄条 `应急模式 · 第 3 天`。
  - 返回键：首页按返回 → 系统退出（`BackHandler` 消费，弹"再按一次退出"Toast）。
  - 下拉刷新语义：触发"重新结算 + 事件重算"，不涉及网络。

#### 4) 分区详情
- 布局：顶部大插画（状态着色）+ 分区名 + 状态胶囊（🟢 稳定 / 🟡 需调整 / 🔴 需要处理）；中部环形侵蚀图（中心大字 `63`，副字 `黄灯阈值 40 / 红灯阈值 80`）；"最近 14 天变动"折线（仅展示，无预测）；"本周为这个分区做的事"流水列表（时间 + 来源 + Δ）；底部按钮`查看相关手册条目 ›`、`记录一次训练/饮食`（按分区不同）。
- 交互：黄灯时顶部出现固定提示条：`一次只改 1–2 个变量。建议只处理：[[MANUAL:zone.<id>.one_thing]]`（文案严格来自手册）；红灯时整页只保留"查看就医导航"与"我已就医"两个操作。

#### 5) 今日任务
- 布局：
  - 顶部日期条 + 左右切换（**只能看历史，不能看未来**）+ 右上 `?`。
  - `🔹 基础防守｜最低执行版` 卡片组：5 个任务项，每项 = 图标 + 标题 + 一句话标准 + 复选框 + `?`；2 个滑动条（精力 1–5、压力 1–5）。
  - `🔸 进阶演练｜完整版挑战` 卡片组（应急模式下 `AnimatedVisibility` 整组隐藏 + 底部一行说明"应急模式已隐藏进阶演练"）。
  - 底部固定条：`今日基石 +12` / `应急模式` 快捷开关。
- 交互：
  - 勾选 → 立即本地计算（`ErosionEngine.apply`）→ 侵蚀条与首页同步 → 若触发事件，返回首页时压入模态。
  - 每项右侧 `?` → `knowledge?anchor=task.<id>`，页面内高亮对应段落并回到顶部。
  - 滑动条：松手才提交（`onValueChangeFinished`），带 400 ms 防抖；同一天重复调整覆盖旧值，不重复计分。
  - 已过 0 点的历史日：只读，禁止补打卡（防止"刷历史"）；**唯一例外**：若因时间篡改被冻结，允许在恢复后 24 h 内补录一次（见 7.2）。
  - 幂等：每个任务项 `opId = "$date:$taskId"`，重复点击被 `appliedOps` 拦截。

#### 6) 日历日志
- 布局：月份头（`2026年11月` + 左右箭头，右箭头到当月即禁用）+ 7 列网格 + 图例（A 训 / B 训 / 检修 / 事件 / 忙碌期 / 关卡周期）+ 下方"选中日详情"卡片。
- 标记规则：A/B 轮换日（默认周一/周四 A，周二/周五 B，设置可改）；每 30 天"月度检修到期"红点；事件发生日小圆点（颜色=事件影响方向）；关卡周期用背景色带覆盖 14 天；忙碌期用斜纹底。
- 交互：点日期 → 详情卡片（当日任务完成情况、事件记录、可"标记为忙碌期"）；长按日期 → 进入"选择区间"模式，选起止日后弹出`标记为考试周/忙碌期`确认，标记后该区间自动启用应急模式（区间结束自动关闭，**不叠加**用户手动开关）；月视图左右滑动切换月份。

#### 7) 月度检修副本（问卷）
- 3 步表单（步进条 1/3）：
  - Step1 身体读数：平均睡眠时长（滑条 4–10h，0.5 步进）、入睡难度（1–5）、日间精力（1–5）、情绪稳定度（1–5）、力量自评（1–5）。
  - Step2 客观项：腰围（cm，数字键盘，可跳过）、皮肤状态（1–5）、头发状态（1–5）、咖啡因（杯/日）、酒精（次/周）。
  - Step3 照片与备注：可选 0–3 张相册图（Uri 索引）+ 一句话备注（≤80 字，`maxLines=3`）。
- 校验：必填仅 5 项（Step1 全部），其余可跳；滑块默认值 = 上次值，避免每次重新拖。
- 提交 → `ReportAdvisor.generate()`（≤2 条建议）→ 进报告页；同月重复提交覆盖，不重复发基石。

#### 8) 检修报告页
- 布局：报告头（`2026年10月 · 第 2 次月度检修`）+ 6 分区雷达（仅展示）+ **"下月只改这两件事"** 区块（1–2 张建议卡，每卡：`维度` / 手册原文摘录（≤60 字）/ `这周只做` / `这周先不做`）+ 底部 `导出 PDF`、`存入故事集`。
- 交互：建议卡不可"勾选完成"（不做任务化，防止变相打卡）；`导出 PDF` → SAF → 成功 Toast `已保存到所选位置`。

#### 9) 肌力训练副本
- 布局：顶部 A/B 切换（默认按日历推荐日高亮）+ 动作列表（每组：动作名、`3 组 × 8 次`、`+` 添加一组、组内 RPE 1–10）+ `是否出现关节锐痛` 开关（默认关，开启后必须选部位）+ 底部 `保存本次训练`。
- 交互：保存 → 写 `TrainingRecord` → 锐痛 = true 时立即 `+15 侵蚀` 到肌力库房并高概率触发红灯流程；连续两周同动作 `总容量` 下滑 >15% → `+8` 且分区转黄，详情页给出"减量 + 优先睡眠/能量摄入"提示（原文走 `[[MANUAL:training.deload]]`）。
- 趋势图：近 8 周每动作总容量柱状，仅本地数据。

#### 10) 主线关卡
- 布局：垂直时间轴 6 节点（已通关=实心，进行中=脉冲，未解锁=灰锁）+ 顶部"筑基时代 · 第 47/84 天"。二周目切换为"维稳时代 · 季度评估"卡片。
- 交互：只可点已解锁节点；未解锁显示 `第 4 关将在 11月27日 解锁`（按真实日历，不提供任何"跳到下一关"入口）。

#### 11) 关卡详情
- 布局：关卡编号 + 名称 + 叙事文本（3–5 段，滚动）+ 达成率大进度条（`62% / 目标 80%`）+ 拆解（基础项应完成 70、已完成 43）+ 通关条件说明 + `本关解锁：🦴 体态骨架`。
- 交互：仅展示。达成 80% 且周期结束，下次进入首页时播叙事演出（3 页卡片 + "继续"），然后解锁下一关。

#### 12) 抉择事件（模态）
- 布局：`Dialog(usePlatformDefaultWidth=false)` 全宽卡片：静态插图（16:9）+ 事件标题 + 描述（≤120 字）+ 2–3 个选项按钮，每个按钮两行：`选项文案` / `小字：[[MANUAL:event.<id>.opt<n>.hint]] · 预计侵蚀 +3`。
- 交互：必须点选其一，`dismissOnBackPress=false`、`dismissOnClickOutside=false`；选择后 200 ms 展示"结果条"（各分区 Δ 动画），再关闭。ESC/返回键无效；若用户杀进程，事件保持 `PENDING`，下次进 App 重新弹出（同一天不重抽）。

#### 13) 红灯强制弹窗（强阻断）
- 布局：全屏遮罩（90% 黑）+ 顶部红色脉冲图标 + 标题 + 分区名 + 说明段 + 手册就医导航原文块（可滚动，最多 480dp 高）+ 底部两个操作（`查看完整就医导航` 次按钮 / `我已阅读并确认` 主按钮，**需先滚动到底部才可点**）。
- 交互：`BackHandler { true }`、无关闭按钮、不可点外部关闭；确认后写 `redAckAt`，**红灯状态保留**，返回首页但任务区显示"红灯观察中，任务打卡不计减免"。
- 多个分区同时红灯：合并为 1 个弹窗，正文列出所有分区，逐个勾选确认后统一解锁。

#### 14) 知识库
- 4 Tab：误区档案馆 / 红线黑名单 / 就医导航 / 补剂参考库；顶部本地搜索（对标题 + 正文做 `contains`，无分词）。
- 条目详情：标题 + 手册原文段落（保留原文编号）+ 底部"相关任务/分区"跳转；支持 `anchor` 参数定位高亮。
- 补剂参考库只做**手册原文陈列**，不提供购买、剂量推荐、评分、推荐指数。

#### 15) 故事集 & 成就
- Tab1 成就：网格（3 列），未解锁为灰阶 + 锁；点开详情：名称、解锁条件、解锁时间、叙事短文（`[[MANUAL:story.ach.<id>]]` 或原创叙事，不含医疗断言）。
- Tab2 故事集：按时间倒序的卡片流（关卡通关 / 成就 / 事件摘要 / 检修叙事），可筛选类型；空态文案"你的堡垒还没有故事，先从今天的一次防守开始"。

#### 16) 装饰收藏
- 5 张皮肤卡横向滚动，卡上：预览缩略、名称、`120 🪨`、状态（已解锁/可解锁/基石不足）；顺序解锁，前一张未解锁时后一张显示锁。
- 交互：点"解锁" → 二次确认（"仅改变外观，不影响任何数值"）→ 扣基石 → 应用；已解锁可随时切换，`当前使用` 打勾。**无抽奖、无概率、无倒计时**。

#### 17) 设置
- 列表：导出存档 JSON / 导入存档 / 导出纸质闯关模板 PDF / 导出全部报告 PDF / 版本信息（`v1.0.0 (1) · 本地数据 · 无网络`）/ 清除全部数据（红字）。
- 版本信息点 5 次显示"构建时间 + 存档 schemaVersion + 存档大小"（便于支持排障）。

#### 18) 备份/恢复
- 导出：`CreateDocument("application/json")`，文件名 `FortressLife_backup_20261113_2140.json`；导出前强制立即落盘一次，导出后 Toast + 记录 `lastExportAt`（首页备份横幅 30 天未导出时变红）。
- 导入：`OpenDocument("application/json")` → 大小 ≤8 MB → 解析 → schema 校验 → **覆盖确认弹窗**（6.4）→ 先备份当前存档为 `save.pre-import.json` → 写入 → 重启导航栈回首页。

#### 19) 存档损坏恢复
- 三个选项：`尝试从自动备份恢复`（`save.json.bak`）/ `导入我自己的备份文件` / `重新开始（需输入"确认清空"）`。任何路径都不静默删除用户数据，损坏文件另存为 `save.corrupt.<ts>.json` 以便排查。

### 3.5 全局模态仲裁（ModalHost）

```kotlin
sealed interface UiBlock {
    data object None : UiBlock
    data class Event(val id: String) : UiBlock                 // 优先级 2
    data class TimeTamper(val info: TamperInfo) : UiBlock       // 优先级 3
    data class RedAlert(val zones: List<ZoneId>) : UiBlock      // 优先级 4（最高）
}

// 优先级：RedAlert > TimeTamper > Event > None
// 同一时刻只渲染一个模态；低优先级排队，高优先级直接抢占（事件弹窗暂存不丢失）
// 红灯 / 时间篡改 期间：底部导航、任务勾选、训练保存、副本提交全部 disabled
```

---

## 四、核心数据模型（Kotlin 伪代码）

```kotlin
// ============ 枚举 ============
enum class ZoneId { SLEEP, STRENGTH, NUTRITION, SURFACE, MIND, POSTURE }
// 睡眠中枢 / 肌力库房 / 营养食堂 / 体表防线 / 精神中枢 / 体态骨架

enum class ZoneState { GREEN, YELLOW, RED }
enum class TaskTier { BASELINE, ADVANCED }          // 基础防守 / 进阶演练
enum class DayMode { NORMAL, EMERGENCY }
enum class LevelEra { FOUNDATION, MAINTENANCE }     // 筑基时代 / 维稳时代
enum class ReportKind { MONTHLY, QUARTERLY }

/** 侵蚀变更来源：决定"红灯期是否允许下调"的唯一切口 */
enum class DeltaSource {
    TASK_BASELINE, TASK_ADVANCED,   // 打卡类：红灯期一律拒绝负值
    EVENT_CHOICE,                   // 事件
    TRAINING_PAIN, TRAINING_REGRESS,// 训练异常
    DAILY_SETTLEMENT,               // 每日结算（漏做/应急漂移）
    MONTHLY_REVIEW,                 // 检修复盘（唯一可大幅下调的正规入口）
    MEDICAL_FOLLOWUP,               // 就医回执 + 医嘱执行
    RED_CLAMP,                      // 红灯解除时的状态复位（非玩家可触发）
    MIGRATION
}

// ============ 总存档 ============
@Serializable
data class GameSave(
    val schemaVersion: Int = 1,
    val saveId: String,                     // UUID，用于事件随机种子
    val createdAt: Long,                    // epochMillis
    val lastSavedAt: Long,
    val profile: PlayerProfile = PlayerProfile(),
    val clock: ClockState = ClockState(),
    val zones: List<FortressZone>,           // 恒 6 项，ZoneId 唯一
    val wallet: Wallet = Wallet(),
    val dailyRecords: List<DailyTaskRecord> = emptyList(),   // 按 logicalDate 升序
    val events: List<EventRecord> = emptyList(),
    val pendingEvents: List<PendingEvent> = emptyList(),
    val levels: LevelState,
    val achievements: List<AchievementRecord> = emptyList(),
    val training: List<TrainingRecord> = emptyList(),
    val reports: List<MonthlyReport> = emptyList(),
    val emergency: EmergencyState = EmergencyState(),
    val skins: SkinState = SkinState(),
    val stories: List<StoryEntry> = emptyList(),
    val photos: List<PhotoRef> = emptyList(),
    val settings: GameSettings = GameSettings(),
    val audit: List<AuditEntry> = emptyList(),      // 最近 200 条，含时间篡改记录
    val appliedOps: List<String> = emptyList()      // 最近 300 个幂等键，防连点重复计分
)

@Serializable
data class PlayerProfile(
    val nickname: String = "",          // 可空，不强制，不联网
    val startedAt: Long,
    val onboardingDone: Boolean = false
)

// ============ 时间守卫 ============
@Serializable
data class ClockState(
    val maxWallSeen: Long,          // 历史见过的最大系统时间（进度唯一基准）
    val lastWall: Long,
    val lastElapsedRealtime: Long,  // SystemClock.elapsedRealtime()，重启后归零
    val lastZoneOffsetSec: Int,     // 时区偏移，用于区分"跨时区"与"改时间"
    val tamperCount: Int = 0,
    val lastTamperAt: Long? = null,
    val lastTamperKind: String? = null   // BACKWARD / FORWARD / OFFSET_JUMP
)

// ============ 堡垒分区 ============
@Serializable
data class FortressZone(
    val zoneId: ZoneId,
    val erosion: Int,                  // 0..100，整数
    val fractionCarry: Int = 0,         // 0..99，小数增量累积器（0.3/天 之类）
    val stateSnapshot: ZoneState,       // 仅快照；加载时必用 erosion 重算，防手改
    val redTriggeredAt: Long? = null,
    val redAckAt: Long? = null,         // 阅读就医指引的确认时间
    val medicalConfirmedAt: Long? = null, // "我已就医"时间
    val followUpDays: Int = 0,          // 医嘱执行天数计数（0..7，满 7 触发一次 -5）
    val lastChangedAt: Long
) {
    val state: ZoneState get() = ZoneStateMachine.compute(erosion, medicalConfirmedAt != null)
}

// ============ 每日打卡 ============
@Serializable
data class DailyTaskRecord(
    val logicalDate: String,            // "2026-11-13"，04:00 为逻辑日分界
    val mode: DayMode,                  // 当天所处模式（应急与否）
    val items: List<TaskItemRecord>,    // 已勾选项
    val energyScore: Int? = null,       // 1..5
    val stressScore: Int? = null,       // 1..5
    val baselineRequired: Int,           // 当天基础项应有数（正常 5 / 应急 2）
    val baselineDone: Int,               // 已完成基础项数
    val advancedDone: Int = 0,
    val stonesEarned: Int = 0,
    val firstSubmitAt: Long,
    val updatedAt: Long,
    val settled: Boolean = false         // 是否已过每日结算
)

@Serializable
data class TaskItemRecord(
    val taskId: String,                  // "baseline.sleep.lights_out"
    val tier: TaskTier,
    val zone: ZoneId,
    val doneAt: Long,
    val erosionDelta: Int,               // 实际生效值（红灯期 = 0）
    val note: String? = null             // ≤40 字，可选
)

// ============ 事件 ============
@Serializable
data class EventRecord(
    val eventId: String,
    val templateId: String,
    val occurredAt: Long,
    val logicalDate: String,
    val chosenOptionId: String,
    val deltas: Map<ZoneId, Int>,        // 实际生效
    val contextTags: List<String> = emptyList()
)

@Serializable
data class PendingEvent(
    val pendingId: String,
    val templateId: String,
    val rolledAt: Long,
    val seedKey: String,                 // "saveId:logicalDate" 保证同日不重抽
    val expiresAt: Long                  // 24h 后过期，过期自动按"未处理"归档
)

// ============ 关卡 ============
@Serializable
data class LevelState(
    val era: LevelEra = LevelEra.FOUNDATION,
    val currentLevelId: Int = 1,
    val levels: List<LevelProgress> = emptyList(),
    val maintenance: MaintenanceState? = null   // 二周目季度评估
)

@Serializable
data class LevelProgress(
    val levelId: Int,                    // 1..6
    val startDate: String,               // 周期首日
    val endDate: String,                 // 周期末日（start + 13）
    val status: LevelStatus,             // LOCKED / ACTIVE / PASSED / GRACE / FAILED_RETRYABLE
    val cycles: List<CycleTally> = emptyList(),
    val passedAt: Long? = null,
    val narrativeSeen: Boolean = false
) {
    val attainment: Float get() = LevelEngine.attainment(this)
}

enum class LevelStatus { LOCKED, ACTIVE, PASSED, GRACE, FAILED_RETRYABLE }

@Serializable
data class CycleTally(       // 按天累加，是达成率的唯一数据源
    val date: String,
    val mode: DayMode,
    val required: Int,
    val done: Int
)

// ============ 成就 / 故事 ============
@Serializable
data class AchievementRecord(
    val achievementId: String,
    val unlockedAt: Long? = null,
    val seen: Boolean = false
)

@Serializable
data class StoryEntry(
    val id: String,
    val kind: StoryKind,                 // LEVEL_PASS / ACHIEVEMENT / EVENT_SUMMARY / REVIEW
    val refId: String,
    val title: String,
    val body: String,                    // 内容来自内置资源，运行时快照写入
    val createdAt: Long
)

enum class StoryKind { LEVEL_PASS, ACHIEVEMENT, EVENT_SUMMARY, REVIEW }

// ============ 训练 ============
@Serializable
data class TrainingRecord(
    val id: String,
    val date: String,
    val session: TrainingSession,        // A / B / CUSTOM
    val exercises: List<ExerciseSet>,
    val sharpPain: Boolean,
    val painLocation: String? = null,
    val painScale: Int? = null,          // 1..10
    val durationMin: Int? = null,
    val note: String? = null,
    val createdAt: Long
) {
    val totalVolume: Int get() = exercises.sumOf { it.sets * it.reps * 0 }  // 见实现：按动作独立统计
}

@Serializable
data class ExerciseSet(
    val exerciseId: String,              // "squat" / "bench" ...
    val sets: Int,
    val reps: Int,
    val loadKg: Float? = null,           // 可空，自重训练不填
    val rpe: Int? = null,                // 1..10
    val sharpPain: Boolean = false
)

enum class TrainingSession { A, B, CUSTOM }

// ============ 月度/季度报告 ============
@Serializable
data class MonthlyReport(
    val id: String,
    val kind: ReportKind,
    val periodStart: String,
    val periodEnd: String,
    val answers: ReviewAnswers,
    val suggestions: List<Suggestion>,   // size ∈ 0..2，硬约束
    val redFlagHit: Boolean,             // 命中红旗 → 建议替换为就医导航引用
    val generatedAt: Long,
    val stonesAwarded: Int,
    val pdfExportedAt: Long? = null
)

@Serializable
data class ReviewAnswers(
    val sleepHours: Float,        // 4..10
    val sleepOnsetDifficulty: Int,// 1..5
    val daytimeEnergy: Int,       // 1..5
    val moodStability: Int,       // 1..5
    val strengthSelfRating: Int,  // 1..5
    val waistCm: Int? = null,
    val skinCondition: Int? = null,
    val hairCondition: Int? = null,
    val caffeineCupsPerDay: Int? = null,
    val alcoholTimesPerWeek: Int? = null,
    val note: String? = null,
    val photoUris: List<String> = emptyList()
)

@Serializable
data class Suggestion(
    val ruleId: String,
    val zone: ZoneId,
    val manualAnchor: String,      // "[[MANUAL:review.<ruleId>]]"
    val headline: String,          // ≤24 字
    val doThisWeek: String,        // 一个动作
    val skipThisWeek: String,      // 一个"先不做"
    val severity: Int              // 内部排序用，不展示给用户
)

// ============ 经济 / 皮肤 / 应急 / 设置 ============
@Serializable
data class Wallet(
    val stones: Int = 0,
    val lifetimeEarned: Int = 0,
    val spent: Int = 0,
    val lastGrantDate: String? = null
)

@Serializable
data class SkinState(
    val unlocked: List<String> = listOf("skin_default"),
    val equipped: String = "skin_default"
)

@Serializable
data class EmergencyState(
    val manualOn: Boolean = false,
    val manualSince: Long? = null,
    val periods: List<EmergencyPeriod> = emptyList(),   // 日历标记的区间
    val consecutiveDays: Int = 0
)

@Serializable
data class EmergencyPeriod(val startDate: String, val endDate: String, val label: String)

@Serializable
data class GameSettings(
    val trainingDaysA: List<Int> = listOf(1, 4),   // 周一/周四
    val trainingDaysB: List<Int> = listOf(2, 5),
    val theme: String = "system",
    val fontScale: Float = 1.0f,
    val soundEnabled: Boolean = true,
    val logicalDayCutHour: Int = 4
)

@Serializable
data class PhotoRef(
    val uri: String,               // content:// ... 仅索引，不复制文件
    val takenAt: Long? = null,
    val tag: String,               // "skin" / "hair" / "review"
    val addedAt: Long
)

@Serializable
data class AuditEntry(val at: Long, val type: String, val detail: String)
```

> **序列化约定**：`Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }`；日期一律 `String`（ISO-8601），时间戳一律 `Long`（epochMillis），不用 `Instant`/`LocalDate` 直序列化，避免 typeadapter 迁移成本，也让用户打开 JSON 能读懂。

---

## 五、本地业务状态机

### 5.1 阈值与常量（`Balance.kt` 集中管理）

```kotlin
object Balance {
    const val YELLOW_AT = 40      // ≥40 黄灯
    const val RED_AT = 80         // ≥80 红灯
    const val GREEN_BACK = 35     // 回滞：<35 才回绿，防止 39/40 抖动
    const val RED_EXIT_AT = 79    // 红灯解除上限
    const val DAILY_GAIN_CAP = 3  // 每日结算最多 +3/分区
    const val STONE_PER_BASELINE = 3
    const val STONE_PER_ADVANCED = 5
    const val EMERGENCY_DRIFT_MILLI = 30   // 应急日 +0.3
    const val LEVEL_PASS_RATE = 0.80f
    const val GRACE_DAYS = 7
    const val EVENT_MIN_GAP_H = 8
    const val EVENT_MAX_PER_DAY = 2
}
```

### 5.2 分区状态机

| 转移 | 触发条件 | 副作用 |
|---|---|---|
| GREEN → YELLOW | `erosion ≥ 40` | 首页角标 + 呼吸动画；详情页出现"只改 1 个变量"提示 |
| YELLOW → GREEN | `erosion < 35` | 角标消失（35–39 为回滞带，保持原状态，防阈值抖动） |
| YELLOW → RED | `erosion ≥ 80` | 写入 `redTriggeredAt`；全屏强制弹窗；**全部任务打卡锁定** |
| RED → RED（ack） | 用户滚动到底并点"我已阅读并确认" | 写 `redAckAt`，解锁操作；**状态仍为 RED，侵蚀不变，打卡 Δ 恒为 0** |
| RED → YELLOW | ① 已就医 `medicalConfirmedAt != null` ② 距 `redTriggeredAt ≥ 72h` ③ 侵蚀经正规来源降至 < 80 | 记录 `RED_CLAMP`，写故事集；红灯标记解除 |
| RED → GREEN | **不允许直接跳转** | 必须先经过 YELLOW，避免"一键回血"的错觉 |

```kotlin
object ZoneStateMachine {

    /** 纯函数，唯一的状态判定入口。state 不允许从外部直接赋值。 */
    fun compute(erosion: Int, medicalConfirmed: Boolean): ZoneState = when {
        erosion >= Balance.RED_AT -> ZoneState.RED
        erosion >= Balance.YELLOW_AT -> ZoneState.YELLOW
        erosion < Balance.GREEN_BACK -> ZoneState.GREEN
        // 35..39 的回滞区：保持上一次状态，由调用方传入 prev 决定
        else -> ZoneState.GREEN   // 保守：回滞区默认绿，实际用 computeWithPrev
    }

    fun computeWithPrev(erosion: Int, prev: ZoneState): ZoneState = when {
        erosion >= Balance.RED_AT -> ZoneState.RED
        erosion >= Balance.YELLOW_AT -> ZoneState.YELLOW
        erosion < Balance.GREEN_BACK -> ZoneState.GREEN
        else -> if (prev == ZoneState.YELLOW) ZoneState.YELLOW else ZoneState.GREEN
    }
}

class ErosionEngine(private val clock: GameClock) {

    /**
     * 全 App 唯一侵蚀写入口。
     * 返回 Outcome.Rejected 时调用方必须静默失败并记录审计，不得弹"操作成功"。
     */
    fun apply(
        save: GameSave,
        zoneId: ZoneId,
        deltaMilli: Int,                 // 千分之一单位，1000 = 1 点侵蚀
        source: DeltaSource,
        opId: String
    ): Outcome<ErosionResult> {
        if (opId in save.appliedOps) return Outcome.Rejected(REASON_DUPLICATE)

        val zone = save.zone(zoneId)
        val effective = when {
            // 红线：红灯期间，任何"打卡类/事件类"减免一律归零，只允许非负
            zone.state == ZoneState.RED &&
                source in setOf(TASK_BASELINE, TASK_ADVANCED, EVENT_CHOICE) &&
                deltaMilli < 0 -> 0

            // 红线：红灯期间任务打卡彻底无效（连正向增也不接受来自打卡的正值）
            zone.state == ZoneState.RED && source == TASK_BASELINE -> 0
            zone.state == ZoneState.RED && source == TASK_ADVANCED -> 0

            // 红灯期唯一允许的大幅下调：检修复盘 / 就医回执
            zone.state == ZoneState.RED && source == MONTHLY_REVIEW -> deltaMilli.coerceAtLeast(-8000)
            zone.state == ZoneState.RED && source == MEDICAL_FOLLOWUP -> deltaMilli.coerceAtLeast(-5000)

            else -> deltaMilli
        }

        var carry = zone.fractionCarry + effective
        var newErosion = zone.erosion + carry.floorDiv(1000)
        carry = carry.mod(1000)

        // 上限：单次变更不得跨过 2 个等级（防一个 bug 直冲红灯）
        newErosion = newErosion.coerceIn(zone.erosion - 15, zone.erosion + 20).coerceIn(0, 100)

        val next = zone.copy(
            erosion = newErosion,
            fractionCarry = carry,
            lastChangedAt = clock.now(),
            redTriggeredAt = if (newErosion >= Balance.RED_AT && zone.redTriggeredAt == null)
                clock.now() else zone.redTriggeredAt,
            stateSnapshot = ZoneStateMachine.computeWithPrev(newErosion, zone.state)
        )

        val events = buildList {
            if (next.state == ZoneState.RED && zone.state != ZoneState.RED)
                add(EngineEvent.RedTriggered(zoneId))
            if (zone.state == ZoneState.RED && next.state == ZoneState.YELLOW)
                add(EngineEvent.RedCleared(zoneId))
        }
        return Outcome.Ok(ErosionResult(next, events))
    }

    /** 红灯解除：三条件同时满足才允许降级，且只看正规来源。 */
    fun tryClearRed(save: GameSave, zoneId: ZoneId): Outcome<Unit> {
        val z = save.zone(zoneId)
        if (z.state != ZoneState.RED) return Outcome.Rejected(NOT_RED)
        val triggerAt = z.redTriggeredAt ?: return Outcome.Rejected(NO_TRIGGER_TS)
        if (clock.now() - triggerAt < 72.hours) return Outcome.Rejected(COOLDOWN)
        if (z.medicalConfirmedAt == null) return Outcome.Rejected(NEED_MEDICAL_CONFIRM)
        if (z.erosion >= Balance.RED_AT) {
            // 只有"已就医 + 观察满 72h"才做状态复位，钳到 79，标记来源 RED_CLAMP
            return apply(save, zoneId, (Balance.RED_EXIT_AT - z.erosion) * 1000,
                DeltaSource.RED_CLAMP, "redclamp:$zoneId:${clock.now()}")
        }
        return Outcome.Ok(Unit)
    }
}
```

**红灯期间允许 / 禁止一览**

| 行为 | 红灯期 | 说明 |
|---|---|---|
| 基础防守勾选 | ❌ 禁止（Δ=0 且 UI 锁定） | 红线第 6 条 |
| 进阶演练 | ❌ 隐藏 | 同任务池 |
| 抉择事件参与 | ⚠️ 允许选择，但**负向减免归零**，正向照常 | 事件是现实记录，不是奖励 |
| 训练记录录入 | ✅ 允许（记录事实） | 锐痛会继续 +侵蚀 |
| 月度检修提交 | ✅ 允许，可 −8（30 天 1 次） | 唯一大幅下调入口 |
| 就医回执 + 医嘱执行 7 天 | ✅ 允许，−5（最多 3 次） | 需 `medicalConfirmedAt` |
| 基石消费 | ✅ 允许（仅皮肤/知识扩展） | 与侵蚀无关 |
| 皮肤/故事解锁 | ✅ 允许 | 无数值加成 |

### 5.3 关卡达成率

```kotlin
object LevelEngine {

    /**
     * 关键设计：分母按"当天模式应有的基础项数"动态累加。
     * 应急日的 required = 2（而非 5），所以开应急不会被 80% 卡死；
     * 但分子/分母都只算 BASELINE，进阶演练永不影响通关。
     */
    fun attainment(level: LevelProgress): Float {
        val required = level.cycles.sumOf { it.required }
        if (required == 0) return 0f
        val done = level.cycles.sumOf { it.done.coerceAtMost(it.required) }
        return done.toFloat() / required
    }

    /** 只有"周期已走完真实 14 天"才结算，禁止提前判定，也禁止手动快进。 */
    fun trySettle(save: GameSave, level: LevelProgress, today: LocalDate): LevelProgress {
        val end = LocalDate.parse(level.endDate)
        if (today <= end) return level                     // 周期未满
        val rate = attainment(level)
        return when {
            rate >= Balance.LEVEL_PASS_RATE -> level.copy(
                status = LevelStatus.PASSED,
                passedAt = System.currentTimeMillis()
            )
            level.status != LevelStatus.GRACE && level.cycles.size < 14 + Balance.GRACE_DAYS ->
                level.copy(status = LevelStatus.GRACE)     // 进入 7 天补时，不判失败
            else -> level.copy(status = LevelStatus.FAILED_RETRYABLE) // 可重试，不惩罚
        }
    }

    /** 补时期间：原 tally 保留，继续累加，达成率按累计口径计算。 */
    fun graceAttainment(level: LevelProgress) = attainment(level)

    fun unlockNext(save: GameSave, level: LevelProgress): GameSave =
        if (level.status == LevelStatus.PASSED && level.levelId < 6)
            save.copy(levels = save.levels.copy(
                currentLevelId = level.levelId + 1,
                levels = save.levels.levels.map {
                    if (it.levelId == level.levelId + 1) it.copy(status = LevelStatus.ACTIVE) else it
                }))
        else save
}
```

- 周期起点 = 首次进入第 1 关的逻辑日；每关 `endDate = startDate + 13`；下一关 `startDate = 上一关 endDate + 1`，**严格串行，不可并行**。
- 6 关 × 14 天 = 84 天；第 84 天结算通过 → 弹 `筑基时代已完成` → 切 `LevelEra.MAINTENANCE`，首季度评估 `startDate = 第 85 天`。
- 二周目：无周关卡，每 90 天一个季度评估；达成率沿用同一口径（季度内基础项完成率），阈值仍 80%。

### 5.4 离线事件触发

```kotlin
class EventEngine(private val content: ContentRepository, private val clock: GameClock) {

    fun roll(save: GameSave, today: LocalDate): List<PendingEvent> {
        // 1. 冷却与配额（硬闸门）
        if (save.pendingEvents.isNotEmpty()) return emptyList()
        if (save.events.count { it.logicalDate == today.toString() } >= Balance.EVENT_MAX_PER_DAY)
            return emptyList()
        val lastAt = save.events.maxOfOrNull { it.occurredAt } ?: 0L
        if (clock.now() - lastAt < Balance.EVENT_MIN_GAP_H.hours) return emptyList()

        // 2. 候选池过滤（guard 是纯函数，便于单测）
        val ctx = EventContext(
            today = today,
            zones = save.zones.associate { it.zoneId to it.state },
            inEmergency = save.emergency.isOn(today),
            inExamPeriod = save.emergency.periods.any { it.contains(today) },
            daysSinceTraining = save.daysSinceLastTraining(today),
            recentPain = save.training.any { it.sharpPain && it.withinDays(today, 3) },
            era = save.levels.era,
            levelId = save.levels.currentLevelId
        )
        val pool = content.events.filter { it.guard(ctx) && it.id !in save.recentTemplateIds(14) }
        if (pool.isEmpty()) return emptyList()

        // 3. 概率闸门：状态越差越容易触发，但绝不制造焦虑（上限 85%）
        val redCount = ctx.zones.count { it.value == ZoneState.RED }
        val yellowCount = ctx.zones.count { it.value == ZoneState.YELLOW }
        val p = (0.35f + 0.06f * yellowCount + 0.10f * redCount).coerceAtMost(0.85f)

        // 4. 确定性随机：同一天同一存档只抽一次，杀进程重进不会重抽（防刷/防"读档"）
        val seed = ("${save.saveId}:$today").hashCode().toLong()
        val rng = Random(seed)
        if (rng.nextFloat() > p) return emptyList()

        // 5. 加权抽取：按基础权重 × 状态放大 × 情境加成 × 疲劳衰减
        val weighted = pool.map { t ->
            var w = t.baseWeight.toFloat()
            t.zoneBias.forEach { (z, boost) ->
                w *= when (ctx.zones[z]) {
                    ZoneState.RED -> boost * 2.0f
                    ZoneState.YELLOW -> boost
                    else -> 1f
                }
            }
            if (t.tags.contains("exam") && ctx.inExamPeriod) w *= 2.5f
            if (t.tags.contains("pain") && ctx.recentPain) w *= 4.0f
            if (t.tags.contains("social") && ctx.inEmergency) w *= 0.4f
            w
        }
        val picked = weightedPick(pool, weighted, rng) ?: return emptyList()

        return listOf(PendingEvent(
            pendingId = Ids.uuid(),
            templateId = picked.id,
            rolledAt = clock.now(),
            seedKey = "$seed:${picked.id}",
            expiresAt = clock.now() + 24.hours
        ))
    }
}
```

- 触发时机：①冷启动进入 `home`；②任一次任务提交后；③训练保存后。三处均走同一 `roll()`，靠冷却与 `pendingEvents` 天然去重。
- 过期：`pendingEvents.expiresAt < now` → 归档为"未处理"写入日历（灰点），不施加任何惩罚，也不补发。
- 事件不做"每天必弹"，宁可三天没有。

### 5.5 时间防篡改

```kotlin
class ClockGuard(private val store: SaveStore) {

    data class Verdict(val effectiveNow: Long, val tamper: TamperInfo?)

    /**
     * effectiveNow 是全局唯一"游戏时间"，所有关卡周期、冷却、逻辑日计算只能用它，
     * 业务代码禁止直接调用 System.currentTimeMillis()（detekt 规则强制）。
     */
    fun evaluate(clock: ClockState): Verdict {
        val wall = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()          // 开机以来毫秒，重启归零
        val offsetSec = TimeZone.getDefault().rawOffset / 1000
        val tzChanged = offsetSec != clock.lastZoneOffsetSec

        val backwards = wall < clock.maxWallSeen - 5.minutes
        val forwardJump = !tzChanged && (wall - clock.lastWall) -
            (elapsed - clock.lastElapsedRealtime) > 10.minutes
        val rebooted = elapsed < clock.lastElapsedRealtime

        val tamper = when {
            // 时区真实变更（±整小时且偏移吻合）不算作弊，做一次性豁免但进度仍不跳
            tzChanged && abs((wall - clock.lastWall) - offsetSecDiff(clock, offsetSec)) < 2.minutes ->
                TamperInfo(Kind.OFFSET_JUMP, wall, clock.maxWallSeen, exempted = true)

            backwards -> TamperInfo(Kind.BACKWARD, wall, clock.maxWallSeen, exempted = false)
            forwardJump -> TamperInfo(Kind.FORWARD, wall, clock.maxWallSeen, exempted = false)
            else -> null
        }

        // 核心规则：游戏时间 = max(历史最大值, 当前值)；回拨/前跳都不推进进度
        val effective = if (tamper != null && !tamper.exempted)
            clock.maxWallSeen else maxOf(clock.maxWallSeen, wall)

        return Verdict(effective, tamper)
    }

    fun persist(clock: ClockState, v: Verdict): ClockState = clock.copy(
        maxWallSeen = v.effectiveNow,
        lastWall = System.currentTimeMillis(),
        lastElapsedRealtime = SystemClock.elapsedRealtime(),
        lastZoneOffsetSec = TimeZone.getDefault().rawOffset / 1000,
        tamperCount = clock.tamperCount + if (v.tamper?.exempted == false) 1 else 0,
        lastTamperAt = v.tamper?.let { System.currentTimeMillis() } ?: clock.lastTamperAt,
        lastTamperKind = v.tamper?.kind?.name ?: clock.lastTamperKind
    )
}
```

- 检测点：`Splash`、`MainActivity.onResume`、**每次写存档前**（最后一道闸）。
- 发现篡改：`UiBlock.TimeTamper` 抢占（低于红灯），弹窗**不阻断使用**；`GameClock.now()` 之后一律返回 `effectiveNow`，直到系统时间重新追上 `maxWallSeen`。
- 频繁篡改（`tamperCount ≥ 3`）时，日历顶部加一行常驻小字：`游戏时间以 2026年11月13日 为基准`，不封禁。
- 补录窗口：篡改恢复后 24 h 内允许对"被冻结的日期"补录一次任务（仅 1 次，写审计），避免真实用户因换机/刷机被永久锁死。

### 5.6 月度检修报告（硬约束 ≤2 条建议）

```kotlin
class ReportAdvisor(private val content: ContentRepository) {

    /**
     * 输出不变量：
     * 1) suggestions.size <= 2，无论命中多少规则；
     * 2) 两条建议必须来自不同分区，且不互为冲突（如"多睡"与"早起训练"）；
     * 3) 命中红旗（锐痛/持续失眠/情绪失控等手册列明项）时，第一条强制替换为就医导航引用；
     * 4) 绝不生成任务清单，只给"一个动作 + 一个先不做"。
     */
    fun generate(answers: ReviewAnswers, zones: List<FortressZone>): ReportResult {
        val hits = content.reviewRules
            .map { it to it.score(answers, zones) }
            .filter { it.second >= it.first.threshold }
            .sortedByDescending { it.second }

        if (hits.isEmpty()) return ReportResult(emptyList(), redFlagHit = false)

        val redFlag = content.redFlagRules.firstOrNull { it.matches(answers) }
        if (redFlag != null) {
            val medical = content.suggestionOf(redFlag.suggestionId)  // 指向"就医导航"
            return ReportResult(listOf(medical), redFlagHit = true)
        }

        val first = hits.first().first
        val second = hits.drop(1).firstOrNull { cand ->
            cand.first.zone != first.zone &&
            !cand.first.conflictsWith(first) &&
            cand.second >= first.threshold * 0.8
        }?.first

        return ReportResult(
            suggestions = listOfNotNull(first, second).map { it.toSuggestion() },  // 最多 2
            redFlagHit = false
        )
    }
}

// 单条建议渲染模板（UI 与 PDF 共用）
// 标题：只改一件事 · 睡眠
// 原文：[[MANUAL:review.sleep.anchor]]（≤60 字摘录）
// 这周只做：[[MANUAL:review.sleep.do]]
// 这周先不做：[[MANUAL:review.sleep.skip]]
```

### 5.7 每日结算（离线补算）

```kotlin
/**
 * App 不是常驻服务，所有"每日"逻辑必须在下次打开时补算。
 * 从 save.clock 的最后结算日逐日推进到 today（上限 120 天，超出只做压缩统计）。
 */
fun settleDays(save: GameSave, from: LocalDate, to: LocalDate): GameSave {
    var s = save
    var d = from
    while (d <= to) {
        val rec = s.dailyRecords.find { it.logicalDate == d.toString() }
        val mode = if (s.emergency.isOn(d)) DayMode.EMERGENCY else DayMode.NORMAL
        val required = if (mode == DayMode.EMERGENCY) 2 else 5
        val done = rec?.baselineDone ?: 0

        // 漏做惩罚：每漏 1 项 +1，单日单分区上限 +3
        val missed = (required - done).coerceAtLeast(0)
        if (missed > 0) {
            s.zones.forEach { z ->
                val perZoneMiss = minOf(missed, Balance.DAILY_GAIN_CAP)
                s = applyQuiet(s, z.zoneId, perZoneMiss * 1000, DAILY_SETTLEMENT)
            }
        }
        // 连续 3 日全漏：一次性 +2（不是崩溃，只是提醒）
        if (missed == required && s.consecutiveZeroDays(d) >= 3)
            s.zones.forEach { s = applyQuiet(s, it.zoneId, 2000, DAILY_SETTLEMENT) }

        // 应急漂移：+0.3/天，全分区，累计上限 +6/周期
        if (mode == DayMode.EMERGENCY)
            s.zones.forEach { s = applyQuiet(s, it.zoneId, Balance.EMERGENCY_DRIFT_MILLI, DAILY_SETTLEMENT) }

        s = s.markSettled(d)
        d = d.plusDays(1)
    }
    return s
}
```

- `settleDays` 用 `applyQuiet`（不做弹窗、不发事件），结算完统一重算一次红灯队列。
- 单次补算超过 120 天：只保留区间统计（用于关卡达成率）与最终侵蚀，中间逐日明细折叠为 `YearSummary`。

### 5.8 基石经济（防通胀、防刷）

| 来源 | 数量 | 约束 |
|---|---|---|
| 基础防守单项 | +3 | 每项每日 1 次，幂等键拦截 |
| 进阶演练单项 | +5 | 应急模式下不可得（组已隐藏） |
| 当日基础项全清 | +5 | 每日 1 次 |
| 月度检修提交 | +30 | 每 30 天 1 次，重复提交覆盖不叠加 |
| 关卡通关 | +80 | 一次性 |
| 成就解锁 | +20 ~ +60 | 一次性 |
| 事件选择 | 0 | **事件不给基石**，避免"为了奖励选坏选项" |

- 全部消费仅限：皮肤（120/260/480/800）、知识库扩展（0，v1 全免费，仅留接口）、故事集扩展（0）。
- 上限保护：单日最多 +40；`wallet.spent` 只增不减，便于审计。

---

## 六、关键弹窗完整文案

> 全部文案入 `strings.xml`（见 6.5），长文本（手册摘录）走 `assets/content`。以下为最终中文文案，`[[MANUAL:*]]` 为待回填槽位。

### 6.1 红灯强制弹窗（不可关闭、不可跳过）

```
标题：  ⚠️ 你的「{zoneName}」已经亮红灯
副标：  这不是游戏失败，是身体在发信号

正文第一段：
你在「{zoneName}」的长期负荷记录，已经连续超出安全范围。
本App不会、也不能替你判断病情。它只会做一件事：把该看的信息摆到你面前。

正文第二段（灰色小字）：
下面这段内容摘自《男性长期保养手册 · 就医导航》，请完整读一遍再继续。

── 手册原文区（可滚动，需滚到底）──
[[MANUAL:medical.red_alert.{zoneId}]]
── 原文区结束 ──

底部提示（滚动到底后浮现）：
读完之后，你需要做三件事：
1. 今天起，暂停「{zoneName}」相关的所有训练与挑战安排；
2. 按上面的指引判断是否需要线下就诊；
3. 就诊后回到堡垒，在「{zoneName}」详情页点「我已就医」。

[ 查看完整就医导航 ]        [ 我已阅读并确认 ]   ← 主按钮，滚动到底才可点
（无关闭按钮，无"稍后再说"，返回键无效）

确认后的 Toast：
已记录。红灯不会消失，它会一直亮到你真的处理完现实里的问题。

确认后首页该分区常驻条：
🔴 红灯观察中 · 任务打卡不产生任何减免 · 已就医？点这里
```

**要点**：文案里不出现任何诊断、用药、剂量、疗程表述；一切医学内容来自 `[[MANUAL:...]]`；"红灯不会消失"必须在确认后再次强调，避免用户误以为点完就恢复。

### 6.2 时间篡改警告（不阻断，仅告知）

```
标题：  ⏱ 时间校验提醒

正文（第一句为 PRD 原文，逐字不改）：
检测到设备系统时间发生跳变，为保证游戏公平，关卡进度不会跟随修改后的时间推进，请使用现实时间体验。

正文补充：
本次进度将按历史有效时间 {effectiveDate} 继续计算。
如果你刚跨时区出行或手动校准过时间，可以点「这是时区/校时变更」，我们只做一次记录，不会影响你的存档。

[ 这是时区/校时变更 ]        [ 我知道了 ]   ← 主按钮
```

- 只在 `tamper.kind != OFFSET_JUMP(exempted)` 时弹；同一会话最多 1 次，`tamperCount` 累加但不阻断。
- 若 `tamperCount ≥ 3`，正文尾部追加一行：`（已记录 {n} 次时间跳变。这不影响你使用，只影响进度推进。）`

### 6.3 首次启动风险提示（Onboarding 第 4 页）

```
标题：  开始之前，请先读这三段

段一（数据）：
这是一个完全离线的单机App。没有账号，没有服务器，没有任何人会看到你记录的东西。
也正因为如此——卸载App、清除App数据、换手机不导出，都会让你的全部进度永久消失。
请每隔一段时间，在「设置 → 导出存档」里存一份 JSON 到自己放心的地方。

段二（它是什么）：
这里没有虚拟角色，也没有打怪升级。
你看到的六个分区，颜色来自你自己填的睡眠、训练、饮食和身体感受。
堡垒不会替你变好，它只是把你已经做过的事，画成一张你能看懂的地图。

段三（它不是什么）：
红灯不是游戏惩罚，也不会被任何打卡、道具、点数消除。
红灯只说明一件事：这个分区需要现实里的处理，必要时是去医院。
本App不提供诊断，也不替代医生。

□ 我已理解：卸载或清除数据会丢失全部进度，我会自己导出备份。
□ 我已理解：本App不提供医疗诊断，红灯时我会优先处理现实问题。

[ 进入堡垒 ]   ← 两项都勾选后可点
```

常驻横幅（首页顶部，不可关闭）：
```
⚠️ 本为单机离线App，请定期手动导出备份存档，卸载/清除App数据会丢失全部进度    [去备份]
```

### 6.4 其余必要弹窗（同样属于"关键弹窗"）

**应急堡垒模式开启**
```
标题：开启应急堡垒模式？
正文：开启后，「进阶演练」整组会隐藏，只保留「基础防守」的最低执行项。
     关卡达成率按应急标准计算，不会因此判你失败。
     但应急模式不是免死金牌：连续开启时，侵蚀仍会缓慢上涨。
     建议在考试周、出差、生病这类真的忙不过来的日子用。
[ 取消 ]   [ 开启 ]
```

**关闭应急模式**
```
标题：结束应急模式？
正文：关闭后，「进阶演练」会重新出现。不用全部做完，它本来就不影响通关。
[ 再撑几天 ]   [ 结束应急 ]
```

**导入存档（覆盖确认）**
```
标题：导入会覆盖当前进度
正文：导入后，当前的堡垒状态、打卡记录、故事与成就都会被文件里的内容替换。
     当前存档会先自动备份一份（save.pre-import.json），但那份备份只能在文件管理里找到。
     确定要导入吗？
[ 取消 ]   [ 我已备份，继续导入 ]
```

**清除全部数据（三重确认）**
```
第一次：
标题：清除全部本地数据
正文：这会删除你的存档、打卡记录、故事、成就、基石和所有设置，且无法撤销。
[ 取消 ]   [ 我了解，继续 ]

第二次：
标题：真的要继续吗？
正文：删除后没有"恢复"按钮。如果你还没导出备份，现在退出还来得及。
[ 返回 ]   [ 仍然继续 ]

第三次（输入确认）：
标题：请输入「确认清空」
输入框占位：确认清空
[ 取消 ]   [ 永久删除 ]   ← 文案完全匹配才可点
```

**训练关节锐痛（保存前拦截）**
```
标题：你标记了关节锐痛
正文：锐痛不是酸痛。继续按原计划训练，通常不会让它变好。
     建议今天先停下这个动作，记录发生的位置和程度。
     如果疼痛持续、肿胀或影响日常活动，请按「就医导航」处理。
[ 返回修改 ]   [ 仍要保存记录 ]
```

**存档损坏**
```
标题：存档读取失败
正文：文件可能在上次写入时被打断了。我们已经把它另存为 save.corrupt.{ts}.json，没有删除。
     你可以试试自动备份，或者导入自己的备份文件。
[ 从自动备份恢复 ]   [ 导入备份文件 ]   [ 重新开始 ]
```

**导入失败**
```
标题：这个文件读不了
正文：可能是文件不完整、不是本App的存档，或者来自更新版本（存档版本 {v}，当前支持 ≤ {cur}）。
     你的当前进度没有被改动。
[ 知道了 ]
```

### 6.5 strings.xml 关键片段

```xml
<string name="red_alert_title">⚠️ 你的「%1$s」已经亮红灯</string>
<string name="red_alert_subtitle">这不是游戏失败，是身体在发信号</string>
<string name="red_alert_ack">我已阅读并确认</string>
<string name="red_alert_after_toast">已记录。红灯不会消失，它会一直亮到你真的处理完现实里的问题。</string>

<string name="time_tamper_title">⏱ 时间校验提醒</string>
<!-- 该句为产品硬性要求，逐字不可改 -->
<string name="time_tamper_body">检测到设备系统时间发生跳变，为保证游戏公平，关卡进度不会跟随修改后的时间推进，请使用现实时间体验。</string>
<string name="time_tamper_ok">我知道了</string>
<string name="time_tamper_tz">这是时区/校时变更</string>

<string name="onboarding_risk_line1">我已理解：卸载或清除数据会丢失全部进度，我会自己导出备份。</string>
<string name="onboarding_risk_line2">我已理解：本App不提供医疗诊断，红灯时我会优先处理现实问题。</string>
<string name="backup_banner">⚠️ 本为单机离线App，请定期手动导出备份存档，卸载/清除App数据会丢失全部进度</string>
```

---

## 七、开发注意事项与边界 Case

### 7.1 开发注意事项（12 条硬约束）

1. **时间只能有一个入口**。业务层禁止直接 `System.currentTimeMillis()`，统一 `GameClock.now()`（返回 `effectiveNow`）。用 detekt 自定义规则 + CI grep 双重拦截。
2. **侵蚀只能有一个写入口**。`ErosionEngine.apply()`。任何 `zone.copy(erosion = ...)` 出现在 `domain/engine` 之外即视为缺陷。
3. **状态不落库为唯一真相**。`stateSnapshot` 仅供 UI 快速渲染，每次加载必用 `erosion` 重算，防止用户改 JSON 后 UI 与逻辑分裂。
4. **禁用浮点存侵蚀**。内部用"千分之一整数 + carry"表示，避免 0.1+0.2 累积漂移导致关卡判定偏差。
5. **关卡判定必须在周期走完后**。判断依据用 `logicalDate` 而非时间戳差值，避免夏令时/时区造成 13 天或 15 天。
6. **逻辑日 04:00 分界**。`logicalDate(now) = if (hour < 4) today-1 else today`。跨零点打卡不会算到第二天，保护熬夜用户。
7. **不补打卡、不改历史**。历史日只读；唯一例外是时间篡改恢复后的 24h 补录窗口，且必须写审计。
8. **模态必须可恢复**。`PendingEvent` 落库而非只存内存；进程被杀后重进仍能弹；`UiBlock` 状态需能由存档重建。
9. **所有长文本外置**。叙事、事件、知识库不硬编码在 Kotlin 里；`assets/content/*.json` 需有 schema 校验单测（缺 key、超长、空串都算失败）。
10. **字体必须内置**。PDF 与 Compose 标题字体均打包 `noto_sans_sc_subset`，禁止 `Typeface.DEFAULT` 出中文。
11. **色彩不能是唯一信息通道**。三态同时用颜色 + 图标（🟢/⚠️/🔴）+ 文字标签，满足色觉障碍可用性；对比度 ≥ 4.5:1。
12. **不引入任何可能联网的依赖**。连图片库都不引（见 1.5），依赖白名单在 CI 中做校验（`./gradlew dependencies` 输出与白名单 diff，不一致即 fail）。

### 7.2 边界 Case 清单

| # | 场景 | 现象 | 处理策略 | 是否阻断 |
|---|---|---|---|---|
| 1 | 00:00–04:00 打卡 | 归属哪天 | 逻辑日 04:00 分界，算前一天 | 否 |
| 2 | 跨零点连续勾选 | 两次提交落到不同 logicalDate | 每次提交独立计算，允许 | 否 |
| 3 | 用户回拨系统时间 | `maxWallSeen` > now | `effectiveNow = maxWallSeen`，进度冻结，弹 6.2 | 否 |
| 4 | 用户前跳 30 天 | 直接跳过 2 个关卡 | 前跳判定 + 进度不推进；但**允许真实补算**：若 `AUTO_TIME=1` 且差值 < 8h，按正常补算 | 否 |
| 5 | 跨时区飞行 | 偏移差 = 整数小时 | 标记 `OFFSET_JUMP(exempted)`，只记审计不弹窗，进度仍不跳 | 否 |
| 6 | 设备重启 | `elapsedRealtime` 归零 | `rebooted` 分支只比较 wall vs maxWallSeen，不误判 | 否 |
| 7 | 手动开启自动校时 | 时间被系统小幅修正（<10 min） | 容忍阈值内不触发 | 否 |
| 8 | 写入中途被杀死 | `save.json` 半截 | 先写 tmp + fsync + rename；启动清理 tmp；CRC 失败回退 bak | 启动时阻断到恢复页 |
| 9 | 存档被用户手改 | JSON 非法 / 侵蚀 999 | 解析失败→恢复页；数值越界→钳制 0..100 并写审计 | 视情况 |
| 10 | 导入更高版本存档 | `schemaVersion > CURRENT` | 拒绝导入，提示"来自更新版本"，当前存档不动 | 是（该操作） |
| 11 | 导入超大文件 | 100 MB JSON | 先查 `size > 8MB` 直接拒绝，不解析 | 是 |
| 12 | 重复导入同文件 | 进度被覆盖两次 | 覆盖前先存 `save.pre-import.json`，二次确认 | 是（需确认） |
| 13 | 相册图被删除 | `loadThumbnail` 抛异常 | 占位图 + "图片已失效，重新选择"，不删记录 | 否 |
| 14 | 相册 Uri 权限被回收 | `SecurityException` | 同上，提示重新授权 | 否 |
| 15 | 存储空间不足 | PDF/JSON 写入 `IOException` | 捕获 → "存储空间不足，清理后重试"，不产生半截文件 | 是（该操作） |
| 16 | 用户取消 SAF | `resultCode = RESULT_CANCELED` | 静默返回，不 Toast 报错 | 否 |
| 17 | 同分区连续两次红灯 | 弹窗重复 | `redAckAt != null` 时不重复弹，只在首页常驻条提示 | 否 |
| 18 | 6 个分区同时红灯 | 6 个弹窗叠罗汉 | 合并为 1 个，列表逐个勾选，全部确认后统一解锁 | 是 |
| 19 | 红灯弹窗中杀进程 | ack 丢失 | 未 ack 则下次启动重新弹；已 ack 则不重复 | 否 |
| 20 | 事件与红灯同时待处理 | 谁先 | `RedAlert > TimeTamper > Event`，事件排队不丢 | 是 |
| 21 | 事件过期 | 24h 未处理 | 归档为"未处理"灰点，无惩罚，不补发 | 否 |
| 22 | 同一天杀进程重进 | 事件被重抽 | 种子 = `saveId:logicalDate`，结果确定 | 否 |
| 23 | 连点提交按钮 | 基石翻倍 | `opId` 幂等 + 按钮 400 ms 去抖 | 否 |
| 24 | 应急模式跨关卡边界 | 周期首日处于应急 | 当天 `required=2`，分母按天累加，不重算历史 | 否 |
| 25 | 应急模式长期开启 | 用户靠应急躺赢 | 连续 >14 天：首页提示"应急不应成为常态"；侵蚀 +0.3/天 | 否 |
| 26 | 忙碌期区间重叠 | 两个 period 交叉 | 取并集，`isOn` 用 `any`；删除时按 id 精确删 | 否 |
| 27 | 关卡补时期间又开学 | 补时与下关冲突 | 补时期间下一关不解锁，时间轴显示"补时中 3/7" | 否 |
| 28 | 关卡失败 | 用户以为要重来 | 状态 `FAILED_RETRYABLE`，可重跑同一关，已获得基石不回收 | 否 |
| 29 | 二周目切换 | 关卡页无内容 | `era = MAINTENANCE` 时渲染季度评估卡，非空态 | 否 |
| 30 | 系统字体放大 200% | 布局溢出 | 全用 `sp` + `IntrinsicSize` + 关键卡 `heightIn(min)`，不用固定 dp 高度 | 否 |
| 31 | 深色模式 | 手绘插图发灰 | 插图提供 day/night 两套 WebP；侵蚀条用 token 色 | 否 |
| 32 | 小屏 320dp | 首页六分区挤压 | 全景图 `aspectRatio(3/4)` + 可横向微滚，热区最小 44dp | 否 |
| 33 | TalkBack | 插图无描述 | 每分区 `contentDescription = "睡眠中枢，黄灯，侵蚀 63"`；弹窗 `paneTitle` | 否 |
| 34 | 分屏/折叠屏 | 布局错乱 | `configChanges` 已声明，Compose 响应式；极端比例下允许滚动 | 否 |
| 35 | 时区变更导致 `LocalDate` 不一致 | 存档日期与显示不符 | 一律存 ISO 字符串，读取时不做时区换算 | 否 |
| 36 | 用户把系统语言改成英文 | 中文硬编码错乱 | v1 只提供 zh-CN，`resConfigs("zh")`，不声明其他语言 | 否 |
| 37 | 存档 3 年后膨胀 | 启动变慢 | 年报压缩 + 分段加载（日历按月懒加载） | 否 |
| 38 | 用户改 JSON 把基石改 99999 | 经济崩坏 | 允许（单机自由），但皮肤仍顺序解锁，不做完整性校验打断 | 否 |

---

## 八、禁止实现清单（红线，逐条复述 + 工程化保障）

| # | 红线 | 工程化保障手段 |
|---|---|---|
| 1 | ❌ 禁止任何网络请求、埋点、统计、广告、内购、付费、抽奖 | Manifest 不声明 `INTERNET`（无 socket 能力）；依赖白名单 CI 校验；`usesCleartextTraffic=false`；无任何 `http` 字面量（CI grep 拦截）；无支付/广告 SDK |
| 2 | ❌ 禁止基石/任何游戏道具降低侵蚀、消除红灯 | `Wallet` 与 `ErosionEngine` 无调用关系（架构层隔离，`EconomyEngine` 不可 import `ErosionEngine`）；单测断言 `spendStones()` 不改变任何 `erosion` |
| 3 | ❌ 禁止虚拟促睾、补肾、保健品、药剂类道具 | 无 `Item` 实体；补剂参考库为只读文本，无购买/评分/推荐指数；内容 JSON schema 禁止出现 `price`/`buy`/`dose` 字段 |
| 4 | ❌ 禁止排行榜、PVP、社交聊天、玩家数据对比 | 无账号体系、无 `userId`、无任何多人数据结构；`GameSave` 无 `friends`/`rank` 字段 |
| 5 | ❌ 禁止靠改游戏内参数直接改善堡垒状态 | 侵蚀唯一写入口 `ErosionEngine.apply()`；无调试面板；`stateSnapshot` 加载时必重算；不提供"重置侵蚀"入口 |
| 6 | ❌ 禁止红灯通过打卡自动解除 | `apply()` 内硬编码：RED 状态下 `TASK_BASELINE/ADVANCED` 的 Δ 恒为 0；解除需 `medicalConfirmed && ≥72h`；红灯期间任务区 UI 直接 disabled |
| 7 | ❌ 禁止完美主义成就（全勤/零侵蚀/从不熬夜） | 成就表（附录 B）已逐条评审；`AchievementEngine` 不提供 `streak==N` 类型条件；代码审查 checklist 含此项 |
| 8 | ❌ 禁止编造手册以外的养生说法 | 所有健康文案走 `[[MANUAL:*]]` 槽位；`content` JSON 校验：每个 `manualAnchor` 必须能在手册索引中命中，未命中即编译期（CI）失败；文案评审双人签核 |

**Code Review Checklist（每次 PR 必过）**

- [ ] 没有新增 `uses-permission`
- [ ] 没有新增第三方依赖（或已在白名单评审通过）
- [ ] 没有 `System.currentTimeMillis()` 直接调用（除 `ClockGuard`）
- [ ] 没有绕过 `ErosionEngine` 写 `erosion`
- [ ] 没有新增可被玩家触发、且能让红灯变绿的操作
- [ ] 新增文案不含"治疗/治愈/根治/壮阳/补肾/提升睾酮"等词（CI 关键词表拦截）
- [ ] 新增成就条件不含"连续 N 天不中断""零""全勤"

---

## 附录 A：内容表（关卡 / 皮肤）

**筑基时代 6 关（每关 14 天，串行）**

| 关 | 名称 | 解锁分区 | 通关条件 | 叙事槽位 |
|---|---|---|---|---|
| 1 | 熄灯协议 | 🛌 睡眠中枢 | 基础防守达成率 ≥80% | `[[MANUAL:story.level.1]]` |
| 2 | 负荷契约 | 💪 肌力库房 | 同上 | `[[MANUAL:story.level.2]]` |
| 3 | 配给清单 | 🥗 营养食堂 | 同上 | `[[MANUAL:story.level.3]]` |
| 4 | 外壁维护 | 🛡 体表防线 | 同上 | `[[MANUAL:story.level.4]]` |
| 5 | 降噪程序 | 🧠 精神中枢 | 同上 | `[[MANUAL:story.level.5]]` |
| 6 | 结构加固 | 🦴 体态骨架 | 同上 | `[[MANUAL:story.level.6]]` |

**皮肤（顺序解锁，纯视觉）**：`默认夯土`(0) → `青石垒砌`(120) → `木构回廊`(260) → `雾中灯塔`(480) → `星夜要塞`(800)。每套仅替换全景底图 + 分区插画配色，**不改变任何图标语义、不改变侵蚀条颜色映射**（否则影响可读性）。

---

## 附录 B：成就表（全部反完美主义）

| ID | 名称 | 条件 | 叙事槽位 |
|---|---|---|---|
| ach_first_light | 第一次熄灯 | 完成任一睡眠类基础任务 | `[[MANUAL:story.ach.first_light]]` |
| ach_took_break | 该停就停 | 首次开启应急模式并连续使用 ≥3 天 | 同上模式 |
| ach_came_back | 断签之后回来了 | 连续漏打卡 ≥5 天后再次提交任务 | 同上模式 |
| ach_yellow_one | 黄灯只改一件事 | 黄灯状态下 7 天内只提交 1 条调整 | 同上模式 |
| ach_went_hospital | 去了一趟医院 | 完成一次"我已就医"确认 | 同上模式 |
| ach_stop_pain | 疼就停 | 首次因关节锐痛主动终止训练 | 同上模式 |
| ach_let_go | 把进阶放下了 | 应急模式下完整度过一周 | 同上模式 |
| ach_read_nav | 读过就医导航 | 完整读完 4 个 Tab 的就医导航 | 同上模式 |
| ach_backup | 给未来的自己留了备份 | 首次成功导出存档 | 同上模式 |
| ach_30_days | 记了 30 天，不连续也算 | 累计 30 个有记录的逻辑日 | 同上模式 |
| ach_era2 | 维稳时代开局 | 完成第 6 关 | 同上模式 |
| ach_review_2 | 两次检修 | 完成 2 次月度检修 | 同上模式 |

---

## 附录 C：事件库结构（示例 6 条，共需 ≥24 条）

```json
{
  "id": "ev_exam_night",
  "title": "期末备考之夜",
  "tags": ["exam", "sleep", "mind"],
  "baseWeight": 10,
  "zoneBias": { "SLEEP": 1.6, "MIND": 1.4 },
  "guard": "inExamPeriod || levelId>=2",
  "body": "[[MANUAL:event.exam_night.body]]",
  "options": [
    { "id": "opt_a", "text": "通宵刷完这一章", "delta": { "SLEEP": 6, "MIND": 4 },
      "hint": "[[MANUAL:event.exam_night.opt_a.hint]]" },
    { "id": "opt_b", "text": "定 90 分钟，到点就睡", "delta": { "SLEEP": -2, "MIND": -1 },
      "hint": "[[MANUAL:event.exam_night.opt_b.hint]]" },
    { "id": "opt_c", "text": "先睡 4 小时，早上再补", "delta": { "SLEEP": 3 },
      "hint": "[[MANUAL:event.exam_night.opt_c.hint]]" }
  ]
}
```

| 事件 | 触发情境 | 选项数 | 说明 |
|---|---|---|---|
| 期末备考之夜 | 考试周标记 | 3 | 睡眠 vs 精神的典型权衡 |
| 朋友聚餐邀约 | 周五/周末 | 3 | 酒精与饮食，不做道德评判 |
| 训练后身体刺痛 | 训练后 24h | 2 | 唯一高概率直通红灯的事件 |
| 连续加班的第 5 天 | 二周目 | 3 | 久坐 + 睡眠挤压 |
| 体检报告上的一行字 | 月度检修后 | 3 | 引导至就医导航 |
| 室友半夜打游戏 | 睡眠中枢黄灯 | 2 | 环境约束类，无"完美解" |

**事件设计原则**：每个选项的 `hint` 必须来自手册原文；至少一个选项是"短期舒服/长期变差"，且**不标注哪个"正确"**；不出现"你应该"。

---

## 附录 D：需回填的手册文本槽位（编码前必须清零）

| 槽位 | 出处 | 用途 |
|---|---|---|
| `[[MANUAL:medical.red_alert.{zoneId}]]` ×6 | 手册"就医导航" | 红灯弹窗正文 |
| `[[MANUAL:zone.{zoneId}.one_thing]]` ×6 | 手册对应章节 | 黄灯单变量提示 |
| `[[MANUAL:task.{taskId}]]` ×N | 手册"懒人底线 5 项"及进阶项 | 任务标准 + 问号跳转 |
| `[[MANUAL:review.{ruleId}]]` ×N | 手册"月度复盘自查表" | 检修建议原文摘录 |
| `[[MANUAL:training.deload]]` | 手册训练章节 | 力量下滑提示 |
| `[[MANUAL:event.{id}.body/.hint]]` ×≥72 | 手册相关章节 | 事件描述与选项提示 |
| `[[MANUAL:story.level.{1..6}]]` / `story.ach.*` | 原创叙事（不含医学断言） | 通关与成就故事 |
| `[[MANUAL:kb.{tab}.{entryId}]]` ×N | 手册四大知识库 | 知识库正文 |

CI 校验：`ContentSchemaTest` 遍历 `assets/content/*.json`，任何未替换的 `[[MANUAL:` 前缀即测试失败，**禁止带槽位出包**。

---

## 附录 E：验收清单（DoD）

- [ ] 飞行模式下全流程可走通（新手引导 → 6 关 → 二周目 → 季度评估 → PDF 导出）
- [ ] Manifest 中无 `INTERNET`，`aapt dump permissions` 输出仅 `VIBRATE`（或为空）
- [ ] 首次启动无任何系统权限弹窗
- [ ] 红灯分区在任务页为 disabled，且点选无任何侵蚀变化（单测覆盖）
- [ ] 消费基石后所有分区 `erosion` 不变（单测覆盖）
- [ ] 系统时间回拨 30 天：进度条不动，弹 6.2 文案（逐字比对）
- [ ] 杀进程后重启：待处理事件、红灯 ack 状态、当日勾选全部还原
- [ ] 导出 JSON → 清空数据 → 导入 → 全量状态一致（字段级 diff 为空）
- [ ] PDF 中文无方框、分页正确、页脚页码连续
- [ ] 200% 字体、深色模式、320dp 小屏无截断
- [ ] TalkBack 可完整走完"红灯 → 阅读 → 确认"链路
