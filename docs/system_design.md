# FortressLife v4.0 · APK 森林 UI 重构 + 前后端联调修复
## 系统设计与任务分解（Architecture Design & Task Decomposition）

> 团队：`software-fortresslife` ｜ 阶段：第 2 阶段（Task #2）｜ 撰写：高见远（Gao，架构师）
> 上游输入：`01-PRD.md`（507 行，许清楚 / PM）+ 主理人对 Q1～Q10 的正式裁决 + 工程硬约束
> 本文件状态：**只做设计，不含实现代码**；所有结论均已对仓库源码逐份实读核对
> 设计基准（唯一）：`FortressLife/server/web/`（index.html + assets/style.css + assets/app.js + README.md）
> 交付路径：`D:/FortressLife/.workbuddy/software-company/02-Design.md`（本文件）
> 附加产出：`docs/system_design.md`（同文副本）、`docs/class-diagram.mermaid`、`docs/sequence-diagram.mermaid`

---

## 交付要求对照表（便于主理人逐项验收）

| 主理人交付要求 | 落点 |
|---|---|
| 1. 实现方案 + 框架选型（沿用 Kotlin 2.0 + Compose M3 / 零依赖 ES module + 原生 CSS / FastAPI；明确不新增框架与依赖） | §1、§6 |
| 2. 文件清单（逐文件相对路径 + 新增/修改/只读/禁止改动，覆盖指定全部文件） | §2 |
| 3. 数据结构与接口（Mermaid 类图：浅/深 17 令牌、组件签名与入参、GroveEngine→UI 映射） | §3 + `docs/class-diagram.mermaid` |
| 4. 程序调用流程（Mermaid 时序图：① 点树→BottomSheet 数据链 ② Web→Caddy/uvicorn→后端→渲染，含 401 refresh、409 分类） | §4 + `docs/sequence-diagram.mermaid` |
| 5. 有序任务列表（阶段一/阶段二分组、依赖关系、每步验收点；P-01～P-13 逐条；修复顺序） | §7 |
| 6. 依赖包列表（无新增 + 复用清单） | §6 |
| 7. 共享知识 / 跨文件约定（8 项） | §8 |
| 8. 待明确事项（含建议默认值，不阻塞） | §5 |
| 补充：WCAG 令牌兼容策略 + 逐 token 对比度 | §3.2 |
| 补充：遗留项（golden 未重生成 + 可执行命令） | §11 |
| 补充：受限验收说明与可执行验证命令 | §10、§11 |

---

## 0. 设计输入与裁决落地索引

### 0.1 已逐份实读的输入（不是从 PRD 推断）

| 类别 | 文件 / 目录 | 实读得到的关键事实 |
|---|---|---|
| PRD | `.workbuddy/software-company/01-PRD.md` | 视觉令牌表、组件尺寸表、21 条 route、20 个 API 调用点、P-01～P-13、A-01～A-09、Q1～Q10 |
| 设计基准 | `server/web/index.html`（255 行）、`assets/style.css`（399 行）、`assets/app.js`（762 行） | 5 视图 + sheet/modal/toast/loading + 胶囊 TabBar；`app.js` 全部调用点与渲染函数 |
| 工程约定 | `02_Source/fortresslife/CLAUDE.md` | 时间纪律、32 张 golden、字体子集 1960 字符、红线网关、UI 约定 |
| UI 主题 | `ui/theme/{Color,DarkColor,DataColors,DesignTokens,Theme,Type}.kt` | `FortressPalette` 常量名集合、`FortressColors` 22 字段、`DesignTokens` 刻度、`Theme.kt` 的 `shapes = shapes` |
| UI 组件 | `ui/components/Common.kt`、`Modals.kt`、`components/data/*` | `FortressBottomBar(currentRoute, onSelect)`、`bottomNavItems` 5 项标签、`ConfirmDialog`、强制三弹窗 |
| UI 屏幕 | `ui/screens/*.kt`（12 个）、`ui/nav/FortressNav.kt`（443 行） | 21 条 composable route、`mainRoutes`、模态优先级、各 Screen **公开签名** |
| 森林引擎 | `domain/grove/GroveEngine.kt`、`ui/screens/GroveScreen.kt`（464 行） | `TreeArt(stage, health, modifier, animate)` 已是纯 Canvas；`GroveSceneCard` 是内部 private |
| 数据模型 | `data/model/GameModels.kt`（723 行） | `ZoneId` 六枚举中文名、`Wallet`、`DailyTaskRecord.stonesEarned`、`TaskItemRecord.erosionDelta/doneAt/done`、`stoneGrants`、`audit` |
| 经济账本 | `domain/economy/StoneLedger.kt` | `grant()` 只写 `wallet` + `stoneGrants`（opId 列表），**不产生逐条石头流水** |
| 守卫测试 | `UiDesignGuardTest.kt`、`RedLineStaticTest.kt`、`ScreenShotsTest.kt` | WCAG 确定性校验口径、裸色值扫描范围、UI 层禁系统时钟、32 张 golden 直接调用 Screen composable |
| 构建脚本 | `app/build.gradle.kts`（343 行） | `verifyOffline` 扫 `src/` 全部 `.kt/.java/.json` 的 `https?://`（含注释）；依赖白名单前缀 |
| 后端 | `server/api/app/{main,config,schemas,grove}.py`、`routers/*`、`game_engine.py` 关键行 | CORS 仅 `cors_origins` 非空时挂载；409 `detail.error`；`lock_reason` 为 `tasks_locked: ...` / `level_locked`；`/game/state` 含 `tasks_lock_reason` |
| 后端测试 | `server/api/tests/conftest.py` + 13 个 `test_*.py` | `client` fixture、`make_save`、`push_save`、`auth_headers` 可直接复用 |
| 文档 | `README.md`（根 / 02_Source / server / server/web）、`04_Docs/FortressLife_v3.0_UI改造方向.md`、`server/.env.example`、`infra/caddy/Caddyfile` | 根 README 第 3 行旧六分区文案；文档 curl 示例用 `:8080/auth/*`（错）；`.env.example` 只有单端口 CORS 示例 |

### 0.2 主理人 Q1～Q10 裁决 → 设计落点（不得再改）

| 裁决 | 设计落点 |
|---|---|
| **Q1 → A+** | 21 route 字符串/数量/层级、`mainRoutes` 全不变；底栏仅 `home` 标签「今日」→「森林」，其余保留；外观换 Web 悬浮胶囊（§3.4 `CapsuleTabBar`）；`home` 按 Web 主干组织，App 特有功能全部收进「更多记录」可折叠区（§3.5、§7 T03） |
| **Q2 → 抽取共享（禁止复制粘贴）** | 新建 `ui/components/forest/`，`TreeArt` 与 `ForestScene` 上移为共享 composable；`home` 与 `grove` 共用同一实现；`grove` route 保留（§2、§3.4、§7 T02） |
| **Q3 → 共享 `AdviceCard`** | `ui/components/forest/AdviceCard.kt`，供 `ReviewReportScreen` 与 `KnowledgeScreen` 复用；不新建一级页、不接服务端建议引擎（§3.4、§7 T02/T03） |
| **Q4 → 本地真实留痕 + 不得编造** | **实读结论见 §3.6**：本地有逐条「任务完成」留痕，但**没有逐条「±石头金额」流水**；因此设计为「钱包摘要 + 按逻辑日聚合的真实留痕 + 陈述句空态」，明确禁止反推（§3.6、§7 T03） |
| **Q5 → P0 深色范围扩大** | 5 个一级页 + `tasks` + `report/{reportId}` + `knowledge` + `records`（石头账本）+ `settings` + 树详情 Sheet / 确认 Modal / Toast / Loading 全部深色化；其余 route 列 P1（§7 T03、§8.7） |
| **Q6 → 保留字体资产** | `Type.kt` **只读不改**；仅沿用已有 `fontFeatureSettings = "tnum"`；新增中文文案逐字核对 1960 子集（§8.2 给出可执行的静态自检脚本） |
| **Q7 → 优先 Web/配置/文档** | 阶段二修复顺序固定：文档/配置/CORS → `app.js` 状态码与时区 → 必要时最小改后端 + 补 pytest（§7 T04/T05） |
| **Q8 → 以 `ZoneId` 枚举为准** | 修根 `README.md` 第 3 行（及 `02_Source/fortresslife/README.md` 同类表述）；不动枚举与存档（§7 T01） |
| **Q9 → 本次不重生成 golden** | 单列遗留项 + 可执行命令；**禁止**删除/弱化 golden 断言；新增 `04_Docs/FortressLife_v4.0_森林UI设计说明.md`，v3.0 文档保留为历史（§2、§11） |
| **Q10 → 受限验收** | Android 侧静态验证；后端侧 Python 3.13.14 实跑；交付说明标注「APK 未编译 / golden 未重生成 / 真机项未验证」（§10、§11） |

### 0.3 工程硬约束 → 设计对策（逐条）

| # | 硬约束 | 设计对策 |
|---|---|---|
| 1 | UI 层禁 `System.currentTimeMillis()` / `LocalDate.now()` / `YearMonth.now()` | 全部日期取 `LocalGameToday.current`（`MainActivity` 提供 `ui.today`）；账本时间取存档内已存的 `logicalDate` / `doneAt` 并用 `Instant` 静态格式化；场景时段变化（P2）本次不实现（§8.5） |
| 2 | 改 Composable 公开签名波及 32 张 golden | **所有 Screen / `FortressBottomBar` / `GroveEntryCard` / `TreeArt` / `ConfirmDialog` 公开签名一律不变**；换皮靠「theme 令牌替换 + 新增独立森林组件 + Screen 内部重组组合」（§1.4、§7）。确需改签名的影响与替代方案列在 §5 待明确项 U-1 |
| 3 | `UiDesignGuardTest` WCAG 确定性校验；`--muted` 白底 3.4:1 不达标 | 令牌兼容策略 + **逐 token 对比度全表**（§3.2）：`Muted` 加深至 `#5f7268`（三底 4.63/5.13/4.87）、`Accent` 取 `--green-deep #1f7d54`（白字 5.10）、`GreenInk` 加深至 `#196b47`（胶囊底 5.28）；**不放宽任何断言** |
| 4 | 零 URL 字面量含注释；后端修复隔离在 `server/` | `verifyOffline` 扫 `app/src/**` 全部 `.kt/.java/.json`；新增森林组件连注释都不写 `http(s)://`；所有 URL 只出现在 `server/` 下的文档/Web 源码（§8.9） |
| 5 | 不引入任何新 Gradle 依赖；场景必须原生 Canvas 自绘 | `ForestScene` / `TreeArt` 全部 `androidx.compose.foundation.Canvas` + `Path`/`Brush`/`drawCircle`；禁 WebView、位图、第三方图表库（§1.2、§6） |
| 6 | impeccable 品质 | 天空渐变 + 三层山丘 + 太阳 + 两朵错速漂移云 + 六树错峰轻摇晃；`withered` 标签用 `--amber`，只有 RED 徽章用红；禁 Material 默认卡片模板 / 渐变滥用 / emoji / 卡片堆叠（§3.4、§8.4） |
| 7 | 触控目标 ≥44dp | Web 的 42/40/36 → App 48/44/44dp；`DesignTokens.Touch.Min/Comfortable` 保持 44/48 不变（守卫断言）（§3.4、§8.6） |
| 8 | 全简体中文、禁完美主义表达、错误只陈述事实 | 新增文案白名单 + 自检脚本（§8.3、§8.2）；复用现有 `ContentIntegrityTest` 违禁词红线 |

### 0.4 总体结论

**不做新框架、不做新依赖、不改数据层、不改任何 Screen 公开签名。** 阶段一是「令牌替换 + 新增 `ui/components/forest/*` + 在现有 Screen 内重组组合」的纯表现层换皮；阶段二是「文档/配置 → `app.js` → 必要时最小后端」的契约修复。两阶段**并列交付**，共用一份静态自检清单（§10.1），在缺 Android 工具链的本机以静态验证 + 后端实跑为主。

---

# Part A · 系统设计

## 1. 实现方案与框架选型

### 1.1 核心技术难点（按风险排序）

| # | 难点 | 本质 | 对策 |
|---|---|---|---|
| D1 | **32 张 golden 直接调用 Screen composable** | 改签名 → 全量截图用例编译失败；本机无 JDK17/SDK 无法重新生成基线 | 全链路签名冻结；换皮只在函数体内替换组合与颜色来源 |
| D2 | **`UiDesignGuardTest` 按常量名解析 `Color.kt`/`DarkColor.kt`** | 新色板必须保留 `Ink/InkSoft/Accent/GreenInk/...` 等常量名，且所有硬编码组合过 4.5:1 / 3:1 / 2.5:1 | 只换色值不换名；先用 WCAG 公式离线求解全表（§3.2），再落盘 |
| D3 | **`--muted` / `--green` / `--green-deep` 三处 Web 原值在 App 侧不达标** | 白底 3.42 / 白字 3.37 / 胶囊底 4.15 | 三处分别做「最接近色加深」「按钮底用 `--green-deep`」「胶囊文字加深 2 阶」，不改测试 |
| D4 | **`UiDesignGuardTest` 的裸色值扫描覆盖整个 `ui/`** | 新增森林组件若写 `Color(0xFF...)` 立刻失败；现有 `GroveScreen.kt` 的 `TreeArt` 已含裸色值（历史隐患） | 场景色全部下沉到 `Color.kt` / `DarkColor.kt`（豁免名单内）；抽取 `TreeArt` 时顺手消除裸色值 |
| D5 | **深色残留** | 旧页面直接引用 `FortressPalette.*`（静态浅色），深色模式下仍是浅色 | P0 页面把直接引用改为 `LocalFortressColors.current.*`；P1 剩余 route 同类替换（§8.7） |
| D6 | **`verifyOffline` 扫 `src/**` 含注释的 URL** | 后端修复若误写进 App 侧（哪怕是注释）即破红线 | 阶段二文件白名单严格限定在 `server/`；静态自检第一条即 URL 扫描 |
| D7 | **「与 Web 一致」与「现有功能零回归」的张力** | Web 5 视图 vs App 21 route | Q1 A+：home 主干按 Web，App 特有功能折进「更多记录」；route 全保留 |
| D8 | **石头账本不得编造数据** | 本地没有逐条石头金额流水 | 按逻辑日聚合真实字段（§3.6） |
| D9 | **字体子集不可重跑** | 本机缺 fontTools 与源字体 | 新增文案全部由「已出现过的汉字」组成，用字符集并集自检（§8.2） |
| D10 | **前后端契约的多处口径不一致** | 状态码/时区/空值/路径 | 阶段二按「复现—修复—回归」逐条闭环（§7.2） |

### 1.2 框架与库选型（**沿用既有，零新增**）

