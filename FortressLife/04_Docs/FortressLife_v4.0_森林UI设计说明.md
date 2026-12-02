# FortressLife v4.0 · 森林 UI 设计说明

> 阶段：第 3 阶段（Task #3，实现）｜设计基准：`server/web/`（`index.html` + `assets/style.css` + `assets/app.js`）
> 上游依据：`.workbuddy/software-company/02-Design.md`（1239 行）、`01-PRD.md`、主理人 Q1～Q10 裁决
> 本文件替代 v3.0「极简数据」视觉规格；`FortressLife_v3.0_UI改造方向.md` 保留为历史记录，不修改。
> **受限验收标注：APK 未编译 / golden 未重生成 / 真机项未验证**（见第八节）。

---

## 一、这次改了什么

| 层 | v3.0「极简数据」 | v4.0「森林」 |
|---|---|---|
| 页面底 | 中性 `#FAFAFA` / 深墨 `#0A0A0A` | 森林纸 `#EEF5EF` / 深墨绿 `#101916` |
| 品牌色 | 蓝色 `#2563EB`（Accent / Heat4） | `--green-deep #1F7D54`（浅）/ `#79D3A7`（深）；`--green` 只留图形层 |
| 主视觉 | 完成环 + 12 周热力图 + 发丝线 | 天空渐变 + 三层山丘 + 太阳 + 错速漂移云 + 六棵错峰轻摇的树 |
| 底栏 | 贴底直角条 | 悬浮胶囊（62dp 高、999 圆角、左右 12dp、选中绿底） |
| 状态表达 | 颜色 + 数值 | 中文「绿灯/黄灯/红灯」+ ●▲■ + 数值，灰度下仍可辨 |
| 深浅色 | 部分旧页面固定浅色 | P0 页面全部 `LocalFortressColors.current.*`，场景色另有一套深色值 |
| 弹层 | Material 默认 Dialog | 26dp 圆角树详情 Sheet / 22dp 二次确认 / 胶囊 Toast / 骨架屏 |

**功能零回归**：21 条 route 字符串、层级、`mainRoutes`、模态优先级（红灯 > 时间篡改 > 事件）、
所有 Screen / `FortressBottomBar` / `GroveEntryCard` / `ConfirmDialog` / `InfoDialog` / `TreeArt` 前 4 参
公开签名**一字未改**。`home` 原有完成环、关卡节奏、六分区脉条、12 周热力图、应急开关、页脚、
`submitDay`、`FeedbackBar` 全部保留在默认收起的「更多记录」折叠区，一次点击即可展开。

---

## 二、新旧令牌映射全表

### 2.1 `FortressPalette` 常量名保留，只换色值

