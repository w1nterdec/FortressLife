# 筑基人生 FortressLife v2.0 — 第三批（P2：UI 时间口径 / 无障碍 / 断链）

> 承接 `FortressLife_v2.0_P0_变更说明.md` 与 `FortressLife_v2.0_P1_构建与发布可信.md`。
> 同样**原地修改** `02_Source/fortresslife`；`01_APK/app-debug.apk` 仍是 v1.0 产物。

---

## 一、本批目标

把 P1 遗留的 UI 层欠账一次收掉：时间口径分裂、TalkBack 几乎空白、
触控目标偏小、动态字体截断、几处「有 UI 但接线断了」，以及杀进程丢表单内容。

| 模块 | 内容 | 验收 |
|---|---|---|
| P2-A | 12 处系统时钟收敛到可信游戏逻辑日 | `UI层不得直接读取系统时间` 静态断言 |
| P2-B | TalkBack 语义 / 44dp 热区 / 动态字体 / edge-to-edge 安全区 | `无障碍语义与触控目标已落地` 静态断言 |
| P2-C | 备份横幅导出、分区→手册跳转、知识库搜索、事件弹窗兜底、表单状态保存 | `关键表单状态与UI断链已修复` 静态断言 |

**红线兼容性**：未新增权限、依赖、网络调用。知识库搜索是纯内存 `contains`，
`LocalGameToday` 只在时间包里读一次系统当天作为截图测试兜底，生产路径由
`MainActivity` 用 ViewModel 的可信逻辑日覆盖。

---

## 二、逐项修复清单

| 编号 | 问题（v1.0 / P1 遗留） | 修复 |
|---|---|---|
| P2-01 | HomeScreen / CalendarScreen / SettingsScreen 共 12 处 `LocalDate.now()` / `YearMonth.now()`，时间被篡改时「游戏冻结日期 / 界面真实日期」两套口径 | 新增 `core/time/GameToday.kt` 的 `LocalGameToday` CompositionLocal；`MainActivity` 在 `setContent` 里 provide `ui.today`；三个屏幕与 `MonthGrid` 全部改读 `LocalGameToday.current`。**刻意不改任何 Screen 的函数签名**，21 张截图测试零改动 |
| P2-02 | 六大分区卡只有颜色/符号，TalkBack 读不出状态；首页 `ErosionBar(showLabel=false)` 只剩一条纯色条 | 分区卡与 `ErosionBar` 加 `semantics(mergeDescendants = true)` + `contentDescription`（「睡眠中枢，黄灯，侵蚀 63 / 100」）+ `stateDescription`；`FortressCard` 可点击时标注 `Role.Button` |
| P2-03 | 日历 42 个日期格只有颜色与 `●◆▲▨` 符号，读屏完全无信息；格子约 40dp | 每格加合并语义（日期 + 选中/打卡/事件/关卡/忙碌期/训练组），热区 `sizeIn(minHeight = 44.dp)`，训练字母 8sp → 10sp |
| P2-04 | 红灯强制弹窗 `fillMaxSize()` 无 `statusBarsPadding()`，edge-to-edge 下红色 header 画到状态栏后；无 `paneTitle` | 补 `statusBarsPadding()` + `navigationBarsPadding()` + `paneTitle = "红灯就医指引…"` |
| P2-05 | 帮助按钮 `size(32.dp)`、备份横幅「导出」文字无热区 | 帮助按钮 48dp；「导出」改为 44dp × 44dp 的 `clickable(Role.Button, onClickLabel)` |
| P2-06 | 固定 `dp` 高度（150 / 96 / 120 / 84）+ `TopBar` 的 `maxLines=1` 在 200% 字体下截断 | 容器高度改 `heightIn(min = …)`、事件弹窗上限 640→720dp、`TopBar` 去掉单行省略 |
| P2-07 | 首页备份横幅的「导出」是纯 `Text`，`onClick` 形参从未使用，**点了没反应** | 接上 `backupLauncher.launch("fortresslife-backup-$today.json")` |
| P2-08 | `ZoneDetailScreen` 声明 `onOpenKnowledge` 却零调用，「对应知识库」条目是纯文本 | 条目加 44dp `clickable`，跳 `knowledge?anchor=...`；同时让任务页问号跳转链路真正闭环 |
| P2-09 | 工程方案 3.4 #14 承诺的知识库本地搜索不存在 | `KnowledgeScreen` 加 `OutlinedTextField`，纯内存按标题/正文 `contains` 过滤，空结果有提示；无网络、无索引 |
| P2-10 | `EventDialog.onFinished` 在 NavHost 传空 `{}`，异常情况下弹窗可能卡死 | 改为 `vm.dismissEvent(pending.pendingId)` 兜底（P0 已在 ViewModel 侧加过另一道兜底） |
| P2-11 | 引导进度、检修问卷 11 个字段、日历月份/选中日、体感滑块、事件已选项全用 `remember`，杀进程即丢 | 全部改 `rememberSaveable`；日历用 `Int/Long` epoch 存基本类型避免 `LocalDate` 的 Bundle 兼容风险 |