| 层 | 选型 | 理由（含禁止项） |
|---|---|---|
| Android App | **Kotlin 2.0 + Jetpack Compose（Material3）**，单模块 `:app`，手写 `AppContainer` ServiceLocator | 既有工程；`minSdk 26 / targetSdk 35 / compileSdk 35 / JDK 17 / Gradle 8.9`。**不引入** Vite/React/MUI/Tailwind、不引入 DI、不引入图表库、不引入 WebView、不引入位图资源 |
| 森林绘制 | `androidx.compose.foundation.Canvas` + `Path` / `Brush.verticalGradient` / `Brush.radialGradient` / `drawCircle` / `drawOval` / `drawRoundRect` / `graphicsLayer` + `rememberInfiniteTransition` | 已在 `GroveScreen.kt` 验证可用；零新依赖；深浅色场景值由 `ForestSceneColors` 注入 |
| 动效 | Compose `animateFloat` / `infiniteRepeatable` + `DesignTokens.Motion`；减少动效由系统动画缩放开关驱动 | 不引入 Lottie / 动效库 |
| 主题 | `FortressTheme`（`CompositionLocalProvider(LocalFortressColors)` + `MaterialTheme(colorScheme/typography/shapes)`） | 已有机制；扩展 `FortressColors` 字段即可，不动 `Theme.kt` 的结构断言 |
| Web | **零依赖 ES module（`app.js`） + 原生 CSS（`style.css`） + 静态 HTML** | 既有；无 node_modules / 无打包器 / 无 CDN |
| 后端 | **FastAPI（Python 3.12 目标 / 本机 3.13.14 可跑）+ SQLAlchemy + Pydantic + uvicorn + Caddy** | 既有 Phase 0–3；CORS 用 FastAPI 自带 `CORSMiddleware`，不引入新中间件 |
| 测试 | JUnit4 + Truth + Robolectric + Compose UI test（App）；`pytest` + `TestClient`（后端） | 既有；新增 `test_web_contract.py` 复用 `conftest.py` 的 `client` / `auth_headers` / `make_save` / `push_save` |

**架构模式**：App 为 **MVVM + 单向数据流（UDF）**——`GameViewModel` 是唯一状态与动作入口（`StateFlow<UiState>`），UI 只读 `vm.state` 并调用 VM 方法，无 Repository 层之外的网络/后台服务。表现层重构**不触碰** `core/time`、`data/model`、`data/content`、`SaveStore`、`domain/engine`、`domain/economy`、`work/`、`widget/`。Web 为「API 客户端 + 渲染函数 + 事件委托」的轻量 SPA；后端为「router → 纯函数引擎 → ORM」的分层。

### 1.3 分层与改动边界（Mermaid）

```mermaid
flowchart TB
    BASE["设计基准（只读）<br/>server/web/ · style.css · index.html"]
    T["① ui/theme/*<br/>森林浅/深令牌替换 v3.0 极简数据<br/>+ 场景色 + 尺寸刻度"]
    C["② ui/components/forest/*（新增）<br/>ForestScene · TreeArt · ZoneCard<br/>CapsuleTabBar · AdviceCard<br/>StoneLedgerSection · ForestTreeSheet"]
    S["③ 各 Screen 内部重组（签名不变）<br/>home 森林首页 / records 石头账本<br/>tasks · report · knowledge · settings"]
    N["④ Common.kt 底栏外观 + FortressNav.kt Scaffold"]
    FROZEN["冻结层（禁止改动）<br/>GameModels · GroveEngine · domain/engine/*<br/>SaveStore · BackupManager · PdfExporter<br/>StoneLedger · 提醒/小组件 · 红线测试语义"]
    W["阶段二 · server/web/assets/app.js"]
    API["阶段二 · server/api/app/{main,config}.py<br/>server/{README,web/README}.md · .env.example<br/>Caddyfile · tests/test_web_contract.py"]

    BASE -->|"视觉令牌 + 信息架构"| T
    T --> C
    C --> S
    S --> N
    S -.->|"只读调用，不改写"| FROZEN
    N -.-> FROZEN
    W <-->|"20 个调用点契约核对"| API
```

### 1.4 降低编译风险的总体策略（**工程师必须遵守**）

1. **签名冻结**：`HomeScreen` / `GroveScreen` / `RecordsScreen` / `TodayTasksScreen` / `ReviewScreen` / `ReviewReportScreen` / `KnowledgeScreen` / `SettingsScreen` / `SplashScreen` / `OnboardingScreen` / `CalendarScreen` / `HubScreens` / `ZoneDetailScreen` / `FortressBottomBar` / `GroveEntryCard` / `TreeArt` / `ConfirmDialog` 的**公开签名与参数顺序一个字都不改**（`ScreenShotsTest.kt`、`AdaptiveShotsTest.kt`、`DialogShotsTest.kt` 直接按名调用）。
2. **换皮三板斧**：① 替换 `Color.kt` / `DarkColor.kt` 色值；② 新建 `ui/components/forest/` 独立组件；③ 在 Screen 函数体内增删 `item { ... }` / 替换颜色来源。**不删参数、不添必填参数、不改返回类型**。
3. **零新增依赖**：`app/build.gradle.kts` 与 `gradle/libs.versions.toml` **只读**；`verifyOffline` 白名单前缀保持 `androidx.` / `org.jetbrains.kotlinx:` / `junit:` / `com.google.truth:` / `org.robolectric:`。
4. **零裸色值**：`ui/` 下除 `Color.kt`、`DarkColor.kt`、`Art.kt` 外，任何 `.kt` 不得出现 `Color(0x...)`；不得出现 `color = FortressPalette.Green|Yellow|Stone`（`bannedTextColor` 正则）。
5. **零系统时钟**：`ui/` 下任何 `.kt` 不得出现 `LocalDate.now()` / `YearMonth.now()` / `System.currentTimeMillis`。
6. **零 URL**：`app/src/**` 的 `.kt/.java/.json`（含注释）不得出现 `http(s)://`。
7. **每步可静态自检**：每个任务结束跑 §10.1 的 7 条静态检查（Python / Grep，不依赖 Gradle），再进入下一步。

### 1.5 阶段划分

- **阶段一（T01–T03）**：APK UI 重构。产物 D-1～D-5、D-9（文档部分）。
- **阶段二（T04–T05）**：后端 / 接口修复。产物 D-6～D-8。与阶段一**并列**交付，不降级为后续优化（H4）。
- 两阶段共享 §8 跨文件约定与 §10 验收命令。

---

## 2. 文件清单（逐文件相对路径 + 处置标注）

> **路径基准**：以下均相对 `D:/FortressLife/FortressLife/`。
> 缩写：`UI/` = `02_Source/fortresslife/app/src/main/java/com/fortresslife/foundlife/ui/`；
> `TEST/` = `02_Source/fortresslife/app/src/test/java/com/fortresslife/foundlife/`；
> `MODEL/` = `02_Source/fortresslife/app/src/main/java/com/fortresslife/foundlife/data/model/`；
> `DOMAIN/` = `02_Source/fortresslife/app/src/main/java/com/fortresslife/foundlife/domain/`；
> `RES/` = `02_Source/fortresslife/app/src/main/res/`。
> 标注含义：**新增** = 新建文件；**修改** = 改内容；**只读** = 只读取引用、绝不改；**禁止改动** = 红线冻结。

### 2.1 阶段一 · Android App（UI 层）

| 相对路径 | 标注 | 内容与约束 |
|---|---|---|
| `UI/theme/Color.kt` | **修改** | `FortressPalette` 保留全部常量名，色值替换为森林浅色（§3.2）；新增 `ForestSceneLight` object 存放天空/山丘/太阳/云/树冠/树干/落叶色值（**色值只允许出现在本文件、`DarkColor.kt`、`Art.kt`**） |
| `UI/theme/DarkColor.kt` | **修改** | `FortressDarkPalette` 同上换深色值；新增 `ForestSceneDark` object |
| `UI/theme/DataColors.kt` | **修改** | `FortressColors` 扩展 `muted`、`greenDeep`、`scene: ForestSceneColors` 三字段（原 22 字段不删不改名）；同步更新 `LightFortressColors` / `DarkFortressColors` 构造；`LocalFortressColors` 保持不变 |
| `UI/theme/ForestTokens.kt` | **新增** | `ForestTokens` 数据类（浅/深两套 17 令牌）+ `LightForestTokens` / `DarkForestTokens` 实例 + `ForestSceneColors` 数据类；**只引用 `Color.kt`/`DarkColor.kt` 常量，本文件不得写 `Color(0x...)`** |
| `UI/theme/DesignTokens.kt` | **修改** | 在现有对象内**追加** `Radius.Scene=26.dp`、`Radius.Panel=20.dp`、`Radius.Sheet=26.dp`、`Radius.Modal=22.dp`、`Layout.TabBarHeight=62.dp`、`Layout.SceneMinHeight=260.dp`、`Layout.SceneMinHeightCompact=230.dp`、`Motion.SwayMs=8000`、`Motion.DriftMs=60000`；**原有 `Touch.Min=44.dp`、`Touch.Comfortable=48.dp`、`MaxContentWidth=600.dp`、`PillPercent=50`、`FastMs=150` 一字不改**（守卫断言） |
| `UI/theme/Theme.kt` | **修改** | `lightColorScheme` / `darkColorScheme` 指向新 `FortressPalette` / `FortressDarkPalette`；`shapes = shapes`、`darkColorScheme(`、`darkTheme: Boolean` 三处断言字符串必须保留 |
| `UI/theme/Type.kt` | **只读** | Q6：保留 Noto Sans SC + IBM Plex Mono 子集与 `fontFeatureSettings = "tnum"`；不重跑子集、不引入字体 |
| `UI/components/forest/ForestScene.kt` | **新增** | 天空渐变 + 三层山丘 + 太阳 + 两朵错速漂移云 + 说明胶囊 + 六树容器；`home` 与 `grove` 共用（Q2） |
| `UI/components/forest/TreeArt.kt` | **新增** | 从 `GroveScreen.kt` **抽取** `TreeArt`（签名不变，`phaseIndex` 用**带默认值的新增参数**，见 §5 U-1），颜色改从 `ForestSceneColors` 取，消除裸色值 |
| `UI/components/forest/ZoneCard.kt` | **新增** | 六分区卡：名称 + 状态徽章（中文「绿灯/黄灯/红灯」+ ●▲■）+ 健康条 + 阶段/健康值元信息 |
| `UI/components/forest/CapsuleTabBar.kt` | **新增** | 悬浮胶囊外观（999 圆角 / bottom 12dp / 半透明 + blur / 62dp 高 / 5 项等分 / 选中 `--green-soft` 底 + `--green-deep` 字）；`Role.Tab` + `selected` 语义 |
| `UI/components/forest/ForestTreeSheet.kt` | **新增** | `ModalBottomSheet` 顶部 26dp 圆角：插画 90dp + 3 项 KV + 该分区任务 + 红灯说明 |
| `UI/components/forest/AdviceCard.kt` | **新增** | 共享建议卡（Q3）：标题 / 分区 / 可信度 / 理由 / 行动 / 来源 / 采纳·先不用 |
| `UI/components/forest/StoneLedgerSection.kt` | **新增** | Q4 石头账本：钱包摘要 + 按逻辑日聚合的真实留痕 + 陈述句空态（§3.6） |
| `UI/components/forest/ForestChrome.kt` | **新增** | `QuickActions`（3 胶囊）、`MoreRecordsSection`（可折叠）、`ForestTopBar`（品牌 + 2 chips + 刷新）、`ForestToast`（胶囊 Snackbar / `LiveRegionMode.Polite`）、`ForestSpinner`（34dp）、`ForestSkeleton`（骨架屏）、`ForestConfirmDialog`（22dp 二次确认） |
| `UI/components/Common.kt` | **修改** | `bottomNavItems` 仅把 `home` 标签「今日」→「森林」（route 与图标不变）；`FortressBottomBar(currentRoute, onSelect)` **签名不变**，函数体改为调用 `CapsuleTabBar`；`ZoneState.color()/softColor()/textColor()` 改从 `FortressPalette` 新值取（保持纯函数形态）；`FortressCard`/`StatePill`/`ErosionBar` 颜色来源改 `LocalFortressColors`（P0 深色化） |
| `UI/components/Modals.kt` | **修改** | `ConfirmDialog` / `InfoDialog` / `TamperDialog` / `EventDialog` 深色化（改 `LocalFortressColors`）；`RedAlertDialog` 的 RED header 保留红色（状态语义），底与文字走主题色；**`paneTitle` / `statusBarsPadding()` 断言字符串保留**；所有 Dialog 签名不变 |
| `UI/screens/HomeScreen.kt` | **修改** | `HomeScreen` 签名不变；内部重组为 Web 主干 + 「更多记录」折叠区（§3.5）；`SplashScreen` / `OnboardingScreen` 换皮且签名不变；`GroveEntryCard` 签名不变、改为复用 `ForestScene` 缩略 |
| `UI/screens/GroveScreen.kt` | **修改** | 删除私有 `GroveSceneCard` 与内联 `TreeArt` 实现，改为调用共享 `ForestScene` / `TreeArt` / `ZoneCard`；`GroveScreen(save, bundle, onBack, onZoneClick)` 与 `GroveEntryCard(save, bundle, onClick)` 签名不变；`grove` route 保留 |
| `UI/screens/RecordsScreen.kt` | **修改** | 签名不变；在「检修」之后新增 `item { StoneLedgerSection(save, vm.content) }`（`bundle` 通过新增的 `LocalContentBundle` 或直接由 `save`+静态内容包获取，见 §5 U-3）；整体深色化 |
| `UI/screens/TaskScreen.kt` | **修改** | `TodayTasksScreen` / `NewTaskSheet` / `ZoneDetailScreen` 签名不变；任务行、徽章、任务按钮（minHeight 44dp）、新建 BottomSheet 换皮 + 深色化；补陈述句空态 |
| `UI/screens/ReviewScreen.kt` | **修改** | `ReviewScreen` / `ReviewReportScreen` 签名不变；报告建议块改用共享 `AdviceCard`（`Suggestion.headline` / `doThisWeek` / `skipThisWeek` / `manualAnchor`→`bundle.knowledgeByAnchor()` 依据）；PDF 导出 / 采纳行为不变 |
| `UI/screens/KnowledgeScreen.kt` | **修改** | 签名不变；手册锚点建议改用共享 `AdviceCard`；五分栏 / 全局搜索 / 「搜索标题或正文」断言字符串保留；深色化 |
| `UI/screens/HubScreens.kt` | **修改** | `FortressHubScreen` / `MeHubScreen` 签名不变；换皮 + 深色化 |
| `UI/screens/SettingsScreen.kt` | **修改** | 签名不变；本地等价能力（导出备份 / 导入存档 / 导出纸质模板 / 提醒开关 / 清空所有数据 / 关于）保留；**不新增**账号 / 服务器地址 / 退出 / 删除账号（H2）；深色化 |
| `UI/screens/CalendarScreen.kt` | **修改** | 签名不变；P0 深色化（Q5 覆盖范围含 `records`/`knowledge`/`settings`，日历列 P1，但为避免浅色残留建议一并换 `c.*`） |
| `UI/screens/TrainingScreen.kt` | **修改** | `TrainingScreen` / `LevelsScreen` / `LevelDetailScreen` 签名不变；P1 深色化 |
| `UI/screens/StoriesScreen.kt` / `SkinsScreen.kt` | **修改** | 归入 `KnowledgeScreen.kt` / `TaskScreen.kt` 同文件处理，签名不变；P1 深色化 |
| `UI/nav/FortressNav.kt` | **修改** | 21 条 route 字符串 / 数量 / 层级 / `mainRoutes` / 模态优先级（红灯 > 时间篡改 > 事件）**全不变**；`Scaffold(containerColor = FortressPalette.Paper)` → `LocalFortressColors.current.canvas`；`bottomBar` 仍调 `FortressBottomBar`；`RecoveryScreen` 保留「不会自动清空数据」文案并深色化；`vm.dismissEvent(...)` 断言字符串保留 |
| `UI/GameViewModel.kt` | **只读** | 全部业务动作与 `UiState.today` 只读调用；不改 |
| `UI/art/Art.kt` | **只读** | 允许放色值的三个文件之一；不改 |
| `MainActivity.kt`（`UI/../`） | **只读** | `LocalGameToday provides ui.today` 是时间源唯一入口；`MaterialTheme.colorScheme.background` / `DesignTokens.Layout.MaxContentWidth` 断言保留 |
| `MODEL/GameModels.kt` | **禁止改动** | `GameSave` schema v3、`ZoneId` 枚举与中文名、`Wallet`、`DailyTaskRecord`、`TaskItemRecord`、`Balance` 常量 |
| `DOMAIN/grove/GroveEngine.kt` | **禁止改动** | 本地森林推导纯函数；只读调用 |
| `DOMAIN/economy/StoneLedger.kt` | **禁止改动** | Q4 结论依据；只读 |
| `DOMAIN/engine/*`、`data/SaveStore.kt`、`data/BackupManager.kt`、`data/PdfExporter.kt`、`core/time/*`、`work/*`、`widget/*`、`data/content/*` | **禁止改动** | H1 冻结层 |
| `RES/font/*`、`RES/values/*`、`RES/drawable-nodpi/*` | **只读** | 字体资产保留；新增文案不引入子集外汉字；`UiDesignGuardTest` 校验 6 张矢量插画存在 |
| `app/src/main/AndroidManifest.xml` | **禁止改动** | 权限集合不变（A-01/A-02） |
| `app/build.gradle.kts`、`gradle/libs.versions.toml` | **只读** | 零新增依赖；`verifyOffline` 白名单与断言字符串保留 |
| `TEST/**/*.kt`（含 `ScreenShotsTest.kt`、`AdaptiveShotsTest.kt`、`DialogShotsTest.kt`、`UiDesignGuardTest.kt`、`RedLineStaticTest.kt`、`ContentIntegrityTest.kt`） | **禁止改动** | 红线测试语义与 golden 断言**不得弱化或删除**（A-07）；本次不重生成 golden（Q9） |