| 常量（浅 / 深同名） | v3.0 浅色 | v4.0 浅色 | v3.0 深色 | v4.0 深色 | Web 变量 / 用途 |
|---|---|---|---|---|---|
| `Paper` / `DataCanvas` | `#FAFAFA` | `#EEF5EF` | `#0A0A0A` | `#101916` | `--bg` 页面底 |
| `Surface` / `DataSurface` | `#FFFFFF` | `#FFFFFF` | `#141414` | `#182420` | `--surface` 卡片 / 浮层 / 顶栏 |
| `SurfaceAlt` / `DataSunken` | `#F4F4F5` | `#F6FAF7` | `#1F1F1F` | `#1D2B26` | `--surface-2` 次级底 / 进度轨道 / 任务行 |
| `Ink` / `DataInk` | `#09090B` | `#1F2D27` | `#FAFAFA` | `#E8F1EC` | `--ink` 主文字 |
| `InkSoft` / `DataInkSoft` | `#52525B` | `#4A5C53` | `#A1A1AA` | `#B9C9C0` | `--ink-2` 次要文字 |
| `Muted`（**新增**） | — | `#5F7268` | — | `#8BA096` | `--muted` 兼容值（见 §2.3） |
| `Line` / `DataLine` | `#E4E4E7` | `#DBE6DE` | `#27272A` | `#2A3A33` | `--line` 边框 / 分隔线 |
| `LineStrong` / `DataLineStrong` | `#71717A` | `#5F7268` | `#71717A` | `#8BA096` | 可交互边界（≥3:1） |
| `Accent` | `#2563EB` | `#1F7D54` | `#60A5FA` | `#79D3A7` | `--green-deep` 主按钮 / 选中 / 焦点 |
| `AccentSoft` | `#DBEAFE` | `#D7EDE1` | `#1E3A8A` | `#1E3A2E` | `--green-soft` 选中底 |
| `Green` | `#16A34A` | `#2F9E6E` | `#4ADE80` | `#4FBF8A` | `--green` 图形层 / 健康条 / 树冠 |
| `Yellow` | `#CA8A04` | `#C98A2E` | `#FACC15` | `#E0AA5B` | `--amber` 黄灯 / **需照顾** |
| `Red` | `#DC2626` | `#B4553F` | `#F87171` | `#D9826C` | `--red` 红灯（仅状态语义） |
| `GreenSoft` / `YellowSoft` / `RedSoft` | 蓝绿 / 亮黄 / 亮红 | `#D7EDE1` / `#F8ECD6` / `#F6E2DC` | 深绿 / 深黄 / 深红 | `#1E3A2E` / `#3A2F1C` / `#3A2420` | 状态胶囊底 |
| `GreenInk` | `#166534` | `#196B47` | `#86EFAC` | `#79D3A7` | 绿灯文字（加深 2 阶） |
| `YellowInk` / `BannerInk` | `#5C3A0A` | `#6B4A10` | `#FDE047` | `#E0AA5B` | 黄灯文字 / 备份横幅 |
| `RedInk` | `#8B1A1A` | `#8A3A28` | `#FCA5A5` | `#D9826C` | 红灯文字 |
| `StoneInk` | `#57534E` | `#5B4630` | `#D6D3D1` | `#C2A780` | 石头文字 |
| `Stone` | `#78716C` | `#8A6F4D` | `#A8A29E` | `#C2A780` | `--stone` 石头 / 账本 |
| `Heat0..Heat4` | 中性→蓝 `#2563EB` | `#F6FAF7`→`#2F9E6E` 森林绿梯度 | 暗槽→亮蓝 | `#1D2B26`→`#4FBF8A` 深绿梯度 | 12 / 52 周热力图 |

**全局清除 `#2563EB`**：`Color.kt`、`DarkColor.kt` 的 Accent / AccentSoft / Heat* 已全部替换为森林色；
`SkinPalettes.of()` 的 `skin_night` 由蓝改深墨绿，皮肤配色不再出现品牌蓝。

### 2.2 新增文件与扩展字段

| 文件 | 内容 |
|---|---|
| `ui/theme/ForestTokens.kt`（新增） | `ForestTokens` 17 令牌数据类 + `LightForestTokens` / `DarkForestTokens`；`ForestSceneColors` 场景色数据类 + `LightForestScene` / `DarkForestScene`；`LocalForestSceneColors`、`LocalContentBundle` 两个 CompositionLocal。**只引用色板常量，不写 `Color(0x...)`**。 |
| `ui/theme/DataColors.kt`（修改） | `FortressColors` 原 25 字段名与顺序不删不改名，末尾追加 `muted` / `greenDeep` / `scene`（均带默认值）；`LightFortressColors` / `DarkFortressColors` 同步；`LocalFortressColors` 保持不动。 |
| `ui/theme/DesignTokens.kt`（修改） | **追加** `Radius.Scene=26.dp` / `Panel=20.dp` / `Sheet=26.dp` / `Modal=22.dp`，`Layout.TabBarHeight=62.dp` / `SceneMinHeight=260.dp` / `SceneMinHeightCompact=230.dp`，`Motion.SwayMs=8000` / `DriftMs=60000`。原有 `Touch.Min=44.dp`、`Touch.Comfortable=48.dp`、`MaxContentWidth=600.dp`、`PillPercent=50`、`FastMs=150` **一字未改**（守卫断言）。 |
| `ui/theme/Theme.kt`（修改） | 两套 colorScheme 自动指向新色板；`CompositionLocalProvider` 追加注入 `LocalForestSceneColors`；`shapes = shapes` / `darkColorScheme(` / `darkTheme: Boolean` 三处断言字符串保留。 |
| `ui/theme/Type.kt` | **只读**。保留 Noto Sans SC + IBM Plex Mono 子集与 `fontFeatureSettings = "tnum"`；不重跑子集、不引入新字体。 |