---

## 三、关键设计：为什么用 CompositionLocal 而不是改函数签名

三个屏幕被 21 个截图用例直接以 `setContent { Screen(...) }` 渲染，不经过 NavHost。
若给它们加必填 `today` 参数，就要同步改所有截图用例；若加带 `LocalDate.now()`
默认值的参数，等于把系统时钟又写回 UI 层，静态断言立刻失效。

最终方案：
- `core/time/GameToday.kt` 定义 `LocalGameToday`，默认值取系统当天——**只服务于独立预览/截图测试**；
- `MainActivity` 在 `setContent` 里 `CompositionLocalProvider(LocalGameToday provides ui.today)`，
  生产路径整棵界面树都读可信游戏时间；
- `ui/` 目录由 `RedLineStaticTest` 强制禁止出现任何系统时钟调用。

这样截图内容保持不变，UI 函数签名一个没动，生产口径却是统一的。

---

## 四、新增 / 修改文件

**新增**
```
app/src/main/java/com/fortresslife/foundlife/core/time/GameToday.kt
```

**修改**：`MainActivity.kt`、`ui/screens/HomeScreen.kt`、`CalendarScreen.kt`、
`SettingsScreen.kt`、`TaskScreen.kt`、`ReviewScreen.kt`、`KnowledgeScreen.kt`、
`ui/components/Common.kt`、`Modals.kt`、`ui/nav/FortressNav.kt`、
`RedLineStaticTest.kt`（+3 条静态断言）、`README.md`。

---

## 五、静态自检结果（本机仍无法编译）

| 检查 | 结果 |
|---|---|
| 全部 `.kt` / `.gradle.kts` 括号平衡 | 通过 |
| 重复 import / `remember` / `rememberSaveable` import 一致性 | 通过 |
| `ui/` 目录系统时钟扫描（12 处已清零） | 通过，0 命中（唯一 `LocalDate.now()` 在时间包） |
| P2 新增 3 条静态断言的前提逐项模拟 | 全部成立 |
| `content.json` 结构与 12 条建议锚点 | 通过 |
| 当前 `@Test` 总数 | **148**（P1 后 145 + 本批 3） |

> 补充说明：本批交付时还没有构建环境；**后续已补齐便携工具链并完成真实编译，
> 148 条测试（含本批 3 条静态断言）全部通过**，见 `FortressLife_v2.0_打包验收报告.md`。
> 但**真机上的 TalkBack 与 200% 字体实测仍未进行**，静态断言不能替代它们。

---

## 六、仍需真机 / 人工确认

1. TalkBack 完整走一遍「红灯 → 滚到底 → 确认」链路（工程方案 DoD 最后一条）。
2. 200% 字体、320dp 小屏下逐页看是否仍有截断；`heightIn(min=…)` 只是放宽下限，
   极端长文本仍可能溢出，需要真机观察。
3. `enableEdgeToEdge()` 下状态栏/导航栏图标对比度（项目固定浅色主题）。
4. 截图测试仍是「产出器、零断言」，本批 UI 改动没有 golden 基线保护，
   `./gradlew :app:testDebugUnitTest -PshotDir=./screenshots` 后请人眼过一遍 21 张图。

---

## 七、剩余任务清单（P3 候选）

按优先级：

1. **截图测试升级为真回归**：golden 基线 + 感知哈希比对，并参数化 `w320dp` / `fontScale=2.0`；
2. **深色模式 / 横屏 / 平板**：`darkColorScheme`、`values-sw600dp`、解除 portrait 锁（需产品决策，
   工程方案与 `test_checklist` 目前对深色模式自相矛盾）；
3. **维稳时代季度评估**：`QuarterRecord` 目前仍是 `required=0/done=0` 的空壳；
4. **ViewModel 读-改-写串行化**（审计 M14）：`Mutex` 或 actor 化 `mutate`；
5. **玩法深化**：检修三步表单 + 相册 Uri、训练近 8 周趋势图、通关 3 页叙事、恢复页三选项；
6. **发布收尾**：真机跑 PDF 中文字体与 SAF、`packaging` 排除 LICENSE 的法务确认、
   上架元数据与 ASO 素材、商店提审清单。

---

## 八、验收命令

```bash
cd FortressLife/02_Source/fortresslife
./gradlew :app:verifyOffline                 # 红线网关
./gradlew :app:testDebugUnitTest            # 148 条
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease             # 需先配 P1 的签名材料
```
