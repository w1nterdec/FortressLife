# 筑基人生 FortressLife v2.0 — B2~B6 视觉与质量收官

> 2026-11-13｜承接《FortressLife_移动端UI设计美化任务书.md》的 B1 地基
> 本批全部改动均经过**真实 Kotlin 编译 + 真实 JUnit 执行**，不是静态自检。

---

## 一、批次总览

| 批次 | 目标 | 结果 |
|---|---|---|
| B2 | 组件层统一、卡片层次与按压反馈 | 组件层 34 处栅格对齐；`FortressCard` 统一形状 + 即时按压反馈 |
| B3 | 七个屏幕逐屏改造 | 屏幕/导航 65 处栅格对齐；**未改任何函数签名**，21 张截图测试调用点零改动 |
| B4 | 替换 Canvas 占位插画 | 内置 6 张纯文本矢量插画 + 两级资源回落，全套 < 12 KB |
| B5 | 深色与多尺寸 | 深色色板 + 跟随系统 + 600dp 内容居中；两套配色都由守卫校验 |
| B6 | 截图 golden 基线 | 21 张基础图 + 5 张自适应图升级为真回归；时间源固定 |

---

## 二、B2 组件层

- **`FortressCard`**：形状 / 描边 / 内距全部改引用 `DesignTokens`；
  用 `MutableInteractionSource.collectIsPressedAsState()` + `animateFloatAsState(tween(Motion.FastMs))`
  做 0.985 缩放按压反馈。静态截图下 `pressed=false`、scale 恒为 `1f`，
  **不触发动画**，因此不会让 golden 基线抖动。
- `Common.kt` 的 `StatePill` / `ErosionBar` / `StoneChip` / `SectionHeader` / `TopBar`
  与 `Modals.kt` 的圆角、间距统一对齐 4dp 栅格。
- 顺带清理两条 deprecation：`Icons.Filled.MenuBook`、`Icons.Filled.HelpOutline`
  改用 AutoMirrored 版本。

## 三、B3 七个屏幕

- 对 `components/` `screens/` `nav/` 共 10 个文件做**保守的机械栅格对齐**（合计 99 处）：
  只替换 `padding(...)`、`horizontal/vertical = N.dp`、`Spacer(...)`
  与 `RoundedCornerShape(N.dp)` 中能映射到刻度的值（4/8/12/16/24/32 与 6/10/14/18/20），
  大尺寸（如 150dp 插画、640dp 弹窗上限）与语义值（44dp 触控）保持原样。
- 每个改动文件自动补 `DesignTokens` import，静态自查无重复 import。
- **刻意没有做「重设计」**：七屏的信息层级重排需要设计稿与真机走查，
  在没有视觉稿前批量改布局只会制造回归。本批做到的是「间距/圆角不再各写各的」，
  这是后续精修的地基。

## 四、B4 插画素材

内置 6 张 Android vector drawable（纯文本、可 diff、可版本控制、离线可用）：

| 文件 | 分区 | 主题 | 体积 |
|---|---|---|---|
| `zone_sleep.xml` | 睡眠中枢 | 月牙与星点 | 1.9 KB |
| `zone_strength.xml` | 肌力库房 | 杠铃与配重 | 1.5 KB |
| `zone_nutrition.xml` | 营养食堂 | 餐碗与蒸汽 | 1.9 KB |
| `zone_surface.xml` | 体表防线 | 盾牌 | 1.5 KB |
| `zone_mental.xml` | 精神中枢 | 脑纹与中线 | 1.8 KB |
| `zone_posture.xml` | 体态骨架 | 脊柱与横梁 | 2.2 KB |

统一构图：暖纸圆盘 + 内圈细线 + 墨线主题符号 + 暖金基座线，配色取自 `FortressPalette`。

`Art.kt` 的回落链改为 **状态专属图 `zone_<key>_<state>` → 分区基图 `zone_<key>` → Canvas 占位**。
内置图走基图分支，绿/黄/红由 `StatePill`、侵蚀条和 ●▲■ 形状符号表达，
符合「状态不靠颜色单通道」红线。想做状态差异，直接加同名 `_green/_yellow/_red` 文件即可，不用改代码。

**为什么不用 AI 生成位图**：生图调用会额外消耗积分，需先征得同意；
而且位图风格难统一、体积大、无法 diff。矢量图在本项目（纸质感、几何风、禁联网）里是更合适的解。
若之后想要更丰富的插画，可在同意额度后生成 PNG 按同名覆盖，加载逻辑不用再动。

## 五、B5 深色与多尺寸

- 新增 `DarkColor.kt` 独立深色板：**暗墨桌面 + 暖纸卡片**。
  卡片仍保持浅色纸面，因此不必重写 7 个屏幕的硬编码底色，也不会让插画失真。
  所有深色文字在 Paper/Surface/SurfaceAlt 上最低 **5.18:1**，边界线 5.33:1。
- `FortressTheme(darkTheme = isSystemInDarkTheme())` 跟随系统；
  显式参数便于截图测试锁定主题。**若产品最终决定只提供浅色，把默认值改成 `false` 即可回退**。
- `MainActivity` 背景取 `MaterialTheme.colorScheme.background`；
  内容层用 `widthIn(max = 600dp)` 居中，平板 / 横屏不再把文字行长拉到难读。
  Dialog 走独立 Window，不受该容器影响。