### 2.3 三处 WCAG 兼容（不放宽任何测试断言）

Web 原值在 App 侧不达标，按「最接近色加深 + 限制用途」处理，落盘后用与 `UiDesignGuardTest.kt`
逐字一致的公式（`channel` / `luminance` / `contrast`）复算：**浅色 0 FAIL，深色 0 FAIL**。

| 问题组合 | Web 原值 | 处理 | 复算结果 |
|---|---|---|---|
| `--muted #7D8F86` 白底 | 3.42（<4.5） | 加深为 `Muted #5F7268`（深 `#8BA096`）；辅助正文只用 `muted` 或 `inkSoft` | 浅 4.63 / 5.13 / 4.87；深 6.45 / 5.77 / 5.31 |
| 白字 on `--green #2F9E6E` | 3.37（<4.5） | 主按钮底改用 `--green-deep #1F7D54`；`--green` 只留图形层 | 浅 5.10；深 9.97 |
| `--green-deep` on `--green-soft`（绿灯胶囊） | 4.15（<4.5） | `GreenInk` 加深 2 阶到 `#196B47`（深 `#79D3A7`） | 浅 5.28；深 6.88 |

其余组合（正文三底、状态胶囊、进度条 ≥3:1、反白 ≥4.5、边界线 ≥3:1、插画图形 ≥2.5:1）
全部通过，逐项数值见 `02-Design.md §3.2`，与本次复算输出一致。

### 2.4 场景专用色（`ForestSceneLight` / `ForestSceneDark`）

| 元素 | 浅色 | 深色 |
|---|---|---|
| 天空渐变 0% / 42% / 100% | `#D9EDDF` / `#CFE8DA` / `#BFE0CD` | `#0D1A15` / `#12231B` / `#16291F` |
| 三层山丘 far / mid / near | `#B7DCC5` / `#9FD0B3` / `#86C49F` | `#1B332A` / `#1F3B2F` / `#244637` |
| 太阳径向 core / edge | `#FFF6D8` / `#FFE9A8` | `#F6F0D0` / `#F6F0D0` |
| 云（白 + alpha） | `#FFFFFF` @ 0.60 | `#FFFFFF` @ 0.12 |
| 树冠三色 | `#2F9E6E` / `#38AB79` / `#4CBB8A` | 同（不随深色变） |
| 树干渐变 | `#9B7653` → `#7A5A3A` | 同 |
| `withered` 枝 / 落叶 | `#8A6F52` / `#C9A86A` | 同 |

**设计裁决**：`withered` 树标签用琥珀色 `--amber`，只有 RED 状态徽章用红；不出现红叉、红色枯树或「失败」文案。

---

## 三、组件清单（`ui/components/forest/`，9 个新增文件）