### 2.2 阶段一 · 文档

| 相对路径 | 标注 | 内容 |
|---|---|---|
| `04_Docs/FortressLife_v4.0_森林UI设计说明.md` | **新增** | Q9：新旧令牌映射全表、组件清单、深浅色取值、动效与减少动效、触控目标、文案口径、**遗留项**（golden 未重生成 + 命令）、受限验收说明 |
| `04_Docs/FortressLife_v3.0_UI改造方向.md` | **只读** | Q9：保留为历史记录，不改 |
| `README.md`（`D:/FortressLife/README.md`，仓库根） | **修改** | Q8：第 3 行「睡眠、运动、饮食、用眼、口腔、心理」→ 以 `ZoneId` 枚举为准的「睡眠中枢 / 肌力库房 / 营养食堂 / 体表防线 / 精神中枢 / 体态骨架」；不动枚举与存档 |
| `02_Source/fortresslife/README.md` | **修改** | 同类旧六分区表述同步（若存在）；文档索引追加 v4.0 条目 |

### 2.3 阶段二 · Web / 后端（**完全隔离在 `FortressLife/server/` 下**）

| 相对路径 | 标注 | 内容 |
|---|---|---|
| `server/web/assets/app.js` | **修改** | P-03/04/05/06/07/08/09/10/11/12/13 全部落点；`apiBase()` / `api()` / `ApiError` / `boot()` / `render*` 契约修复 |
| `server/web/index.html` | **修改（最小）** | 仅为 P-05 增加「加载失败可重试」容器、P-13 增加「仅显示最近 N 条」提示元素、P-12 补齐或清理 `#refresh-spin` 引用对应的 id；不改 5 视图结构与 CSS 类名 |
| `server/web/assets/style.css` | **只读** | 仅当新增失败态元素需要样式时**最小追加**（P-05）；`prefers-reduced-motion` / `focus-visible` / 420px / 200% 规则不动 |
| `server/web/README.md` | **修改** | P-01/P-02：`CORS_ORIGINS` 覆盖 devPorts 全部端口；curl 示例改为 `/api/*`（同源）或 `:8000`（跨端口）；明确双路径 |
| `server/README.md` | **修改** | P-02：全部 curl 示例（`auth/register`、`sync/push`、`sync/pull`、`content/publish`、`game/*`、`notifications/*`、`health`）统一为 `/api/*` 或 `:8000`；补「同源走 `/api/*`、本地跨端口走 `:8000`」说明 |
| `server/.env.example` | **修改** | P-01：补 `CORS_ORIGINS` 完整 devPorts 示例并说明「生产留空」 |
| `server/api/app/config.py` | **修改（最小，需补 pytest）** | P-01：新增 `DEFAULT_DEV_CORS_ORIGINS` 常量（127.0.0.1 + localhost × `3000/5173/5500/8080/8081/8090`）；**`cors_origins` 默认值仍为 `""`**（生产安全不变）；`is_production` / `validate_production_settings` 不动 |
| `server/api/app/main.py` | **修改（最小，需补 pytest）** | P-01：CORS 挂载条件改为「`cors_origins` 非空 **或** `environment == development`（后者用 `DEFAULT_DEV_CORS_ORIGINS`）」；生产仍只认显式配置；`allow_credentials=False`、方法/头白名单不变 |
| `server/infra/caddy/Caddyfile` | **修改（仅注释/文档性）** | P-02：补注释说明 `handle /api/*` + `uri strip_prefix /api` 与 `apiBase()` 默认 `/api` 的对应关系；**路由行为不改**（`:80` 块、`try_files … /index.html` 全保留） |
| `server/api/tests/test_web_contract.py` | **新增** | 20 个调用点契约、CORS development/production 行为、409 `detail.error` 分类、422 错误体结构、日期字段口径、`/api` 前缀说明的回归断言；复用 `conftest.py` 的 `client` / `auth_headers` / `make_save` / `push_save` |
| `server/api/tests/conftest.py` | **只读** | 复用现有 fixture，不改 |
| `server/api/app/game_engine.py` | **禁止改动** | Q7：引擎规则、`lock_reason`、`effect_if_done` 语义一律不动（只读用于核对 P-06/P-07） |
| `server/api/app/grove.py` | **禁止改动** | 阶段阈值不动 |
| `server/api/app/game_save.py` | **禁止改动** | schema 校验不动（只读用于 P-08 前端预校验） |
| `server/api/app/suggestions.py` | **禁止改动** | 确定性算法不动 |
| `server/api/app/content_validation.py`、`server/api/alembic/*`、`server/api/app/schemas.py`、`server/api/app/routers/*` | **只读** | 已发布内容版本 v1/v2 append-only、Alembic 迁移、响应 schema、路由定义不动；仅当 §7.2 判定为「后端契约缺陷」时才走 §5 U-4 的最小改动流程并补 pytest |
| `server/api/app/{deps,security,database,models}.py` | **禁止改动** | 鉴权与数据层不动 |

> **隔离红线**：上表中所有含 URL 的文件都在 `server/` 下。`02_Source/fortresslife/app/src/**` 内任何 `.kt/.java/.json`（含注释）不得出现 `http(s)://`、账号、token、baseUrl、服务器配置。

---

## 3. 数据结构与接口

### 3.1 森林视觉令牌（浅 / 深两套 17 token）

`ForestTokens`（`UI/theme/ForestTokens.kt`，`@Immutable data class`）持有 17 个颜色/阴影语义令牌；`LightForestTokens` / `DarkForestTokens` 为两个实例，值全部引用 `Color.kt` / `DarkColor.kt` 常量。另有 `ForestSceneColors` 承载场景专用色（CSS 中硬编码、必须一并移植），以及 `ForestMetrics` 承载尺寸/字体。

| # | Token | 浅色 | 深色 | 对应 Web 变量 | 用途 |
|---|---|---|---|---|---|
| 1 | `bg` | `#eef5ef` | `#101916` | `--bg` | 页面底 |
| 2 | `bg2` | `#e3eee6` | `#0c1311` | `--bg-2` | 背景径向晕染 |
| 3 | `surface` | `#ffffff` | `#182420` | `--surface` | 卡片 / 浮层 / 顶栏底 |
| 4 | `surface2` | `#f6faf7` | `#1d2b26` | `--surface-2` | 次级底 / 输入框 / 进度轨道 / 任务行 |
| 5 | `ink` | `#1f2d27` | `#e8f1ec` | `--ink` | 主文字 |
| 6 | `ink2` | `#4a5c53` | `#b9c9c0` | `--ink-2` | 次要文字 |
| 7 | `muted` | **`#5f7268`**（兼容值，见 §3.2） | `#8ba096` | `--muted` | 辅助文字 |
| 8 | `line` | `#dbe6de` | `#2a3a33` | `--line` | 边框 / 分隔线 |
| 9 | `green` | `#2f9e6e` | `#4fbf8a` | `--green` | 主品牌 / 健康条填充 / 树冠（**图形层**） |
| 10 | `greenDeep` | `#1f7d54` | `#79d3a7` | `--green-deep` | 强调文字 / 选中态 / **主按钮底** |
| 11 | `greenSoft` | `#d7ede1` | `#1e3a2e` | `--green-soft` | 选中底 / 徽章底 |
| 12 | `amber` | `#c98a2e` | `#e0aa5b` | `--amber` | 黄灯 / **需照顾标签** |
| 13 | `amberSoft` | `#f8ecd6` | `#3a2f1c` | `--amber-soft` | 黄灯底 |
| 14 | `red` | `#b4553f` | `#d9826c` | `--red` | 红灯（**仅状态语义，非品牌色**） |
| 15 | `redSoft` | `#f6e2dc` | `#3a2420` | `--red-soft` | 红灯底 |
| 16 | `stone` | `#8a6f4d` | `#c2a780` | `--stone` | 石头 / 账本 |
| 17 | `shadow` / `shadowSm` | `0 10px 30px rgba(31,45,39,.10)` / `0 2px 8px rgba(31,45,39,.07)` | `0 10px 30px rgba(0,0,0,.35)` / `0 2px 8px rgba(0,0,0,.25)` | `--shadow` / `--shadow-sm` | 大浮层 / 卡片（Compose 用 `shadow(elevation)` + `spotColor` 近似） |

**尺寸 / 字体令牌（另列，非 17 色）**：`radius=20dp`、`radiusSm=12dp`、`radiusScene=26dp`、`radiusModal=22dp`、`tabbarH=62dp`、`font` 沿用 `FortressType`（Noto Sans SC 子集 + IBM Plex Mono 子集，`tnum` 已开启）。

**场景专用色（`ForestSceneColors` → `Color.kt` 的 `ForestSceneLight` / `DarkColor.kt` 的 `ForestSceneDark`）**

| 元素 | 浅色 | 深色 |
|---|---|---|
| 天空渐变 | `#d9eddf` 0% → `#cfe8da` 42% → `#bfe0cd` 100% | `#0d1a15` → `#12231b` 45% → `#16291f` |
| 三层山丘 far / mid / near | `#b7dcc5`(.55) / `#9fd0b3`(.8) / `#86c49f` | `#1b332a` / `#1f3b2f` / `#244637` |
| 太阳径向 | `#fff6d8` → `#ffe9a8` 60% → 透明 72%（64dp） | `#f6f0d0` → 透明 62% |
| 云 | `rgba(255,255,255,.6)` | `rgba(255,255,255,.12)` |
| 树冠三色 | `#2f9e6e` / `#38ab79` / `#4cbb8a` | 同（不随深色变） |
| 树干渐变 | `#9b7653` → `#7a5a3a` | 同 |
| `withered` 枝 / 落叶 | `#8a6f52` / `#c9a86a` | 同 |

> **设计裁决（不可协商）**：`withered` 树标签用 `--amber`，只有 RED 状态徽章用 `--red`；不得改成红叉 / 红色枯树 / 「失败」文案。

### 3.2 令牌兼容策略与逐 token WCAG 对比度校验（硬约束 3）

**问题事实（本机用 WCAG 2.1 相对亮度公式实算，与 `UiDesignGuardTest` 同一口径）**：

| Web 原值组合 | 对比度 | 阈值 | 结论 |
|---|---|---|---|
| `--muted #7d8f86` on `--surface #ffffff` | **3.42** | 4.5（正文） | 不达标 |
| `--muted #7d8f86` on `--bg #eef5ef` | **3.08** | 4.5 | 不达标 |
| `--muted #7d8f86` on `--surface-2 #f6faf7` | **3.24** | 4.5 | 不达标 |
| `#ffffff` on `--green #2f9e6e`（`.btn-primary`） | **3.37** | 4.5（反白） | 不达标 |
| `--green-deep #1f7d54` on `--green-soft #d7ede1`（绿灯胶囊） | **4.15** | 4.5 | 不达标 |

**兼容策略（三选三都用，不放宽任何断言）**：

1. **`Muted` 加深到满足 4.5:1 的最接近色 `#5f7268`**（保持 Web 色相，三底 4.63 / 5.13 / 4.87 全达标）。辅助正文一律用 `muted` 或 `inkSoft`（`--ink-2 #4a5c53`，三底 6.43 / 7.13 / 6.76）。**Web 的 `#7d8f86` 只允许用于 ≥18sp 大字或非关键装饰，不作为正文色**——这是「最接近色加深」与「限制用途」双保险。
2. **主按钮底从 `--green #2f9e6e` 改用 `--green-deep #1f7d54`**（白字 5.10）。`--green #2f9e6e` 保留给健康条填充、树冠、选中图形等**图形层**（≥3:1）。视觉仍是低饱和绿，但文字可达 AA。
3. **绿灯胶囊文字 `GreenInk` 从 `--green-deep` 加深 2 阶到 `#196b47`**（在 `--green-soft` 上 5.28）。`YellowInk #6b4a10`、`RedInk #8a3a28`、`StoneInk #5b4630` 同样为「同色相加深版」，专供文字与线形图标。

**`FortressPalette` → Web 令牌映射（保留守卫依赖的常量名）**

| `FortressPalette` 常量 | 浅色值 | 深色值 | 说明 |
|---|---|---|---|
| `Paper` / `DataCanvas` | `#eef5ef` | `#101916` | `--bg` |
| `Surface` / `DataSurface` | `#ffffff` | `#182420` | `--surface` |
| `SurfaceAlt` / `DataSunken` | `#f6faf7` | `#1d2b26` | `--surface-2` |
| `Ink` / `DataInk` | `#1f2d27` | `#e8f1ec` | `--ink` |
| `InkSoft` / `DataInkSoft` | `#4a5c53` | `#b9c9c0` | `--ink-2` |
| `Muted`（新增） | `#5f7268` | `#8ba096` | 兼容值 |
| `Line` / `DataLine` | `#dbe6de` | `#2a3a33` | `--line` |
| `LineStrong` | `#5f7268` | `#8ba096` | 可交互边界（≥3:1） |
| `Accent` | `#1f7d54` | `#79d3a7` | `--green-deep`（主按钮 / 选中 / 焦点） |
| `AccentSoft` | `#d7ede1` | `#1e3a2e` | `--green-soft` |
| `Green` / `Yellow` / `Red` | `#2f9e6e` / `#c98a2e` / `#b4553f` | `#4fbf8a` / `#e0aa5b` / `#d9826c` | 图形层 / 状态色 |
| `GreenSoft` / `YellowSoft` / `RedSoft` | `#d7ede1` / `#f8ecd6` / `#f6e2dc` | `#1e3a2e` / `#3a2f1c` / `#3a2420` | 状态胶囊底 |
| `GreenInk` | **`#196b47`** | `#79d3a7` | 状态文字（加深版） |
| `YellowInk` / `BannerInk` | `#6b4a10` | `#e0aa5b` | 状态文字 |
| `RedInk` | `#8a3a28` | `#d9826c` | 状态文字 |
| `StoneInk` | `#5b4630` | `#c2a780` | 石头文字 |
| `Stone` | `#8a6f4d` | `#c2a780` | `--stone` |
| `Heat0..Heat4` | 森林绿梯度（`#f6faf7` → `#2f9e6e`） | 深绿梯度（`#1d2b26` → `#4fbf8a`） | 替换原蓝色梯度，全局不再以 `#2563EB` 作品牌色 |