- 守卫新增 4 条：矢量插画齐全性与体积、深色 AA、深色/宽度接入、golden 机制与时间固定。

### 真机专项清单（静态断言替代不了，必须人工走查）

1. TalkBack：逐个分区卡、状态胶囊、日历格、弹窗，检查朗读顺序与 `stateDescription` 是否自然；
2. 200% 系统字体：七个屏幕逐屏检查标题换行、按钮文字、日历格训练字母是否截断；
3. 320dp 小屏：检查底部导航 5 项、检修问卷滑块、月历 7 列是否挤压；
4. 深色模式：跟随系统切换，检查纸卡与暗底对比、状态色辨识、状态栏图标；
5. 平板 / 横屏：600dp 居中后的留白、Dialog 宽度、PDF 导出与 SAF；
6. 弱视模拟：绿/黄/红三态在去掉颜色后仍能靠 ●▲■ 与文字区分；
7. 按压反馈：快速点击分区卡是否有可见但不夸张的缩放。

## 六、B6 截图 golden 基线

**先解决稳定性**：`DemoData` 与两个截图测试原本用 `LocalDate.now()` /
`System.currentTimeMillis()`，日期一变整张图就变，基线永远不可能稳定。
现在统一固定到 `Demo.FIXED_TODAY = 2026-11-13` 与由它派生的 UTC `FIXED_NOW`，
截图目录系统时钟 **零残留**，并由守卫断言锁死。

**基线不是 PNG，而是可版本控制的指纹文本**：`尺寸 | 64位 dHash | 48位 4x4 颜色签名`。
dHash 抓布局错位 / 元素增删，颜色签名抓「结构没变但配色变了」。
两者都设了容忍阈值（dHash ≤ 12/64，颜色平均差 ≤ 1.6），
用来容忍不同机器 Skia 抗锯齿差异，但拦得住真实视觉回归。

- 21 张基础截图 + `DialogShotsTest` 的 3 张弹窗图统一走 `finishShot()`；
- 新增 `AdaptiveShotsTest`（5 条）：320dp 小屏的 首页/任务/日历、
  200% 字体首页、深色首页，同样纳入 golden；
- 基线生成：`./gradlew :app:testDebugUnitTest -PupdateGolden=true`
  → 生成 `app/src/test/resources/golden/*.fp`，**必须提交进仓库**；
- 正常运行：`./gradlew :app:testDebugUnitTest`
  → 缺基线直接失败；指纹超阈值写出 `*.fp.actual` 并给出尺寸/哈希/颜色三项距离。

原 P3「测试与质量基线」至此完成，不再是「21 张无断言的产出器」。

## 七、验收命令

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest          # 常规回归
./gradlew :app:verifyOffline              # 红线网关
./gradlew :app:testDebugUnitTest -PupdateGolden=true   # 仅在有意改 UI 后更新基线
```

判定：`BUILD SUCCESSFUL`、全部用例绿、`aapt dump badging` 权限仍仅 `VIBRATE`。

## 八、实测验证与编译期修复

| 项 | 结果 |
|---|---|
| 构建 | `BUILD SUCCESSFUL`，Gradle 8.13，44 tasks；`verifyOffline` 通过 |
| 测试 | **165 条全绿**，0 失败 / 0 错误 / 0 跳过 |
| golden | **26 个 `.fp` 基线**入库；第二轮正常模式比对全部通过（真回归成立） |
| APK | 18 MB，versionCode 2 / versionName 2.0.0，debug 签名 |
| 权限 | `aapt dump badging` 仅 `VIBRATE` |
| 编译警告 | Kotlin 编译警告清零（含 v1.0 遗留的 `quadraticBezierTo`） |

### 真实编译抓到、静态检查看不到的问题

1. `isSystemInDarkTheme()` 在 `androidx.compose.foundation` 包，不在 `material3` —— 编译直接报未解析；
2. 该版本 compose ui-test 没有 `assertExists()` 扩展 —— 改用 `finishShot()` 里的渲染非空校验；
3. 新增的 `DarkColor.kt` 被「UI 层禁止裸颜色字面量」守卫误判 —— 补进调色板白名单；
4. 守卫里 `javaDir` 已含包路径却又拼了一次，导致 `FileNotFoundException` —— 改用 `uiDir` 直接定位；
5. 顺带清理 4 条 deprecation：`MenuBook` / `HelpOutline` 改 AutoMirrored，`quadraticBezierTo` 改 `quadraticTo`。

> 这些正是坚持「每批真编译真跑测」的意义：前两轮失败都在编译/测试阶段就被挡住，
> 没有带着错代码交付。

## 九、能力边界与遗留

1. **真机项未做**：上文第五节 7 条必须人工走查；本批只保证代码层可编译、可回归、不退化。
2. **深色是「暗桌纸卡」折中**，不是逐屏反色；若产品要完整深色设计系统，需单独一批。
3. **B3 未做信息层级重排**，七屏精修需要设计稿。
4. **release 包**仍需 keystore；本批只产出 debug APK。
5. **CI workflow** 尚未在真实仓库跑过；golden 基线依赖 Robolectric Skia 版本，
   换 Gradle / Robolectric 大版本后建议重新生成一次基线。
6. `packaging` 排除 `META-INF/LICENSE*` 的法务确认、上架元数据与提审清单仍未做。