| 组件 | 签名（首参顺序严格按 §3.4） | 要点 |
|---|---|---|
| `ForestScene` | `(trees: List<GroveTree>, summary: GroveSummary, onTreeClick: (ZoneId) -> Unit, modifier, animate: Boolean = true, reducedMotion: Boolean = false, caption: String? = null)` | 原生 Canvas 自绘天空渐变 / 三层山丘 / 太阳 / 两朵错速漂移云；六树底部对齐等分；说明胶囊；`home` 与 `grove` 共用 |
| `TreeArt` | `(stage: GroveStage, health: Int, modifier, animate: Boolean = true, phaseIndex: Int = 0)` | 前 4 参与旧 `GroveScreen.kt` 声明逐字一致；`phaseIndex` 为带默认值的新增参数；颜色全部取 `ForestSceneColors`，**消除原内联实现的裸色值** |
| `ZoneCard` | `(zoneName, state: ZoneState, health: Int, stage: GroveStage, streakDays: Int, onClick, modifier)` | 2 列网格；radius 14dp；中文状态徽章 + ●▲■ + 健康条；`withered` 标签用 `--amber` |
| `CapsuleTabBar` | `(items: List<NavItem>, currentRoute: String?, onSelect: (String) -> Unit, modifier)` | 由 `FortressBottomBar` 转调；`Role.Tab` + `selected` + `stateDescription`；48dp 项高 |
| `ForestTreeSheet` | `(tree: GroveTree, zoneState: ZoneState, tasks: List<TaskItemView>, redHint: String?, onDismiss, onZoneDetail)` | 26dp 顶部圆角；插画 90dp + 3 项 KV + 该分区任务 + 红灯说明 |
| `AdviceCard` | `(headline, zoneName, reason, action, confidence: Confidence, source, adopted: Boolean, onAdopt, onDismiss, modifier)` | Q3 共享；`ReviewReportScreen` 与 `KnowledgeScreen` 复用；可信度三色胶囊；radius 20dp |
| `StoneLedgerSection` | `(save: GameSave, bundle: ContentBundle?, modifier, maxDays: Int = 30)` | Q4；钱包摘要 + 按逻辑日聚合的真实留痕 + 陈述句空态 |
| `ForestChrome` | `QuickActions` / `MoreRecordsSection` / `ForestTopBar` / `ForestToast` / `ForestSpinner` / `ForestSkeleton` / `ForestConfirmDialog` | 3 胶囊 / 可折叠区 / 顶栏 / 胶囊 Snackbar / 34dp 转轮 / 骨架屏 / 22dp 二次确认 |
| 视图模型 | `LedgerRow(logicalDate, stonesEarned, items)`、`LedgerItem(title, zoneCn, erosionDelta, backfilled)`、`TaskItemView`、`Confidence` | UI 只读，不写回存档 |

**零新增依赖**：全部只用 `androidx.compose.foundation.Canvas` + `Path` / `Brush` / `drawCircle` /
`drawOval` / `drawRoundRect` / `graphicsLayer` + `rememberInfiniteTransition`；禁 WebView、位图、第三方图表库、Lottie、新字体。
`app/build.gradle.kts` 与 `gradle/libs.versions.toml` 只读。

---

## 四、深浅色取值方式

```
FortressTheme(darkTheme = isSystemInDarkTheme())
  └─ CompositionLocalProvider
       ├─ LocalFortressColors  → LightFortressColors / DarkFortressColors
       └─ LocalForestSceneColors → LightForestScene / DarkForestScene
```

P0 深色覆盖范围（Q5）：`home`、`records`、`fortress`、`knowledge`、`me` 五个一级页 +
`tasks`、`report/{reportId}`、`settings`、树详情 Sheet / 确认 Modal / Toast / Loading。
这些页面把直接 `FortressPalette.*` 引用改为 `LocalFortressColors.current.*`，深色下无浅色残留。
**P1 遗留**：其余 route（`calendar`、`training`、`levels`、`level/{id}`、`stories`、`skins`、
`zone/{id}`、`review`、`grove`）的深色全量覆盖（R-12），逐屏同类替换即可。

---

## 五、动效与「减少动态效果」

| 动效 | 时长来源 | 行为 |
|---|---|---|
| 六树轻轻摇晃 | `DesignTokens.Motion.SwayMs = 8000` | `rememberInfiniteTransition` + `infiniteRepeatable(tween, RepeatMode.Reverse)`；第 N 棵相位 `-1.3s × phaseIndex`（用 `initialValue` 错峰实现） |
| 云漂移 | `DesignTokens.Motion.DriftMs = 60000` | 两朵云反向、错速水平漂移 |
| Sheet 位移 | `Motion.NormalMs` 附近 | 0.22s 量级 |
| 骨架屏 | 1.2s | 三段渐变循环 |

**减少动效**：`ForestScene` 的 `reducedMotion` / `animate` 参数为 `false` 时，所有 `infiniteRepeatable`
分支不进入，`sway` 与 `drift` 恒为 0，静态截图下 `scale` 恒为 `1f`（不触发 golden 漂移）。
`animate = false` 同时用于缩略卡（如 `GroveEntryCard`）。系统「减少动态效果」由调用方读取后传入。