**逐 token 对比度校验结果（浅色，全部通过）**

| 断言（`UiDesignGuardTest` 用例） | 组合 | 结果 | 阈值 |
|---|---|---|---|
| 正文与状态文字在三种纸底达 AA | `Ink #1f2d27` on Paper/Surface/SurfaceAlt | 12.95 / 14.35 / 13.63 | ≥4.5 |
| 同上 | `InkSoft #4a5c53` | 6.43 / 7.13 / 6.76 | ≥4.5 |
| 同上 | `Accent #1f7d54` | 4.60 / 5.10 / 4.84 | ≥4.5 |
| 同上 | `GreenInk #196b47` | 5.85 / 6.49 / 6.16 | ≥4.5 |
| 同上 | `YellowInk #6b4a10` | 7.25 / 8.04 / 7.63 | ≥4.5 |
| 同上 | `RedInk #8a3a28` | 6.97 / 7.73 / 7.34 | ≥4.5 |
| 同上 | `StoneInk #5b4630` | 8.01 / 8.88 / 8.43 | ≥4.5 |
| 新增辅助色（不在守卫列表，仍自证） | `Muted #5f7268` | 4.63 / 5.13 / 4.87 | ≥4.5 |
| 状态胶囊文字在自家浅底达 AA | `GreenInk` on `GreenSoft #d7ede1` | **5.28** | ≥4.5 |
| 同上 | `YellowInk` on `YellowSoft #f8ecd6` | 6.88 | ≥4.5 |
| 同上 | `RedInk` on `RedSoft #f6e2dc` | 6.20 | ≥4.5 |
| 同上 | `BannerInk` on `YellowSoft` | 6.88 | ≥4.5 |
| 进度条填充与轨道底 ≥3:1 | `GreenInk` / `YellowInk` / `RedInk` on `SurfaceAlt` | 6.16 / 7.63 / 7.34 | ≥3.0 |
| 反白文字在按钮主色达 AA | `Surface` on `Accent #1f7d54` | **5.10** | ≥4.5 |
| 同上 | `Surface` on `Red #b4553f` | 4.87 | ≥4.5 |
| 同上 | `Surface` on `RedInk #8a3a28` | 7.73 | ≥4.5 |
| 可交互边界线 ≥3:1 | `LineStrong #5f7268` on Paper / Surface | 4.63 / 5.13 | ≥3.0 |
| 插画图形色 ≥2.5:1 | `Green` / `Yellow` / `Red` / `Stone` on Paper | 3.04 / 2.65 / 4.39 / 4.25 | ≥2.5 |

**逐 token 对比度校验结果（深色，全部通过）**

| 断言 | 组合 | 结果 | 阈值 |
|---|---|---|---|
| 深色正文 AA | `Ink #e8f1ec` on Paper/Surface/SurfaceAlt | 15.54 / 13.89 / 12.78 | ≥4.5 |
| 同上 | `InkSoft #b9c9c0` | 10.39 / 9.28 / 8.54 | ≥4.5 |
| 同上 | `Accent #79d3a7` | 9.97 / 8.91 / 8.20 | ≥4.5 |
| 同上 | `GreenInk #79d3a7` | 9.97 / 8.91 / 8.20 | ≥4.5 |
| 同上 | `YellowInk #e0aa5b` | 8.59 / 7.68 / 7.06 | ≥4.5 |
| 同上 | `RedInk #d9826c` | 6.28 / 5.61 / 5.16 | ≥4.5 |
| 同上 | `StoneInk #c2a780` | 7.79 / 6.96 / 6.41 | ≥4.5 |
| 新增辅助色 | `Muted #8ba096` | 6.45 / 5.77 / 5.31 | ≥4.5 |
| 状态胶囊 | `GreenInk`/`YellowInk`/`RedInk`/`BannerInk` on 各自 Soft | 6.88 / 6.28 / 5.06 / 6.28 | ≥4.5 |
| 进度条填充 | on `SurfaceAlt #1d2b26` | 8.20 / 7.06 / 5.16 | ≥3.0 |
| 反白 | `Surface` on `Accent` / `Red` / `RedInk` | 8.91 / 5.61 / 5.61 | ≥4.5 |
| 边界 / 图形 | `LineStrong` on Paper 6.45；`Green`/`Yellow`/`Red`/`Stone` on Paper 7.80/8.59/6.28/7.79 | — | ≥3.0 / ≥2.5 |
| 深色专属 | `LineStrong` on Paper 6.45；`Paper` on `Accent` 9.97 | — | ≥3.0 / ≥4.5 |

> 复算脚本口径：`channel(c)=c<=0.04045 ? c/12.92 : ((c+0.055)/1.055)^2.4`；`L=0.2126R+0.7152G+0.0722B`；`contrast=(max+0.05)/(min+0.05)`。与 `UiDesignGuardTest.kt` 逐字一致。**工程师落盘后必须用同一脚本复算一遍**（§10.1 第 6 条），不得靠改断言「通过」。

### 3.3 `GroveEngine` 数据 → UI 映射（只读，不改引擎）

| UI 元素 | 数据源 | 映射规则 |
|---|---|---|
| 六棵树形态 | `GroveEngine.derive(save, bundle)` → `List<GroveTree>` | `stage` 五档决定冠幅/色块数/花点；`health` 决定冠层 alpha（`0.78 + 0.22 × health/100`）；`WITHERED` 画枯枝 + 落叶，标签用 `--amber` |
| 场景说明胶囊 | `GroveEngine.summary(trees)` | 「平均健康 N · X 棵繁茂 · Y 棵需照顾」 |
| 六分区卡 | `save.zones[].state`（`ZoneStateMachine.computeWithPrev`）+ `GroveTree` | 徽章 GREEN/YELLOW/RED → 中文「绿灯/黄灯/红灯」+ ●▲■；健康条宽 = `health%`；黄灯 `--amber` / 红灯 `--red` |
| 顶栏 chips | `GroveSummary.averageHealth` + `save.wallet.stones` | 平均健康度 / 石头 |
| 今日待办面板 | `vm.recordOf(ui.today)` / `bundle.baselineTasks()` | 内联基础打卡 `onToggleTask`；完成态降透明度 + 圆形对勾 |
| 树详情 Sheet | `GroveTree` + `save.zones` + `record.items.filter { it.zone == zoneId }` | 插画 90dp + 3 项 KV（健康 / 侵蚀 / 连续）+ 该分区任务 + 红灯说明 |
| 「更多记录」 | `save.levels`、`save.dailyRecords`、`save.emergency`、`todayRecord` | 完成环 / 关卡节奏 / 12 周热力图 / 应急开关 / 页脚 / `submitDay`（`onSubmit`）——**原样保留** |
| 石头账本 | `save.wallet` + `save.dailyRecords` + `bundle.task(id)` | 见 §3.6 |

**关键**：`GroveEngine.derive` 与后端 `grove.py` 使用同一套阈值（`health = 100 − erosion`、`withered ≥ 80`、`flourishing ≤20 且 streak ≥7` 等），Web / App 三端树形态天然一致，**不要在 UI 层重算**。

### 3.4 组件签名与入参（新增 / 抽取，`ui/components/forest/`）

> 所有组件均为 `@Composable`，颜色一律 `LocalFortressColors.current` / `ForestSceneColors`，**不得写裸色值**；`modifier: Modifier = Modifier` 一律置于首个可选参数位置。

| 组件 | 完整 Kotlin 签名 | 入参语义 |
|---|---|---|
| `ForestScene` | `fun ForestScene(trees: List<GroveTree>, summary: GroveSummary, onTreeClick: (ZoneId) -> Unit, modifier: Modifier = Modifier, animate: Boolean = true, reducedMotion: Boolean = false, caption: String? = null)` | 天空/山丘/太阳/云/说明胶囊/六树容器；`home` 与 `grove` 共用；`animate=false` 用于缩略卡与减少动效 |
| `TreeArt` | `fun TreeArt(stage: GroveStage, health: Int, modifier: Modifier = Modifier, animate: Boolean = true, phaseIndex: Int = 0)` | **从 `GroveScreen.kt` 抽取，前 4 参签名不变**；`phaseIndex` 为**带默认值的新增参数**（不破坏现有 4 参调用），驱动 8s 错峰 `-1.3s × phaseIndex` |
| `ZoneCard` | `fun ZoneCard(zoneName: String, state: ZoneState, health: Int, stage: GroveStage, streakDays: Int, onClick: () -> Unit, modifier: Modifier = Modifier)` | 2 列网格；radius 14dp；点击打开 `ForestTreeSheet`；`withered` 标签用 `--amber` |
| `CapsuleTabBar` | `fun CapsuleTabBar(items: List<NavItem>, currentRoute: String?, onSelect: (String) -> Unit, modifier: Modifier = Modifier)` | 由 `FortressBottomBar` 转调；`Role.Tab` + `selected` + `aria-current` 等价 `stateDescription`；48dp 项高 |
| `ForestTreeSheet` | `fun ForestTreeSheet(tree: GroveTree, zoneState: ZoneState, tasks: List<TaskItemView>, redHint: String?, onDismiss: () -> Unit, onZoneDetail: () -> Unit)` | `ModalBottomSheet`，顶部 26dp 圆角，`maxHeight 86%` |
| `AdviceCard` | `fun AdviceCard(headline: String, zoneName: String, reason: String, action: String, confidence: Confidence, source: String, adopted: Boolean, onAdopt: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier)` | 共享（Q3）；`Confidence` 枚举 `HIGH/MEDIUM/LOW` 映射三色胶囊；radius 20dp / padding 18dp |
| `StoneLedgerSection` | `fun StoneLedgerSection(save: GameSave, bundle: ContentBundle?, modifier: Modifier = Modifier, maxDays: Int = 30)` | Q4；按逻辑日聚合；`maxDays` 本地分页（R-19，P2） |
| `LedgerRow` / `LedgerItem` | `data class LedgerRow(logicalDate: String, stonesEarned: Int, items: List<LedgerItem>)`；`data class LedgerItem(title: String, zoneCn: String, erosionDelta: Int, backfilled: Boolean)` | **UI 只读视图模型**，不写回存档 |
| `QuickActions` | `fun QuickActions(onSettle: () -> Unit, onOpenTasks: () -> Unit, onOpenAdvice: () -> Unit, undoneCount: Int, modifier: Modifier = Modifier)` | 3 胶囊：`结算今天` / `今日任务`+pill / `看看建议`；minHeight 48dp |
| `MoreRecordsSection` | `fun MoreRecordsSection(save: GameSave, record: DailyTaskRecord?, bundle: ContentBundle?, today: LocalDate, locked: Boolean, expanded: Boolean, onExpandedChange: (Boolean) -> Unit, onSubmit: () -> Unit, onToggleTask: (String, Boolean) -> Unit, onOpenRecords: () -> Unit, onOpenGrove: () -> Unit, onZoneClick: (ZoneId) -> Unit, onEmergencyToggle: (Boolean) -> Unit, onExportBackup: (Uri) -> Unit, onOpenLevels: () -> Unit, onOpenSettings: () -> Unit)` | 可折叠；**原 `HomeScreen` 全部业务回调透传，不新增 VM 方法** |
| `ForestChrome` 组 | `ForestTopBar(averageHealth: Int, stones: Int, onRefresh: () -> Unit, compact: Boolean)`；`ForestToast(...)`；`ForestSpinner(...)`；`ForestSkeleton(...)`；`ForestConfirmDialog(title, body, confirmText, danger, onConfirm, onDismiss)` | 顶栏无 elevation；刷新 = **重读本机存档并重组 UI**，不发网络请求 |

**签名冻结清单（不得改）**：所有 `ui/screens/*.kt` 的 Screen composable、`FortressBottomBar(currentRoute, onSelect)`、`GroveEntryCard(save, bundle, onClick)`、`ConfirmDialog(...)`、`InfoDialog(...)`、`TreeArt` 前 4 参。

### 3.5 `home` 森林首页信息架构（Q1 A+ 落地）

```
ForestTopBar（品牌 + 平均健康 chip + 石头 chip + 刷新）
  ① 问候语（「早上好，<昵称>」+ 逻辑日；时间取 LocalGameToday）
  ② ForestScene（渐变天空 / 太阳 / 两朵云 / 三层山丘 / 六树错峰摇晃 / 说明胶囊）
  ③ QuickActions（结算今天 → onSubmit；今日任务 → onOpenTasks；看看建议 → onOpenRecords*）
  ④ ZoneCard × 6（2 列；点击 → ForestTreeSheet）
  ⑤ 今日待办面板（内联基础打卡 / 完成态 / 陈述句空态）
  ⑥ MoreRecordsSection（可折叠，标题常驻「更多记录」+ 展开箭头）
        ├ CompletionRing（完成环）
        ├ LevelTrack（关卡节奏）+ levelTitle + 本周有记录天数
        ├ ZonePulseStrip（六分区脉条，点击仍走 onZoneClick → zone/{id}）
        ├ Heatmap（最近 12 周）
        ├ 应急堡垒开关（Switch）
        ├ 「结束今天」/ submitDay（canEnd 判定原样保留）
        ├ 页脚（本地保存 · 导出备份 · 免责声明）
        └ FeedbackBar（取消记录）
```

*`看看建议` 落点说明（不改签名的关键决策）：`HomeScreen` 现有回调里没有 `onOpenAdvice`。为遵守「签名冻结」，第三快捷胶囊复用 **`onOpenRecords`**：`records` 页底部已有「月度检修」入口 → `review?kind=MONTHLY` → `report/{reportId}`，而 `ReviewReportScreen` 正是 Q3 裁决的 `AdviceCard` 所在页。这样 Web 的「建议」语义映射到 App 现有路由（H3），零签名改动、零新增一级页。设计文档 §5 U-2 给出备选方案但不推荐。

**「仍能从 home 直达」的验收**：`MoreRecordsSection` 标题常驻（默认收起，用 `rememberSaveable` 记忆展开态），一次点击即展开；完成环 / 关卡节奏 / 12 周热力图 / 应急开关 / 页脚 / `submitDay` **一项不删**。`onZoneClick` 仍由 `ZonePulseStrip` 触发导航到 `zone/{zoneId}`（原有详情直达能力保留）；六树与六分区卡改为打开 `ForestTreeSheet`（Web 交互模式）。

### 3.6 Q4「石头账本」数据源结论（**实读 `StoneLedger.kt` / `GameModels.kt` 后确定**）

**可用真实字段（全部来自本地 `GameSave`，零网络）**

| 字段 | 类型 | 能证明什么 |
|---|---|---|
| `wallet.stones` / `lifetimeEarned` / `spent` / `lastGrantDate` | `Int` / `String?` | 当前基石、累计获得、已使用、最近发放日（**聚合真实值**） |
| `dailyRecords[].logicalDate` | `String`（ISO） | 逻辑日（服务端/App 同口径 04:00 cut） |
| `dailyRecords[].stonesEarned` | `Int` | **当日获得基石的真实聚合值**（存档内已落库） |
| `dailyRecords[].items[]` | `TaskItemRecord` | `taskId` / `tier` / `zone` / `doneAt`(epoch millis) / `erosionDelta`(真实生效侵蚀变化) / `done` / `backfilled` —— **逐条任务完成留痕** |
| `bundle.task(taskId)?.title` | `String?` | 任务中文名（内容包只读） |
| `stoneGrants` | `List<String>` | **仅幂等 opId**（`task:<date>:<taskId>` / `report:<kind>:<periodEnd>`），被 `takeLast(MAX_STONE_GRANTS=600)` 截断，**无金额、无时间** |
| `StoneLedger.grant()` | 纯函数 | 只写 `wallet` + `stoneGrants`，**不产生逐条石头流水** |
| `audit` | `List<AuditEntry>` | 类型 `CLOCK_TAMPER / IMPORT / CLEAR_DATA / RED_TRIGGER / MIGRATION / ADOPT_ONE`，**非石头流水** |