---

## 六、触控目标、窄屏与字体

| 项 | Web | App v4.0 |
|---|---|---|
| 主按钮 `.btn` | min-height 42px | **48dp**（`Touch.Comfortable`） |
| 图标按钮 `.icon-btn` | 40×40 | **44×44dp**（`Touch.Min`） |
| 任务按钮 `.task-btn` | min-height 36px | **44dp** |
| Tab 项 | min-height 48px | **48dp**，`Role.Tab` + `selected` |
| 分区网格 | ≤720px 2 列 | 手机固定 **2 列**，gap 12dp（窄屏 8dp） |
| 树标签 | `clamp(10px,1.5vw,12.5px)`；420px 断点 9.5px | 10–12.5sp；**320dp 窄屏 9.5sp** |
| 200% 字体 | 不截断 | `heightIn(min=)` 替代固定高度；标题不用 `maxLines = 1`；不重叠 |
| 焦点环 | `:focus-visible` 3px `--green` + 2px offset | 3dp 焦点环 + 2dp offset |
| 数字 | `tabular-nums` | 沿用 `FortressType.Metric*` 的 `fontFeatureSettings = "tnum"` |

状态不只靠颜色：徽章带中文文字（绿灯/黄灯/红灯）+ ●▲■ 形状 + 数值，灰度模式下仍可辨。

---

## 七、文案口径

- 全简体中文；**不出现**「连续天数 / 全勤 / 完美 / 零侵蚀」类完美主义表达（`ContentIntegrityTest` 红线）。
- 树不会「死」；`GroveStage.WITHERED` 中文标签固定为「**需照顾**」，标签用琥珀色。
- 错误提示只陈述事实：「这个文件不是有效的 JSON」「今天已经结算过了」「存档已在别处更新」；
  不用感叹号、不用红色警示块、不写「你失败了」。
- 空态用陈述句：「还没有记录。完成第一个任务后，这里会出现你的第一行。」
- 红灯文案：「这棵树现在需要照顾。侵蚀到 80 以上时，打卡不会降低侵蚀，请按就医提示处理后再回来。」
- 新增中文文案全部由现有源码/资源中已出现过的汉字组成（1960 子集口径），用 §8.2 字符集并集脚本自检；
  不重跑字体子集、不依赖字形回退。

---

## 八、石头账本的数据口径（Q4，不得编造）

本地 **有** 逐条任务完成留痕：`dailyRecords[].items[]` 的
`taskId / tier / zone / doneAt / erosionDelta / done / backfilled`，以及当日真实聚合 `stonesEarned`；
本地 **没有** 逐条 ±石头金额流水（`stoneGrants` 只有幂等 opId，无金额、无时间）。

因此 `StoneLedgerSection` 实现为：

1. **钱包摘要**（全部来自 `save.wallet`）：当前基石 `stones`、累计获得 `lifetimeEarned`、已使用 `spent`；
2. **按逻辑日聚合的真实留痕**（倒序，最多 `maxDays = 30` 个逻辑日）：逻辑日期字符串直接用存档值，
   当日 `stonesEarned` 为真实聚合（`>0` 显示 `+N` 并用 `--green-deep`，`0` 显示「—」），
   明细为 `items.filter { done }` 的任务名（`bundle.task(id)?.title ?: taskId`）与真实 `erosionDelta`，
   `backfilled = true` 附「补记」标签；**明细不标单条石头金额**；
3. **陈述句空态**：无任何 `done == true` 项时显示「还没有记录。完成第一个任务后，这里会出现你的第一行。」；
4. **视图头**：「按服务器逻辑日期记录，每天 04:00 结算」——不显示易错位的浏览器/系统本地时刻。

**明确禁止**：用 `stoneGrants` 反推金额；用 `Balance.STONE_PER_BASELINE × 完成数` 推算；
伪造 `created_at`；调用系统时钟生成时间；把 `0` 显示成「全绿」或任意健康数据。

---

## 九、遗留项与可执行命令（Q9 / Q10）