**结论**：本地**存在逐条「任务完成」留痕**，但**不存在逐条「±石头金额」流水**。按主理人硬条件「若本地不存在逐条流水，不得编造数据」，`StoneLedgerSection` 采用 **「摘要 + 按逻辑日聚合的真实留痕 + 陈述句空态」**：

1. **摘要卡**（3 项，全部来自 `wallet`）：当前基石 `stones`、累计获得 `lifetimeEarned`、已使用 `spent`。数字用 `FortressType.Metric*`（`tnum`）。
2. **流水行（按逻辑日聚合，倒序，最多 `maxDays=30` 日）**：每行显示 `logicalDate`（存档字符串，直接用）+ 当日 `stonesEarned`（真实聚合，`>0` 用 `--green-deep` 并显示 `+N`，`0` 显示「—」）+ 当日 `items.filter { it.done }` 明细（任务名取 `bundle.task(taskId)?.title ?: taskId`，附 `erosionDelta` 真实值；`backfilled=true` 附「补记」标签）。**明细不标单条石头金额**（存档没有该字段）。
3. **陈述句空态**：`dailyRecords` 无任何 `done==true` 项时显示「还没有记录。完成第一个任务后，这里会出现你的第一行。」（呼应 P-09 不伪造健康数据）。
4. **视图头说明**：「按服务器逻辑日期记录，每天 04:00 结算」——口径统一，不显示易错位的时刻（P-04 同源问题在 App 侧一并避免）。

**明确禁止**（写入 §8 共享知识，工程师不得越界）：
- ❌ 用 `stoneGrants` 的 opId 反推金额（只有键，无金额）；
- ❌ 用 `Balance.STONE_PER_BASELINE(3) × 完成数` 推算（会与 `STONE_DAILY_CAP=40`、自建任务 `CUSTOM_TASK_EFFECT_CAP_PER_DAY=3`、取消勾选不回收的语义冲突，属编造）；
- ❌ 伪造 `created_at` / 调用 `System.currentTimeMillis()` / `LocalDate.now()` 生成时间；
- ❌ 把 `wallet.stones` 拆成假流水、把 `0` 显示成「全绿」或任意健康数据。

### 3.7 类图（Mermaid classDiagram，另存 `docs/class-diagram.mermaid`）

```mermaid
classDiagram
    direction TB

    class GameSave {
        <<data class · 禁止改动>>
        +List~FortressZone~ zones
        +Wallet wallet
        +List~DailyTaskRecord~ dailyRecords
        +List~String~ stoneGrants
        +List~AuditEntry~ audit
        +List~MonthlyReport~ reports
    }
    class Wallet {
        <<data class · 禁止改动>>
        +Int stones
        +Int lifetimeEarned
        +Int spent
        +String lastGrantDate
    }
    class DailyTaskRecord {
        <<data class · 禁止改动>>
        +String logicalDate
        +List~TaskItemRecord~ items
        +Int stonesEarned
        +Long firstSubmitAt
        +Long updatedAt
    }
    class TaskItemRecord {
        <<data class · 禁止改动>>
        +String taskId
        +TaskTier tier
        +ZoneId zone
        +Long doneAt
        +Int erosionDelta
        +Boolean done
        +Boolean backfilled
    }
    class GroveTree {
        <<data class · 禁止改动>>
        +ZoneId zone
        +GroveStage stage
        +Int health
        +Int erosion
        +Int streakDays
        +String lastTended
    }
    class GroveSummary {
        <<data class · 禁止改动>>
        +Int averageHealth
        +Int flourishing
        +Int withered
    }
    class GroveEngine {
        <<object · 禁止改动 · 纯函数>>
        +derive(save, bundle) List~GroveTree~
        +summary(trees) GroveSummary
        +baselineTaskIds(bundle) Map
    }
    class ContentBundle {
        <<只读内容包>>
        +task(id) TaskDef
        +knowledgeByAnchor(anchor) KnowledgeEntry
        +baselineTasks(zone) List~TaskDef~
    }
    class GameViewModel {
        <<只读>>
        +state StateFlow~UiState~
        +content ContentBundle
        +today LocalDate
        +recordOf(date) DailyTaskRecord
        +toggleTask(id, done)
        +submitDay()
        +clearNotice()
    }

    class ForestTokens {
        <<@Immutable data class · 新增 · 17 令牌>>
        +Color bg
        +Color bg2
        +Color surface
        +Color surface2
        +Color ink
        +Color ink2
        +Color muted
        +Color line
        +Color green
        +Color greenDeep
        +Color greenSoft
        +Color amber
        +Color amberSoft
        +Color red
        +Color redSoft
        +Color stone
        +Brush shadow
    }
    class LightForestTokens {
        <<实例 · 引用 ForestPalette>>
        +tokens ForestTokens
    }
    class DarkForestTokens {
        <<实例 · 引用 ForestDarkPalette>>
        +tokens ForestTokens
    }
    class ForestPalette {
        <<object · Color.kt 唯一放色值处>>
        +Color Paper
        +Color Surface
        +Color SurfaceAlt
        +Color Ink
        +Color InkSoft
        +Color Muted
        +Color Accent
        +Color Green
        +Color GreenInk
        +Color YellowInk
        +Color RedInk
        +Color StoneInk
        +Color Heat0
        +Color Heat4
        +ForestSceneLight scene
    }
    class ForestDarkPalette {
        <<object · DarkColor.kt>>
        +Color Paper
        +Color Ink
        +Color Accent
        +ForestSceneDark scene
    }
    class ForestSceneColors {
        <<@Immutable data class · 新增>>
        +List~Color~ skyGradient
        +Color hillFar
        +Color hillMid
        +Color hillNear
        +Color sunCore
        +Color sunEdge
        +Color cloud
        +Color canopy1
        +Color canopy2
        +Color canopy3
        +Color trunkTop
        +Color trunkBottom
        +Color witheredBranch
        +Color fallenLeaf
    }
    class FortressColors {
        <<@Immutable data class · 扩展>>
        +Color canvas
        +Color surface
        +Color sunken
        +Color ink
        +Color inkSoft
        +Color muted
        +Color accent
        +Color greenDeep
        +Color greenSoft
        +Color amber
        +Color amberSoft
        +Color red
        +Color redSoft
        +Color greenInk
        +Color yellowInk
        +Color redInk
        +Color stoneInk
        +Color stone
        +Color heat0
        +Color heat4
        +ForestSceneColors scene
    }
    class DesignTokens {
        <<object · 追加刻度 · 原值不改>>
        +Dp Touch.Min
        +Dp Touch.Comfortable
        +Dp TabBarHeight
        +Dp SceneMinHeight
        +Dp Radius.Scene
        +Dp Radius.Panel
        +Int PillPercent
        +Int Motion.SwayMs
    }

    class ForestScene {
        <<@Composable · 新增 · Q2 共享>>
        +ForestScene(trees, summary, onTreeClick, modifier, animate, reducedMotion, caption)
        +drawSkyAndHills(canvas)
        +drawSunAndClouds(canvas)
        +SceneCaption(text)
    }
    class TreeArt {
        <<@Composable · 抽取 · 前4参签名不变>>
        +TreeArt(stage, health, modifier, animate, phaseIndex)
        +drawCanopy(canvas, stage, health)
        +drawTrunk(canvas)
    }
    class ZoneCard {
        <<@Composable · 新增>>
        +ZoneCard(zoneName, state, health, stage, streakDays, onClick, modifier)
    }
    class CapsuleTabBar {
        <<@Composable · 新增>>
        +CapsuleTabBar(items, currentRoute, onSelect, modifier)
    }
    class ForestTreeSheet {
        <<@Composable · 新增>>
        +ForestTreeSheet(tree, zoneState, tasks, redHint, onDismiss, onZoneDetail)
    }
    class AdviceCard {
        <<@Composable · 新增 · Q3 共享>>
        +AdviceCard(headline, zoneName, reason, action, confidence, source, adopted, onAdopt, onDismiss, modifier)
    }
    class StoneLedgerSection {
        <<@Composable · 新增 · Q4>>
        +StoneLedgerSection(save, bundle, modifier, maxDays)
        +summary(wallet) LedgerSummary
        +dailyRows(save, bundle) List~LedgerRow~
    }
    class LedgerRow {
        <<data class · UI 只读视图模型>>
        +String logicalDate
        +Int stonesEarned
        +List~LedgerItem~ items
    }
    class QuickActions {
        <<@Composable · 新增>>
        +QuickActions(onSettle, onOpenTasks, onOpenAdvice, undoneCount, modifier)
    }
    class MoreRecordsSection {
        <<@Composable · 新增 · 折叠区>>
        +MoreRecordsSection(save, record, bundle, today, locked, expanded, onExpandedChange, callbacks)
    }
    class HomeScreen {
        <<@Composable · 签名不变>>
        +HomeScreen(save, onZoneClick, onOpenTasks, onOpenSettings, onOpenLevels, onEmergencyToggle, onExportBackup, bundle, record, locked, onToggleTask, onSubmit, onOpenRecords, onOpenFortress, onOpenGrove)
    }
    class GroveScreen {
        <<@Composable · 签名不变>>
        +GroveScreen(save, bundle, onBack, onZoneClick)
    }
    class RecordsScreen {
        <<@Composable · 签名不变>>
        +RecordsScreen(save, onOpenReview, onOpenZone)
    }
    class ReviewReportScreen {
        <<@Composable · 签名不变>>
        +ReviewReportScreen(report, bundle, onBack, onAdopt, onExportPdf, adopted)
    }
    class KnowledgeScreen {
        <<@Composable · 签名不变>>
        +KnowledgeScreen(bundle, initialAnchor, onBack)
    }
    class FortressNavHost {
        <<@Composable · 只读/小改>>
        +mainRoutes Set~String~
        +FortressNavHost(vm)
    }
    class FortressBottomBar {
        <<@Composable · 签名不变>>
        +FortressBottomBar(currentRoute, onSelect)
        +bottomNavItems List~NavItem~
    }
    class ApiError {
        <<class · app.js · 阶段二修改>>
        +int status
        +any detail
        +string errorCode
        +string friendlyMessage
    }
    class WebApiClient {
        <<app.js · 阶段二修改>>
        +apiBase() string
        +api(path, opts, retried) Promise
        +refreshTokens() Promise
        +safeDetail(response) any
    }
    class FastAPIRouters {
        <<server/api/app/routers · 只读>>
        +game_state() dict
        +task_complete() dict
        +daily_settle() dict
        +game_ledger(limit) dict
    }
    class CORSMiddleware {
        <<main.py · P-01 最小改>>
        +allow_origins list
        +allow_methods list
        +allow_headers list
    }

    GroveEngine ..> GameSave : 读取 zones / dailyRecords
    GroveEngine ..> GroveTree : derive
    GroveEngine ..> GroveSummary : summary
    GameSave *-- Wallet
    GameSave *-- DailyTaskRecord
    GameSave *-- TaskItemRecord
    DailyTaskRecord *-- TaskItemRecord
    HomeScreen --> GroveEngine : remember 缓存 derive
    HomeScreen --> ForestScene : 组合
    HomeScreen --> QuickActions : 组合
    HomeScreen --> ZoneCard : 六张
    HomeScreen --> MoreRecordsSection : 折叠区
    HomeScreen --> ForestTreeSheet : 点树打开
    HomeScreen --> GameViewModel : 只读 ui.state / recordOf
    ForestScene --> TreeArt : 绘制 6 棵（错峰）
    ForestScene --> ForestSceneColors : 取场景色
    TreeArt ..> GroveTree : stage / health 决定形态
    GroveScreen --> ForestScene : Q2 复用同一实现
    GroveScreen --> TreeArt : Q2 复用
    GroveScreen --> ZoneCard : 复用
    RecordsScreen --> StoneLedgerSection : 组合
    StoneLedgerSection ..> GameSave : 读 wallet / dailyRecords
    StoneLedgerSection ..> ContentBundle : task(id) 取标题
    StoneLedgerSection ..> LedgerRow : 生成只读视图模型
    ReviewReportScreen --> AdviceCard : Q3 复用
    KnowledgeScreen --> AdviceCard : Q3 复用
    FortressNavHost --> HomeScreen : composable home
    FortressNavHost --> GroveScreen : composable grove
    FortressNavHost --> RecordsScreen : composable records
    FortressNavHost --> FortressBottomBar : bottomBar
    FortressBottomBar --> CapsuleTabBar : 转调（签名不变）
    FortressNavHost --> GameViewModel : vm.state
    ForestPalette --> FortressColors : 提供浅色
    ForestDarkPalette --> FortressColors : 提供深色
    LightForestTokens --> ForestPalette : 引用
    DarkForestTokens --> ForestDarkPalette : 引用
    ForestPalette --> ForestSceneColors : scene
    ForestDarkPalette --> ForestSceneColors : scene
    FortressColors --> ForestSceneColors : scene
    DesignTokens ..> ForestScene : 尺寸刻度
    WebApiClient ..> ApiError : 构造
    WebApiClient --> CORSMiddleware : 预检 OPTIONS
    CORSMiddleware --> FastAPIRouters : 放行后路由
    FastAPIRouters ..> WebApiClient : 200 / 401 / 409 / 422
```

---

## 4. 程序调用流程（Mermaid sequenceDiagram，另存 `docs/sequence-diagram.mermaid`）

```mermaid
sequenceDiagram
    autonumber
    actor U as 用户
    participant HS as HomeScreen 森林首页
    participant FS as ForestScene / TreeArt
    participant GE as GroveEngine 本地纯函数
    participant VM as GameViewModel / UiState
    participant SH as ForestTreeSheet
    participant ZD as ZoneDetailScreen
    participant W as app.js api / renderAll
    participant CD as Caddy 8080
    participant UV as uvicorn 8000
    participant MW as CORSMiddleware
    participant RT as FastAPI routers
    participant EN as game_engine derive_state
    participant DB as SQLite / Postgres
    participant DOM as index.html DOM

    rect rgb(232, 244, 236)
    Note over U, ZD: ① 点击树 → BottomSheet 数据读取链（App 离线，零 URL / 零网络）
    U->>FS: 点击第 N 棵树 / 六分区卡
    FS->>HS: onTreeClick(zoneId)
    HS->>GE: derive(save, bundle)（remember 缓存）
    GE->>GE: health = 100 - erosion / stage 五档 / streakDays
    GE-->>HS: List~GroveTree~ 与 GroveSummary
    HS->>VM: recordOf(ui.today) 与 save.zones（本地存档）
    VM-->>HS: DailyTaskRecord 与 ZoneState
    HS->>SH: show(tree, zoneState, tasksToday, redHint)
    SH-->>U: 插画 90dp + 3 项 KV + 该分区任务 + 红灯说明
    U->>HS: 点「更多记录」里的六分区脉条
    HS->>ZD: onZoneClick → navigate zone/{zoneId}（原有直达保留）
    Note over HS, VM: 刷新按钮 = 重读本机存档并重组 UI，不发网络请求
    end

    rect rgb(238, 243, 250)
    Note over U, DOM: ② Web API 调用 → Caddy/uvicorn → 后端响应 → 渲染（401 refresh / 409 分类）
    U->>W: 打开伴侣页并登录
    W->>CD: POST /api/auth/login（同源）
    CD->>UV: strip_prefix /api → reverse_proxy
    UV->>MW: OPTIONS 预检 Authorization + Content-Type
    MW-->>CD: 200 + Access-Control-Allow-Origin
    UV->>RT: auth.login
    RT-->>W: 200 access_token / refresh_token
    W->>W: setTokens(localStorage)
    W->>UV: GET /game/state（Bearer，无 body 不带 Content-Type）
    UV->>RT: game.game_state
    RT->>EN: derive_state(save, published content, now)
    EN->>DB: 读 user_saves / content_versions
    DB-->>EN: save 与已发布 bundle v2
    EN-->>RT: grove.trees / zones / tasks_today / wallet / server_logical_date
    RT-->>W: 200 version + server_logical_date + grove + ...
    W->>DOM: renderScene / renderZoneGrid / renderTodayTasks（缺失不伪造健康数据）
    W->>UV: POST /game/task/complete（task_id, base_version, device_id）
    UV->>RT: game.task_complete
    alt 401 access 过期
        RT-->>W: 401
        W->>UV: POST /auth/refresh（仅 refresh_token，不带 Authorization）
        UV-->>W: 200 新令牌
        W->>W: setTokens 并重试原请求 retried=true
    else 409 冲突
        RT-->>W: 409 detail.error = stale_version / tasks_locked / level_locked / duplicate
        W->>W: ApiError 提取 errorCode 与 friendlyMessage
        W->>DOM: 按真实原因给陈述事实提示 + 定向刷新（不误报「别处更新」）
    else 200 成功
        RT-->>W: 200 version + erosion.delta + stones_awarded
        W->>DOM: toast 并重新 loadAll
    end
    W->>UV: GET /game/ledger?limit=50
    UV-->>W: 200 events type / logical_date / created_at / stones_delta
    W->>DOM: renderLedger（逻辑日期口径 + 「仅显示最近 50 条」提示）
    end
```

**时序要点**

- ① 全链路 **零 URL 字面量、零网络**：`GroveEngine.derive` 是纯 Kotlin，`save` 来自 `SaveStore`，`ui.today` 来自 `MainActivity` 的 `LocalGameToday`。
- ② 双路径：`8090 → 8000`（跨端口，CORS 生效）与 `8080 /api/*`（同源，Caddy `strip_prefix`）。`apiBase()` 的 devPorts `3000/5173/5500/8090/8080/8081` → `:8000`，生产默认 `/api`。
- 401 自动刷新只重试一次（`retried`），refresh 请求不带 `Authorization`，失败才 `logout()`，避免竞态重复登出（P-11）。
- 409 按 `detail.error` 分类，不再统一「存档已在别处更新」（P-03）。
- 后端 `game_engine.py` / `grove.py` / `game_save.py` / `suggestions.py` 全程**只读**，不改规则。

---

## 5. 待明确事项（Anything UNCLEAR）与建议默认值

> 全部给出默认值，**不阻塞实现**；工程师按默认值执行，如主理人另有指示再调整。

| # | 事项 | 建议默认值 | 影响与替代方案 |
|---|---|---|---|
| **U-1** | `TreeArt` 需新增 `phaseIndex` 参数以驱动 6 棵错峰摇晃 | **带默认值新增第 5 参** `phaseIndex: Int = 0`；现有 4 参调用点零改动 | 若改必填参数会波及 `GroveScreen.kt` / `GroveEntryCard` 及 32 张 golden 用例；**禁止**。备选：不改签名，用 `Modifier` 上挂 `LocalForestPhase` CompositionLocal 传相位（更绕，不推荐） |
| **U-2** | `home` 第三快捷胶囊「看看建议」的落点 | **复用 `onOpenRecords`**（records → 月度检修 → report 建议卡） | 若坚持直达 `AdviceCard`，需给 `HomeScreen` 新增 `onOpenAdvice` 参数 → **改签名 → 32 张 golden 全崩**，且违反硬约束 2。备选：把入口放进 `MoreRecordsSection`，同样用 `onOpenRecords` |
| **U-3** | `RecordsScreen` 新增石头账本需要 `ContentBundle` 取任务中文名，但签名里没有 `bundle` | **用 `LocalContentBundle` CompositionLocal**（在 `FortressNavHost` 顶层 `CompositionLocalProvider` 提供 `vm.content`） | 不改 `RecordsScreen(save, onOpenReview, onOpenZone)` 签名。备选：任务名回退显示 `taskId`（可读性差，仅兜底）；**不得**从网络取 |
| **U-4** | 阶段二是否确需改后端响应体 | **默认不改**；仅在 §7.2 判定为后端契约缺陷且 Web 侧无法适配时，走「最小改 + 向后兼容 + 补 `test_web_contract.py`」流程 | 禁止改 `game_engine.py` 规则 / `grove.py` 阈值 / `game_save.py` schema / `suggestions.py` 算法 / Alembic 迁移 / 已发布 v1、v2 |
| **U-5** | 「更多记录」默认展开还是收起 | **默认收起，标题常驻并用 `rememberSaveable` 记忆用户选择** | 理由：Web 主干优先，且「仍能从 home 直达」只需一次点击。若主理人要求首屏可见完成环，改为默认展开（一行代码，不涉签名） |
| **U-6** | 场景时段变化（早晨/午后/夜晚，R-17 P2） | **本次不实现** | 需要可信逻辑时钟驱动；CLAUDE.md 时间纪律禁止 UI 层读系统时钟。留待 P2，且只能用 `GameClock` / `LocalGameToday` |
| **U-7** | 石头账本展示天数 | **最多 30 个逻辑日**（本地分页，对应 R-19 P2） | 不引入网络；`maxDays` 参数默认 30 |
| **U-8** | 新增中文文案是否落在 1960 字符子集内 | **全部由现有源码/资源中已出现的汉字组成**；用 §8.2 脚本自检，发现子集外字改写为常用字 | 本机缺 fontTools 与源字体，无法重跑子集；不依赖字体回退 |
| **U-9** | `Q5` 中「建议卡所在页」的确切范围 | **`report/{reportId}`（`ReviewReportScreen`）+ `knowledge`（`KnowledgeScreen`）**，二者都进 P0 深色 | 与 Q3 裁决一致 |
| **U-10** | golden 与真机项 | **本次不重生成、不弱化断言**；列遗留项（§11） | Q9/Q10 已裁决 |

---

# Part B · 任务分解

## 6. 依赖包列表

### 6.1 结论：**无新增依赖**

- Android：`app/build.gradle.kts` 与 `gradle/libs.versions.toml` **只读**；`verifyOffline` 的 `allowedCoordinatePrefixes` 保持 `androidx.` / `org.jetbrains.kotlinx:` / `junit:` / `com.google.truth:` / `org.robolectric:`。
- Web：`server/web/` 保持零依赖 ES module + 原生 CSS，无 node_modules / 打包器 / CDN。
- 后端：不新增 pip 包；`pytest` / `TestClient` / `uvicorn` 均已在 `server/api/requirements.txt`。
- **禁止**：WebView、位图资源、第三方图表库、Lottie/动效库、网络 SDK、任何新字体。

### 6.2 复用的现有依赖（供工程师确认 import 均已在白名单内）

| 依赖 | 用途 | 已在白名单 |
|---|---|---|
| `androidx.compose.ui` / `ui-graphics` / `ui-tooling-preview` | Canvas / Brush / Path / Color / Modifier | ✅ `androidx.` |
| `androidx.compose.material3` | `MaterialTheme` / `ModalBottomSheet` / `Snackbar` / `Text` / `Icon` / `Switch` / `Dialog` | ✅ |
| `androidx.compose.material:material-icons-extended` | 底栏 5 个 `Icons.Outlined.*`（沿用，不改图标集） | ✅ |
| `androidx.compose.animation:animation-core`（BOM 传递） | `rememberInfiniteTransition` / `animateFloatAsState` / `infiniteRepeatable` | ✅ |
| `androidx.navigation:navigation-compose` | 21 条 route 与 `NavHost`（只读） | ✅ |
| `androidx.lifecycle:lifecycle-runtime-compose` / `viewmodel-compose` | `collectAsStateWithLifecycle` | ✅ |
| `kotlinx.serialization.json` / `kotlinx.coroutines-android` | 存档 / StateFlow（只读） | ✅ |
| `androidx.work:work-runtime-ktx` / `androidx.glance:appwidget` | 提醒 / 小组件（冻结层，不改） | ✅ |
| JUnit4 / Truth / Robolectric / Compose UI test | 静态守卫 + 截图 golden（不改） | ✅ |
| FastAPI / SQLAlchemy / Pydantic / uvicorn / pytest / Caddy | 后端（既有） | 后端不在 `verifyOffline` 扫描范围 |

---

## 7. 有序任务列表（阶段一 / 阶段二，含依赖关系与每步验收点）

> **归并原则**：为便于 Engineer 领取，详细实现步骤归并为 **5 个交付任务（T01–T05）**，每任务 ≥3 个相关文件，按功能模块/层次分组；T01 为「项目基础设施」。
> 阶段一 = T01–T03；阶段二 = T04–T05；两阶段**并列交付**（H4）。
> 每个任务结束必须跑 §10.1 的 7 条静态自检（Android 侧）/ §10.2 的 pytest（后端侧）。

### 7.1 阶段一 · APK UI 重构

#### **T01 · 项目基础设施：视觉令牌、主题、文档骨架**（P0）

- **依赖**：无（第一个任务）
- **优先级**：P0
- **Source Files**（≥3）：
  - `UI/theme/Color.kt`（修改）、`UI/theme/DarkColor.kt`（修改）、`UI/theme/DataColors.kt`（修改）、`UI/theme/ForestTokens.kt`（**新增**）、`UI/theme/DesignTokens.kt`（修改）、`UI/theme/Theme.kt`（修改）
  - `UI/theme/Type.kt`（**只读**）、`app/build.gradle.kts` / `gradle/libs.versions.toml`（**只读**）
  - `04_Docs/FortressLife_v4.0_森林UI设计说明.md`（**新增**）、`D:/FortressLife/README.md`（修改，Q8）、`02_Source/fortresslife/README.md`（修改）
  - 旧 `04_Docs/FortressLife_v3.0_UI改造方向.md`（**只读**）
- **实现要点**：
  1. 按 §3.2 映射表替换 `FortressPalette` / `FortressDarkPalette` **色值**（常量名一字不改）；新增 `Muted`、`ForestSceneLight` / `ForestSceneDark`。
  2. `ForestTokens.kt` 定义 17 令牌 + 两个实例 + `ForestSceneColors`（**只引用常量，不写 `Color(0x...)`**）。
  3. `DataColors.kt` 追加 `muted` / `greenDeep` / `scene` 三字段并同步两个构造实例。
  4. `DesignTokens.kt` **追加**森林刻度，原断言字符串一字不改。
  5. `Theme.kt` 两个 colorScheme 指向新色板，保留 `shapes = shapes` / `darkColorScheme(` / `darkTheme: Boolean`。
  6. v4.0 文档写新旧令牌映射、组件清单、遗留项；Q8 修根 README 第 3 行。
- **验收点**：
  - 用 §3.2 的 WCAG 脚本**复算全表**，浅/深两套 0 个 FAIL；
  - `UiDesignGuardTest` 的 7 条设计刻度断言字符串全部仍在；
  - 全局 `grep -R "2563EB" UI/` → 0 命中（蓝色品牌色消失）；
  - `ui/` 下除 `Color.kt`/`DarkColor.kt`/`Art.kt` 外 `Color(0x` → 0 命中；
  - `grep -R "http(s)://" app/src` → 0；依赖文件 diff 为空。

#### **T02 · 森林共享组件层 + 底栏 / 弹窗换皮**（P0）

- **依赖**：T01
- **优先级**：P0
- **Source Files**（≥3）：`UI/components/forest/*`（9 个**新增**：ForestScene / TreeArt / ZoneCard / CapsuleTabBar / ForestTreeSheet / AdviceCard / StoneLedgerSection / ForestChrome / + 视图模型）、`UI/screens/GroveScreen.kt`（修改，Q2 抽取）、`UI/components/Common.kt`（修改）、`UI/components/Modals.kt`（修改）
- **实现要点**：
  1. **Q2**：把 `GroveScreen.kt` 的 `TreeArt` 与私有 `GroveSceneCard` 绘制逻辑**抽取**到共享组件；`GroveScreen` / `GroveEntryCard` 签名不变，改为调用 `ForestScene` / `TreeArt` / `ZoneCard`；`grove` route 保留。抽取时**消除原 `TreeArt` 里的裸色值**（改取 `ForestSceneColors`）。
  2. `ForestScene`：原生 Canvas 天空渐变 + 三层山丘 + 太阳 + 两朵错速漂移云 + 说明胶囊 + 六树底部对齐等分；`rememberInfiniteTransition` 8s、`phaseIndex` 错峰；按下微缩放；`reducedMotion` 时全部停止循环动画。
  3. `CapsuleTabBar`：999 圆角 / bottom 12dp / 半透明 + blur / 62dp 高 / 6dp 内边距 / 5 项等分 / 48dp 项高 / 选中 `--green-soft` 底 + `--green-deep` 字 / `Role.Tab` + `selected`。
  4. `Common.kt`：`bottomNavItems` 仅 `home` 标签改「森林」；`FortressBottomBar` **签名不变**、转调 `CapsuleTabBar`；通用组件颜色改 `LocalFortressColors`。
  5. `AdviceCard`（Q3 共享）、`StoneLedgerSection`（Q4，按 §3.6 实现）、`ForestTreeSheet` / `ForestConfirmDialog` / `ForestToast`（`LiveRegionMode.Polite`）/ `ForestSpinner` / `ForestSkeleton` 一次落盘。
  6. `Modals.kt` 深色化；`RedAlertDialog` 保留 RED header；`paneTitle` / `statusBarsPadding()` 断言保留；所有 Dialog 签名不变。
- **验收点**：
  - `TreeArt` 前 4 参签名与 `GroveScreen.kt` 原声明逐字一致（diff 校验）；
  - 21 条 route 字符串 / `mainRoutes` / `bottomNavItems` 的 route 值 diff 为空，仅 `home.label` 由「今日」→「森林」；
  - `ui/` 下 `Color(0x` / `LocalDate.now()` / `YearMonth.now()` / `System.currentTimeMillis` / `http(s)://` 全部 0 命中；
  - 每个可点击元素有 `sizeIn(minWidth/minHeight = DesignTokens.Touch.Min)` 或 `heightIn(min = 48.dp)`；
  - 所有新增 composable 的 import 均为 §6.2 白名单内已存在的包（无新符号）。

#### **T03 · 核心页面换皮与集成（home 森林首页 + 石头账本 + 建议卡 + 深色化）**（P0）