| # | 遗留项 | 原因 | 在具备工具链环境执行 |
|---|---|---|---|
| L-1 | **截图 golden 未重生成**（32 张：含 320dp / 200% / 深色 / 弹窗） | 本机无 JDK 17 / Android SDK / 模拟器，无法跑 Gradle 与 Robolectric Skia 光栅化 | `cd 02_Source/fortresslife && bash build-apk.sh :app:testDebugUnitTest -PupdateGolden=true`，然后**逐张人工查看** `app/build/screenshots/*.png`，确认后提交 `app/src/test/resources/golden/*.fp` |
| L-2 | **APK 未编译 / 未安装** | 同上 | `bash build-apk.sh :app:testDebugUnitTest :app:verifyOffline :app:lintDebug`，再 `bash build-apk.sh` 产出 `01_APK/FortressLife_v3.1.x-debug.apk`；`aapt dump permissions` / `aapt dump badging` 核对 A-02 / A-09 |
| L-3 | **真机专属项未验证** | 无模拟器 / 真机 | TalkBack 线性导航、200% 字体逐屏、深色逐屏、PDF 中文字体、SAF 文件选择器、edge-to-edge、桌面小组件渲染、通知权限弹窗 |
| L-4 | 场景时段变化（R-17 P2） | 需可信逻辑时钟，时间纪律禁 UI 读系统时钟 | 只能用 `GameClock` / `LocalGameToday` 驱动 |
| L-5 | 剩余 route 深色全量覆盖（R-12 P1） | 主理人裁决 P1 | 逐屏把 `FortressPalette.*` 改 `LocalFortressColors.current.*` 后跑 `UiDesignGuardTest` |
| L-6 | 石头账本分批展示（R-19 P2） | 主理人裁决 P2 | `maxDays` 本地分页；不接在线拉取 |

> ❌ 禁止：删除 / 弱化 / 注释 golden 断言让测试「通过」；改 `ScreenshotHarness.kt` 的 `MAX_HASH_DISTANCE`；
> 以「静态审查通过」冒充编译通过；在交付说明里省略标注。

**交付说明固定标注**：本次交付为「APK UI 重构 + 前后端接口修复」的设计与实现。
**APK 未编译 / golden 未重生成 / 真机项未验证**。Android 侧验收以静态验证为主
（源码一致性审查、红线扫描、Composable 签名与 import 核对、无新依赖、无 URL 字面量、WCAG 对比度计算）；
后端侧以 `pytest -q`、live uvicorn/SQLite 冒烟与 Web 双路径端到端为实跑依据。

---

## 十、静态自检清单（四个零，含注释）

1. `ui/` 下除 `Color.kt` / `DarkColor.kt` / `Art.kt` 外 **0 个** `Color(0x...)`；
2. `ui/` 下 **0 个** 系统时钟读法；
3. `app/src/**` **0 个** `http(s)://`（含注释），0 个账号 / token / baseUrl / 服务器配置；
4. `ui/` 下 **0 个** `#2563EB`，`app/build.gradle.kts` 与 `gradle/libs.versions.toml` **0 新增依赖**；
5. Composable 公开签名与 main 基线 diff 为 0；21 条 route / `mainRoutes` / 模态优先级不变；
6. WCAG 浅 / 深复算 0 FAIL；
7. 守卫断言字符串（`mergeDescendants = true`、`DesignTokens.Touch.Min`、`onClickLabel = "导出备份"`、
   `rememberSaveable`、`size(48.dp)`、`onOpenKnowledge(entry.anchor)`、「搜索标题或正文」、
   `vm.dismissEvent(pending.pendingId)`、「不会自动清空数据」、`paneTitle`、`statusBarsPadding()`、
   `shapes = shapes`、`darkColorScheme(`、`darkTheme: Boolean`）全部仍在。

---

## 十一、验收报告（V-1～V-4）

见 `.workbuddy/software-company/03-Implementation.md`（实现报告）：逐任务静态自检结果、
P-01～P-13 的「复现 / 修复或非缺陷说明 / 回归」三段记录、pytest 结果与命令、全局一致性审查结论。