- **依赖**：T01、T02
- **优先级**：P0（局部 P1 深色化）
- **Source Files**（≥3）：`UI/screens/HomeScreen.kt`、`RecordsScreen.kt`、`TaskScreen.kt`、`ReviewScreen.kt`、`KnowledgeScreen.kt`、`HubScreens.kt`、`SettingsScreen.kt`、`CalendarScreen.kt`、`TrainingScreen.kt`、`UI/nav/FortressNav.kt`（全部**修改**）
- **实现要点**：
  1. **`HomeScreen` 签名不变**，按 §3.5 重组为 Web 主干 + `MoreRecordsSection`（默认收起、`rememberSaveable`）；App 特有完成环 / 关卡节奏 / 12 周热力图 / 应急开关 / 页脚 / `submitDay` / `FeedbackBar` **一项不删**；`onZoneClick` 仍由 `ZonePulseStrip` 触发；六树与六分区卡点击开 `ForestTreeSheet`。
  2. `SplashScreen` / `OnboardingScreen` 换皮且签名不变；`RecoveryScreen` 文案保留并深色化。
  3. `RecordsScreen` 签名不变，末尾追加 `StoneLedgerSection`（Q4，用 `LocalContentBundle` 取任务名，U-3）。
  4. `ReviewReportScreen` 与 `KnowledgeScreen` 的建议块改用共享 `AdviceCard`（Q3）；PDF 导出 / 采纳 / 五分栏 / 全局搜索 / 「搜索标题或正文」断言字符串保留。
  5. `TodayTasksScreen` / `NewTaskSheet` / `ZoneDetailScreen` 换皮：任务行 14dp、任务按钮 minHeight 44dp、陈述句空态；自建任务 / 历史补记 / 体感刻度 / 红灯解除流程不变。
  6. **Q5 P0 深色化**：5 个一级页（`home/records/fortress/knowledge/me`）+ `tasks` + `report/{reportId}` + `settings` + 树详情 Sheet / 确认 Modal / Toast / Loading，把直接 `FortressPalette.*` 引用改为 `LocalFortressColors.current.*`；P0 页面不得出现浅色残留。其余 route 深色化列 **P1**（R-12）。
  7. `FortressNav.kt`：21 route / 模态优先级 / `vm.dismissEvent(...)` 断言不变；`Scaffold(containerColor)` 改 `c.canvas`；`bottomBar` 仍调 `FortressBottomBar`。
  8. **触控目标**：Web 的 42/40/36px → 48/44/44dp；320dp 窄屏 2 列分区卡 + 9.5sp 树标签；`fontScale=2.0` 不截断。
- **验收点**：
  - 与 `main` 基线 diff：**所有 Screen / 组件公开签名 0 变更**；21 条 route 可达性清单逐条打勾；
  - P0 页面 `grep -R "FortressPalette\." UI/screens/ UI/components/` 命中数为 0（或仅剩允许的非主题用途）；
  - `HomeScreen.kt` 仍含 `mergeDescendants = true`、`DesignTokens.Touch.Min`、`onClickLabel = "导出备份"`、`rememberSaveable`（`RedLineStaticTest` 断言）；
  - `TaskScreen.kt` 仍含 `size(48.dp)`、`onOpenKnowledge(entry.anchor)`；`KnowledgeScreen.kt` 仍含「搜索标题或正文」；`FortressNav.kt` 仍含 `vm.dismissEvent(pending.pendingId)`；
  - 新增中文文案通过 §8.2 子集自检；无「连续天数 / 全勤 / 完美 / 零侵蚀」表达；
  - §10.1 七条静态自检全绿。

### 7.2 阶段二 · 后端 / 接口修复（P-01～P-13 逐条）

> **修复顺序（主理人指定，不得颠倒）**：
> **第 1 批**：文档 / 配置 / CORS（P-02 → P-01）→ **第 2 批**：`app.js` 状态码、时区、错误体、空值、文案（P-03 / P-05 / P-04 / P-06 / P-07 / P-08 / P-09 / P-10 / P-11）→ **第 3 批**：前端瑕疵与分页（P-12 / P-13）→ **第 4 批**：确属后端契约缺陷才最小改后端 + 补 pytest。
> 每条必须记录「**复现 — 修复（或非缺陷说明）— 回归**」三段（V-4）。**未复现的标记「非缺陷」并说明依据**，不得为了凑数硬改。
> **禁止改**：`game_engine.py` 规则、`grove.py` 阈值、`game_save.py` schema、`suggestions.py` 算法、`content_validation.py`、Alembic 迁移、已发布 v1/v2 内容版本、任何会给 App 引入联网/账号能力的改动。

#### **T04 · 文档 / 配置 / CORS + Web 客户端契约修复**（P0/P1）

- **依赖**：无（与 T01 并列，阶段二起点）
- **优先级**：P0（P-01～P-06、P-09、P-10、P-11）、P1（P-07、P-08）、P2（P-12、P-13）
- **Source Files**（≥3）：`server/README.md`、`server/web/README.md`、`server/.env.example`、`server/infra/caddy/Caddyfile`、`server/api/app/config.py`、`server/api/app/main.py`、`server/web/assets/app.js`、`server/web/index.html`、`server/web/assets/style.css`（最小追加）、`server/api/tests/test_web_contract.py`（**新增**）
- **P-01～P-13 逐条闭环表**（优先级 / 复现 / 修复 / 回归 / 落点）：

| # | 优先级 | 复现方式 | 修复方向（产品语言） | 回归断言 | 落点文件 |
|---|---|---|---|---|---|
| **P-01** | **P0** | `cd server/api && DATABASE_URL=sqlite:///./dev.db uvicorn app.main:app --port 8000` 不设 `CORS_ORIGINS`；8090 静态页发起 `OPTIONS /game/state` → 预检被拒 | `config.py` 新增 `DEFAULT_DEV_CORS_ORIGINS`（127.0.0.1 + localhost × `3000/5173/5500/8080/8081/8090`）；`main.py` 改为「`cors_origins` 非空 **或** `environment == development`」时挂载 CORS；**生产仍只认显式配置**（向后兼容、不放宽生产）；`.env.example` 与两份 README 写全端口并注明「生产留空」 | 新增 pytest：development 下跨端口预检返回 200 + `Access-Control-Allow-Origin`；`ENVIRONMENT=production` 且未设 CORS 时不挂中间件；V-3 双路径浏览器 Console 0 error | `config.py`、`main.py`、`.env.example`、`server/web/README.md`、`server/README.md` |
| **P-02** | **P0** | 按 `server/README.md` 执行 `curl http://127.0.0.1:8080/auth/register` → 返回 `index.html`（Caddy SPA 回退），非 JSON | 全部 curl 示例统一为 `http://127.0.0.1:8080/api/<path>`（同源）或 `http://127.0.0.1:8000/<path>`（跨端口直连）；补「同源走 `/api/*`、本地跨端口走 `:8000`」说明；`Caddyfile` 加注释说明 `strip_prefix` 与 `apiBase()` 的对应（**路由行为不改**） | 文档示例逐条人工执行；`caddy validate --config Caddyfile` 通过；V-3 同源路径 200 JSON | `server/README.md`、`server/web/README.md`、`Caddyfile` |
| **P-03** | **P0** | 制造 `tasks_locked` / `level_locked` / `stale_version` / 重复完成四种 409，`completeTask` 一律提示「存档已在别处更新，已为你刷新」 | `ApiError` 增加 `errorCode` / `friendlyMessage`（从 `detail.error` / `detail.message` 提取）；按 `stale_version`（服务端已是新版本，已刷新）/ `tasks_locked`（先读完就医提示）/ `level_locked`（关卡未解锁）/ `duplicate`（今天已经记过这一项）分类给**陈述事实**提示；不吞 `message` | 新增 pytest 断言 409 `detail.error` 四类的结构与文案映射；V-3 手动触发四类 409 检查 Toast | `app.js` |
| **P-04** | **P0** | `renderLedger` 用 `new Date(ev.created_at).toLocaleTimeString('zh-CN')`（浏览器本地时区）与 `logical_date`（服务端 UTC 04:00 逻辑日）并列；`fmtDate` ≤10 位补 `T00:00:00`（本地）vs >10 位 `new Date(iso)`（UTC）口径不一致 | **统一为「只显示逻辑日期」**：`fmtDate` 对纯 `YYYY-MM-DD` 直接字符串格式化（不 `new Date`）；账本行不再显示时刻；视图头注明「按服务器逻辑日期记录，每天 04:00 UTC 结算」；`greeting` / `tasks-date` 同口径 | V-3 手动改浏览器时区（UTC+8 / UTC-5）验证日期不漂移；新增 pytest 断言 `server_logical_date` 与 `events[].logical_date` 格式 | `app.js`、`index.html`（表头说明） |
| **P-05** | **P0** | 登录后让 `/content/version` 返回 500 或 `/game/state` 返回 404 → `boot()` catch 一律 `showAuth()`，已登录用户被踢回登录页 | 区分「鉴权失效」（401 → 清令牌 + 登录页）与「加载失败」（其余 → **保留登录态** + 显示可重试失败态容器 + 重试按钮 + 陈述句提示） | V-3 注入 500/404 验证仍停留主应用且可重试；新增 pytest 确认 404 语义未变 | `app.js`、`index.html`、`style.css`（最小追加失败态样式） |
| **P-06** | **P0** | 后端 `lock_reason` 为 `"tasks_locked: <reason>"` / `"level_locked"`，`app.js:331` 只精确匹配 `level_locked`，红灯锁定统一显示「暂不可打卡」 | 解析 `tasks_locked: ` 前缀展示真实原因；优先用 `/game/state` 已有的 `tasks_locked` / `tasks_lock_reason` 字段；红灯场景复述「打卡不是解除红灯的方式」 | V-3 红灯存档验证引导文案；pytest 断言 `derive_state` 的 `tasks_lock_reason` 字段存在（**只读核对，不改引擎**） | `app.js` |
| **P-07** | P1 | 红灯时 `effect_if_done = 0`，`app.js:321` 显示「侵蚀 0」 | 红灯期改为陈述事实说明（「这棵树现在需要照顾，打卡不会降低侵蚀」），不显示误导性数值 | V-3 红灯存档验证 | `app.js` |
| **P-08** | P1 | 上传缺 `saveId`/`lastSavedAt` 非 int 的 JSON → 422 `detail` 为对象，`ApiError` 序列化后 toast 显示不可读 | 前端按 `validate_game_save` 的真实 schema 预校验（`saveId/createdAt/lastSavedAt/profile/clock/zones/wallet/levels`，`lastSavedAt` 为 int，六分区齐全）；把 422 错误列表翻译成中文陈述句 | 新增 pytest 断言 422 `detail` 结构（**不改 `game_save.py`**）；V-3 上传坏 JSON 验证可读提示 | `app.js` |
| **P-09** | P1 | `renderZoneGrid` 在 `zones` 缺失时兜底 `{health:100, erosion:0, stage:'seedling'}` + GREEN；`grove.trees` 为空时渲染空森林无提示 | 缺失时展示明确空态 / 加载态，**不伪造健康数据**；与 App 侧 Q4 同原则 | V-3 删字段验证空态而非「全绿」 | `app.js` |
| **P-10** | P1 | `#badge-tasks` / `#today-progress` 把 18 个任务（含 ADVANCED 与锁定项）全计入；空列表文案「今天的基础任务都完成了」在仍有未完成进阶任务时出现 | 明确口径为**基础任务**（`tier === 'BASELINE'`），数字与文案一致；空列表改「今天没有待办的基础任务」 | V-3 核对数字；新增 pytest 断言 `tasks_today[].tier` 取值域 | `app.js` |
| **P-11** | P1 | `api()` 对 GET 也设 `Content-Type: application/json` → 跨源触发不必要预检；refresh 失败路径可能重复登出 | 无 body 的请求不发送 `Content-Type`；梳理 `refreshTokens` 失败 → `logout()` 只一次，避免竞态 | V-3 Network 面板确认 GET 无预检；新增 CORS 预检计数断言 | `app.js` |
| **P-12** | P2 | `doRefresh` finally 引用 `#refresh-spin`，`index.html` 只有 `#btn-refresh` | 清理死代码（或补齐 id）；本次**清理** | V-3 刷新后无 JS 异常 | `app.js` / `index.html` |
| **P-13** | P2 | `/game/ledger?limit=50` 硬编码，Web 无「加载更多」，长历史被截断无提示 | 视图头/尾部提示「仅显示最近 50 条」（后端 `le=200` 保留）；P2 不引入在线分页 | V-3 验证提示；pytest 断言 `limit` 边界 `ge=1, le=200` | `app.js`、`index.html` |

- **阶段二禁止触碰**（写入任务卡）：`game_engine.py`、`grove.py`、`game_save.py`、`suggestions.py`、`content_validation.py`、`alembic/*`、`schemas.py`、`routers/*`、`deps.py`、`security.py`、`database.py`、`models.py`、已发布 v1/v2。
- **验收点**：`cd server/api && pytest -q` 全绿（现有 108 条 + 新增契约测试）；P-01～P-13 每条三段记录齐全；`app/src/**` URL 扫描 0 命中。

#### **T05 · 契约回归、live 冒烟与交付闭环**（P0）

- **依赖**：T04（阶段二）；T03（阶段一静态自检，供并集验收）
- **优先级**：P0
- **Source Files**（≥3）：`server/api/tests/test_web_contract.py`（补全断言）、`server/web/assets/app.js`（回归修正）、`04_Docs/FortressLife_v4.0_森林UI设计说明.md`（补 V-1～V-4 报告与遗留项）、`D:/FortressLife/.workbuddy/software-company/02-Design.md`（交付说明补受限验收标注）
- **实现要点**：
  1. §10.2 的 `pytest -q` + live uvicorn/SQLite 19 步冒烟 + Web 双路径端到端（V-1/V-2/V-3）。
  2. §10.1 的 7 条 Android 静态自检（源码一致性、红线扫描、Composable 签名与 import 核对、无新依赖、无 URL 字面量、WCAG 对比度计算）。
  3. V-4：P-01～P-13 每条补齐「复现 / 修复或非缺陷说明 / 回归」三段记录。
  4. 交付说明标注「**APK 未编译 / golden 未重生成 / 真机项未验证**」（Q10）。
- **验收点**：A-01～A-09 静态断言全绿；V-1～V-4 全通过；无 P0 遗留缺陷；遗留项清单（§11）入仓。

### 7.3 任务汇总（依赖与优先级）

| Task ID | 任务名 | 阶段 | 依赖 | 优先级 | 主要文件数 |
|---|---|---|---|---|---|
| T01 | 项目基础设施：视觉令牌 / 主题 / 文档骨架 | 一 | — | P0 | 11 |
| T02 | 森林共享组件层 + 底栏 / 弹窗换皮 | 一 | T01 | P0 | 13 |
| T03 | 核心页面换皮与集成（home / 账本 / 建议卡 / 深色） | 一 | T01, T02 | P0 | 10 |
| T04 | 文档 / 配置 / CORS + Web 客户端契约修复（P-01～P-13） | 二 | — | P0/P1/P2 | 10 |
| T05 | 契约回归 / live 冒烟 / 交付闭环 | 二 | T04（+T03 并集） | P0 | 4 |

---

## 8. 共享知识 / 跨文件约定（Engineer 必读）

1. **颜色只从 token 取**：所有 Composable 颜色一律 `LocalFortressColors.current.*` 或 `ForestSceneColors`（由 `LocalForestSceneColors` 提供）；十六进制色值**只允许**出现在 `Color.kt`、`DarkColor.kt`、`Art.kt`（`UiDesignGuardTest` 豁免名单）。禁止 `color = FortressPalette.Green|Yellow|Stone`（用 `*Ink` 系列）。禁止裸 `Color(0x...)`。
2. **字体与 tnum**：`Type.kt` 只读；数字用 `FortressType.Metric*` / `Label*`（已带 `fontFeatureSettings = "tnum"`），对齐 Web `tabular-nums`。**不重跑字体子集、不引入新字体**。新增中文文案自检脚本（在 `02_Source/fortresslife/` 下执行）：
   ```bash
   python - <<'PY'
   import pathlib, json
   root = pathlib.Path('app/src/main')
   chars = set()
   for p in root.rglob('*'):
       if p.suffix in {'.kt', '.xml', '.json'} and p.is_file():
           chars.update(p.read_text(encoding='utf-8', errors='ignore'))
   new_copy = '森林 看看建议 更多记录 石头账本 当前基石 累计获得 已使用 需照顾 平均健康 棵繁茂 结算今天 今日任务 绿灯 黄灯 红灯 跳到主要内容 还没有记录 完成第一个任务后 这里会出现你的第一行'
   missing = sorted(set(new_copy) - chars - set(' '))
   print('子集外字符:', missing if missing else '无（全部落在现有字符集内）')
   PY
   ```
   若 `missing` 非空，**改写为常用字**，不依赖字体回退。
3. **文案口径**：全简体中文；禁「连续天数 / 全勤 / 完美 / 零侵蚀」；树不会「死」，`withered` = 「需照顾」；错误提示只陈述事实（「这个文件不是有效的 JSON」「今天已经结算过了」），不用感叹号、不用红色警示块、不写「你失败了」；空态用陈述句（「还没有记录。完成第一个任务后，这里会出现你的第一行。」）。
4. **动效与减少动效**：树摇晃 8s `ease-in-out` 错峰（相位 `-1.3s × phaseIndex`）、云漂移 60s/80s 反向、Sheet 位移 0.22s、骨架 1.2s；时长只从 `DesignTokens.Motion` 取。读取系统「减少动态效果」后所有 `infiniteRepeatable` 停止（`animate = false`）；静态截图下 scale 恒为 1f（不触发 golden 漂移）。
5. **时间源**：UI 层**禁止** `System.currentTimeMillis()` / `LocalDate.now()` / `YearMonth.now()`；日期统一 `LocalGameToday.current`（`MainActivity` 提供 `ui.today`），业务层 `GameClock.now()/today()`。石头账本只用存档内已存的 `logicalDate` 字符串与 `doneAt`（epoch millis，用 `Instant` 静态格式化）；场景时段变化（R-17 P2）本次不实现。
6. **contentDescription 命名**：树「<分区名>，<阶段>，健康 N，连续 M 天」；Tab「<标签>，已选中/未选中」+ `Role.Tab` + `selected`；Toast/Snackbar `LiveRegionMode.Polite`；分区卡 `mergeDescendants = true` + `stateDescription`；状态不只靠颜色（中文文字 + ●▲■ + 数值）。
7. **深浅色取值方式**：一律通过 `LocalFortressColors.current`（由 `FortressTheme` 的 `CompositionLocalProvider` 按 `isSystemInDarkTheme()` 注入 `LightFortressColors` / `DarkFortressColors`）；场景专用色通过 `LocalForestSceneColors`。**P0 页面不得直接引用 `FortressPalette.*` 固定浅色**；P1 剩余 route 同类替换。
8. **触控目标**：≥44dp（`DesignTokens.Touch.Min`），主要动作 48dp（`Touch.Comfortable`）；Web 的 42/40/36px 提升到 48/44/44dp；320dp 窄屏 2 列分区卡 + 9.5sp 树标签；`fontScale=2.0` 不截断 / 不重叠；焦点环 3dp `--green` + 2dp offset。
9. **离线红线**：`app/src/**` 的 `.kt/.java/.json`（**含注释**）不得出现 `http(s)://`、账号、token、baseUrl、服务器配置；Manifest 权限不变；依赖白名单不变；`verifyOffline` 与 `RedLineStaticTest` 双扫描。所有 URL 只写在 `server/` 下的文档 / Web 源码。
10. **签名冻结**：任何 Screen / `FortressBottomBar` / `GroveEntryCard` / `TreeArt`（前 4 参）/ `ConfirmDialog` 公开签名不得改（32 张 golden 用例）；新增能力一律用「新增独立组件 + Screen 内部重组 + 带默认值的新增参数 + CompositionLocal」实现。
11. **数据只出本机**：`StoneLedgerSection` 与所有 UI 只读 `GameSave` / `ContentBundle`；不得编造健康数据或石头流水（§3.6）。
12. **API 响应约定（阶段二）**：后端响应无 `{code,data,message}` 包装，直接是 JSON 对象；错误为 FastAPI `{"detail": string | object}`，409 对象带 `error` / `message` / `server_version` / `server_save`；所有日期为服务端逻辑日期 `YYYY-MM-DD`（UTC 04:00 cut）或 ISO-8601 UTC `created_at`；鉴权用 `Authorization: Bearer`，refresh 端点只收 `refresh_token`。`app.js` 不得假定字符串 `detail`。

---

## 9. 任务依赖图（Mermaid）

```mermaid
graph TD
    T01["T01 项目基础设施<br/>视觉令牌 / 主题 / 文档骨架<br/>【阶段一 · P0】"]
    T02["T02 森林共享组件层<br/>forest/* + 底栏 / 弹窗换皮<br/>【阶段一 · P0】"]
    T03["T03 核心页面换皮与集成<br/>home / 账本 / 建议卡 / 深色<br/>【阶段一 · P0】"]
    T04["T04 文档/配置/CORS + Web 契约修复<br/>P-01～P-13 逐条闭环<br/>【阶段二 · P0/P1/P2】"]
    T05["T05 契约回归 / live 冒烟 / 交付闭环<br/>V-1～V-4 + 受限验收标注<br/>【阶段二 · P0】"]

    T01 --> T02
    T01 --> T03
    T02 --> T03
    T04 --> T05
    T03 -.->|"并集静态自检"| T05
    T01 -.->|"v4.0 文档骨架"| T05

    classDef p0 fill:#d7ede1,stroke:#1f7d54,color:#1f2d27;
    classDef p1 fill:#f8ecd6,stroke:#c98a2e,color:#1f2d27;
    class T01,T02,T03,T04,T05 p0;
```

> 阶段一（T01→T02→T03）与阶段二（T04→T05）**两条链并列**，仅 T05 汇聚两阶段的验收证据；T04 不依赖 T01，可与阶段一同时开工（H4）。

---

## 10. 验证命令与验收

### 10.1 Android 侧静态验证（本机无 JDK17 / Android SDK / 模拟器，**不运行 Gradle**）

```bash
cd /d/FortressLife/FortressLife/02_Source/fortresslife

# ① 零 URL 字面量（含注释）：期望 0 命中
grep -RInE "https?://" app/src --include='*.kt' --include='*.java' --include='*.json' || echo "OK: 0 URL"

# ② 裸色值 / 违规文字色：期望仅 Color.kt / DarkColor.kt / Art.kt 之外 0 命中
grep -RInE "Color\(0x" app/src/main/java/com/fortresslife/foundlife/ui \
  --include='*.kt' | grep -vE "/(Color|DarkColor|Art)\.kt:" || echo "OK: 0 裸色值"

# ③ UI 层系统时钟：期望 0 命中
grep -RInE "LocalDate\.now\(\)|YearMonth\.now\(\)|System\.currentTimeMillis" \
  app/src/main/java/com/fortresslife/foundlife/ui --include='*.kt' || echo "OK: 0 系统时钟"

# ④ 蓝色品牌色残留：期望 0 命中
grep -RIn "2563EB" app/src/main/java/com/fortresslife/foundlife/ui --include='*.kt' || echo "OK: 蓝色已清除"

# ⑤ Composable 公开签名 diff（与 main 基线逐字比对）：期望 0 变更
git diff main -- 'app/src/main/java/**/ui/screens/*.kt' \
  'app/src/main/java/**/ui/components/Common.kt' | grep -E '^[+-]\s*fun [A-Z]' || echo "OK: 签名未变"

# ⑥ WCAG 对比度复算（用 §3.2 脚本，浅/深两套 0 个 FAIL）
python - <<'PY'
# 同 UiDesignGuardTest 口径：channel / luminance / contrast；断言所有组合 >= 4.5 / 3.0 / 2.5
# （脚本正文见 02-Design.md §3.2 与 v4.0 设计说明附录）
print("按 §3.2 全表复算，期望：浅色 0 FAIL，深色 0 FAIL")
PY

# ⑦ 依赖白名单与红线断言字符串仍在
grep -n "allowedCoordinatePrefixes" app/build.gradle.kts
grep -n "val Min = 44.dp\|val Comfortable = 48.dp\|const val PillPercent = 50" \
  app/src/main/java/com/fortresslife/foundlife/ui/theme/DesignTokens.kt
grep -n "shapes = shapes" app/src/main/java/com/fortresslife/foundlife/ui/theme/Theme.kt
```

**补充静态审查**（人工逐项打勾）：Composable 签名与 import 核对（新增组件只 import §6.2 白名单内已存在的包）、21 条 route 可达性清单、Manifest 权限 diff、`ContentIntegrityTest` 违禁词、触控目标 ≥44dp、320dp / 200% 字体布局推演、灰度模式状态可辨。

### 10.2 后端实跑验证（Python 3.13.14 可用）

```bash
# V-1：现有 13 个测试文件 + 新增契约测试
cd /d/FortressLife/FortressLife/server/api
python -m pytest -q
# 期望：现有 108 条全绿 + test_web_contract.py 全绿

# V-2：live uvicorn + SQLite fallback 冒烟（另开终端）
cd /d/FortressLife/FortressLife/server/api
DATABASE_URL=sqlite:///./dev.db JWT_SECRET=dev-secret \
CORS_ORIGINS=http://127.0.0.1:3000,http://127.0.0.1:5173,http://127.0.0.1:5500,http://127.0.0.1:8080,http://127.0.0.1:8081,http://127.0.0.1:8090 \
  python -m uvicorn app.main:app --host 127.0.0.1 --port 8000
# 19 步：register → push save → content/version → game/state（6 树）→ suggestions
#        → ledger → task/complete → daily/settle → backup → delete，期望 19/19

# V-3 路径①：跨端口 8090 → 8000（CORS 生效）
cd /d/FortressLife/FortressLife/server/web
python -m http.server 8090 --bind 127.0.0.1
# 浏览器打开 8090，跑：登录 → 森林 → 任务 → 建议 → 账本 → 设置 → 导入导出
# Console 0 error；Network 无意外 4xx/5xx（业务预期 404/409 除外）

# V-3 路径②：同源 Caddy 8080 /api/*
caddy validate --config /d/FortressLife/FortressLife/server/infra/caddy/Caddyfile
# 起 Caddy 后跑同一流程；确认 /api/auth/* 返回 JSON 而非 index.html

# 字体子集 / 新增文案自检
# （脚本见 §8.2，期望「子集外字符: 无」）
```

### 10.3 验收对照

| 项 | Android 侧（静态） | 后端侧（实跑） |
|---|---|---|
| 功能零回归 | 21 route 清单、签名 diff、红线断言字符串、A-01～A-09 静态断言 | — |
| 视觉对齐 | 令牌全表、组件尺寸表、WCAG 全表、深浅色 P0 覆盖 | — |
| 契约一致 | — | §7.1 的 20 个调用点 100% 核对 + P-01～P-13 三段记录 + V-1～V-4 |
| 交付说明 | **「APK 未编译 / golden 未重生成 / 真机项未验证」** | 同上 |

---

## 11. 遗留项（Q9 / Q10，必须入仓说明）

| # | 遗留项 | 原因 | 在具备工具链环境执行的命令 | 禁止做法 |
|---|---|---|---|---|
| L-1 | **截图 golden 未重生成**（32 张：含 320dp / 200% / 深色 / 弹窗） | 本机无 JDK 17 / Android SDK / 模拟器，无法运行 Gradle 与 Robolectric Skia 光栅化 | `cd /d/FortressLife/FortressLife/02_Source/fortresslife && bash build-apk.sh :app:testDebugUnitTest -PupdateGolden=true`，然后**逐张人工查看** `app/build/screenshots/*.png`，确认后提交 `app/src/test/resources/golden/*.fp` | ❌ 删除 / 弱化 / 注释 golden 断言让测试「通过」；❌ 改 `ScreenshotHarness.kt` 的 `MAX_HASH_DISTANCE` |
| L-2 | **APK 未编译 / 未安装** | 同上 | `bash build-apk.sh :app:testDebugUnitTest :app:verifyOffline :app:lintDebug`，再 `bash build-apk.sh` 产出 `01_APK/FortressLife_v3.1.x-debug.apk`；`aapt dump permissions` / `aapt dump badging` 核对 A-02 / A-09 | ❌ 以「静态审查通过」冒充编译通过 |
| L-3 | **真机专属项未验证** | 无模拟器 / 真机 | TalkBack 线性导航、200% 字体逐屏、深色逐屏、PDF 中文字体、SAF 文件选择器、edge-to-edge、桌面小组件渲染、通知权限弹窗 | ❌ 在交付说明里省略标注 |
| L-4 | **场景时段变化（R-17 P2）** | 需可信逻辑时钟，且时间纪律禁 UI 读系统时钟 | P2 单独评估，只能用 `GameClock` / `LocalGameToday` 驱动 | ❌ 用 `LocalDate.now()` 实现 |
| L-5 | **剩余 route 深色全量覆盖（R-12 P1）** | 主理人裁决 P1 | 逐屏把 `FortressPalette.*` 改 `LocalFortressColors.current.*`，再跑 `UiDesignGuardTest` | ❌ 把 P0 页面留浅色残留 |
| L-6 | **石头账本分批展示（R-19 P2）** | 主理人裁决 P2 | `maxDays` 本地分页；不引入网络 | ❌ 接 `/game/ledger` 在线拉取 |

**交付说明固定标注（Q10）**：

> 本次交付为「APK UI 重构 + 前后端接口修复」的设计与实现。**APK 未编译 / golden 未重生成 / 真机项未验证**。Android 侧验收以静态验证为主（源码一致性审查、红线扫描、Composable 签名与 import 核对、无新依赖、无 URL 字面量、WCAG 对比度计算）；后端侧以 `pytest -q`、live uvicorn/SQLite 冒烟与 Web 双路径端到端为实跑依据。

---

## 12. 附：设计自检清单（写文件前逐条确认）

- [ ] 21 条 route 字符串 / 数量 / 层级 / `mainRoutes` 不变；仅 `home` 标签「今日」→「森林」
- [ ] 所有 Screen / `FortressBottomBar` / `GroveEntryCard` / `TreeArt` 前 4 参 / `ConfirmDialog` 签名不变
- [ ] `ui/theme/Type.kt`、`app/build.gradle.kts`、`libs.versions.toml`、`AndroidManifest.xml` 未被修改
- [ ] 色值只出现在 `Color.kt` / `DarkColor.kt` / `Art.kt`；`ForestTokens.kt` 无 `Color(0x...)`
- [ ] `DesignTokens.kt` 的 5 个守卫断言字符串与 `Theme.kt` 的 `shapes = shapes` 仍在
- [ ] WCAG 浅/深两套逐 token 全部达标（§3.2 表），未放宽任何断言
- [ ] `home` 的完成环 / 关卡节奏 / 12 周热力图 / 应急开关 / 页脚 / `submitDay` 全部保留且可从 home 直达
- [ ] 石头账本只用 `wallet` + `dailyRecords` 真实字段，无编造、无系统时钟
- [ ] `withered` 标签用 `--amber`，只有 RED 徽章用红
- [ ] 所有可点击元素 ≥44dp，主要动作 48dp
- [ ] 新增中文文案通过 1960 子集自检，无违禁词
- [ ] `app/src/**` 零 URL 字面量（含注释）；后端修复全部在 `server/` 下
- [ ] P-01～P-13 每条有「复现 / 修复或非缺陷 / 回归」三段记录
- [ ] v4.0 文档入仓，v3.0 文档保留为历史
- [ ] 遗留项 L-1～L-6 与「APK 未编译 / golden 未重生成 / 真机项未验证」写进交付说明

---

> **文档结束**。本设计为唯一实现依据；如与 PRD 或主理人裁决冲突，以主理人裁决（§0.2）为准。
