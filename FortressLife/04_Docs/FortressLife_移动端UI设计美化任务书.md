# 筑基人生 FortressLife — 移动端 UI 设计美化任务书

> 版本：v2.0 美化批次 B1（设计系统地基）｜2026-11-13
> 后续 B2~B6 已于同日完成，见 `FortressLife_v2.0_B2-B6_视觉与质量收官.md`
> 适用对象：Android / Jetpack Compose 单机 App，包名 `com.fortresslife.foundlife`

---

## 一、任务范围与边界

本任务指**移动端 App 自身界面的设计美化**，不含桌面主题、图标包、系统皮肤。

**不可逾越的前提**（沿用既有五条红线）：

1. 不联网、不引入第三方 UI / 图片 / 动画库（依赖白名单由 `verifyOffline` 守）；
2. 不改业务逻辑、存档结构与 `Balance` 数值；
3. 所有视觉产物必须是本地资源或纯代码绘制，可随 APK 离线分发；
4. 状态不能只靠颜色区分（图形 + 文字 + 形状三通道）；
5. 每批改动必须通过真实编译与全量单元测试，不依赖「看着差不多」。

**本批能力变化**：本机已搭好便携工具链（JDK 17 / SDK 35 / Gradle 8.13），
因此 B1 起所有改动都**真编译、真跑测**，不再只做静态自检。

---

## 二、现状量化诊断（B1 开工前）

| 维度 | 现状 | 量化结果 |
|---|---|---|
| 配色 | 有统一 `FortressPalette`，但**图形色与文字色混用** | 三档状态文字 AA 达标 **0/3**；最低黄灯文字 2.66:1（要求 4.5:1） |
| 状态胶囊 | 状态原色直接画在自家浅底上 | 绿 3.24、黄 **2.41**、红 4.46，均未达 4.5 |
| 进度条 | 填充用图形色、轨道用 `SurfaceAlt` | 黄灯填充 vs 轨道仅 2.46:1（非文本要求 3:1） |
| 次要文字 | `InkSoft` 在 `SurfaceAlt` 上 | 4.50:1，**正好卡线无余量**，底色微调即破 |
| 尺寸 | 无刻度，全靠裸数字 | UI 层 **168 处**裸 dp/sp；圆角出现 6/10/14/16/18/50 六种值 |
| 触控目标 | P2 已补 44/48dp | 但是硬编码字面量，无法统一调整 |
| 形状 | 未向 Material3 提供 `Shapes` | Button / Dialog / Card 各用默认圆角，与卡片不一致 |
| 主题 | 仅浅色 | 工程方案与测试清单对深色模式表述冲突，**需产品决策**（见第七节） |
| 插画 | 6 分区 + 事件插图均为 Canvas 程序绘制占位 | 未引入真实插画素材 |
| 动效 | 几乎无 | 只有引导页 `delay`，无统一时长刻度 |

诊断方法：WCAG 2.1 相对亮度公式逐对计算；裸数字由正则扫描 `ui/` 全目录统计。

---

## 三、美化目标（可验收，不靠主观评价）

| 编号 | 目标 | 判定方式 |
|---|---|---|
| G1 | 所有正文 / 状态文字 ≥ 4.5:1 | `UiDesignGuardTest` 确定性计算 |
| G2 | 非文本图形（进度条、边界）≥ 3:1 | 同上 |
| G3 | 尺寸来自唯一刻度，不再新增裸数字 | 静态扫描 + 逐批迁移 |
| G4 | 视觉规范可回归，不依赖人眼与截图 | 纯 JVM 单元测试，挂 CI |
| G5 | 不退化 | 全量测试全绿、`assembleDebug` 成功、红线网关通过 |

---

## 四、B1 落地的规范（设计系统地基）

### 4.1 颜色按用途分层

| 层 | 用途 | 色值 |
|---|---|---|
| 图形层 | 插画、大面积色块 | `Green #4C8C5A` / `Yellow #C98A1E` / `Red #B3392F` / `Stone #B08C4F` |
| 文字层 | 正文、图标、细线图形、进度填充 | `GreenInk #396B44` / `YellowInk #845A12` / `RedInk #A6332A` / `StoneInk #7A6136` |
| 浅底 | 状态胶囊、提示卡 | `GreenSoft` / `YellowSoft` / `RedSoft`（不变） |
| 辅助 | 次要文字 / 装饰线 / 交互边界 | `InkSoft #666259` / `Line #D9D2C4` / `LineStrong #8F8877` |
| 专用 | 备份横幅文字 | `BannerInk #7A5514`（原为散落在 HomeScreen 的裸字面量，观感不变） |

**取舍说明**：黄灯文字由明亮琥珀 `#C98A1E` 改为深金棕 `#845A12`。
插画与状态色块仍用原色，因此分区图的整体观感不变；
代价是黄灯「警示感」略沉，收益是从 2.66:1 提升到 5.49:1，
200% 字体与弱视用户下真正可读。所有新色值都留了 ≥0.4 的对比度余量，
避免日后微调底色立刻破线。

修复后实测（纸底 / 卡面 / 浅凹底）：

- 文字层最低 4.89:1（StoneInk on SurfaceAlt），全部达标；
- 状态胶囊最低 4.98:1（YellowInk on YellowSoft），全部达标；
- 进度条填充最低 5.08:1（YellowInk vs 轨道），超过 3:1 要求；
- 反白按钮文字最低 5.78:1；交互边界线 3.18:1。

### 4.2 尺寸刻度（`DesignTokens.kt`）

- **4dp 栅格**：`Xs 4 / Sm 8 / Md 12 / Lg 16 / Xl 24 / Xxl 32`，屏幕统一边距 16dp；
- **圆角**：`Sm 8 / Md 14 / Lg 18 / Xl 24`，胶囊用 `PillPercent 50`；
- **触控**：`Min 44dp` / `Comfortable 48dp`；
- **布局**：`MaxContentWidth 600dp`（平板/横屏居中）、`MinPaneWidth 320dp`、进度轨道 7dp；
- **图标**：18 / 24 / 32 / 150dp；
- **动效**：`Fast 150ms` / `Normal 250ms` / `Slow 400ms` / `Celebration 900ms`。

`Theme.kt` 已把 `Shapes(small/medium/large)` 挂到 `MaterialTheme`，
Button / Dialog / Card 默认形状与卡片统一。

### 4.3 防回退守卫（`UiDesignGuardTest.kt`，8 条）

纯 JVM 计算，无需真机 / 截图 / 模型 / 网络：解析 `Color.kt` 的十六进制常量，
按 WCAG 公式断言正文 AA、胶囊 AA、进度条 3:1、反白 AA、边界 3:1、图形可区分、
刻度唯一来源与触控下限，并扫描 `ui/` 禁止再出现裸颜色字面量、
禁止把不达标的图形色直接用作 `color =`。

> 与 `RedLineStaticTest` 的关系：后者守「有没有实现」，前者守「数值达不达标」。
> P2 那条绑死 `sizeIn(minWidth = 44.dp` 的断言已升级为「必须引用触控 token」，
> 数值改由守卫测试保证，避免 token 化被误判为回退。

---

## 五、后续批次（B2~B6 已完成，详见收官文档）

| 批次 | 内容 | 主要文件 |
|---|---|---|
| **B2 组件层统一** | `Common.kt` / `Modals.kt` 剩余裸数字全量迁移；卡片层次（描边 / 色调 / 按压反馈）；状态切换与弹窗进出场动效按 `Motion` 统一 | components/* |
| **B3 逐屏改造** | 分区卡信息层级、任务勾选态、月历格密度、检修报告卡与趋势图、训练记录卡、知识库卡片、设置分组，按 Home → Task → Calendar → Review → Training → Knowledge → Settings 顺序 | screens/*（7 个） |
| **B4 插画与素材** | 替换 Canvas 占位图为本地矢量/位图插画；应用图标、启动屏、皮肤视觉统一 | ui/art/*, res/ |
| **B5 适配与真机** | 深色模式（需先决策）、平板 / 横屏 `MaxContentWidth` 落地、TalkBack 走查、200% 字体与 320dp 小屏实测 | 全 UI + 真机清单 |
| **B6 视觉回归** | 21 条截图测试从「产出器」升级为 golden 基线，与守卫测试合流；参数化 320dp / fontScale 2.0 / 深色 | test/ |

原定的 **P3「测试与质量基线」并入 B6**，避免两批重复动截图测试。

> B2~B6 的实际落地、验证结果与能力边界见
> `FortressLife_v2.0_B2-B6_视觉与质量收官.md`；下表保留作为规划口径。

---

## 六、验收方式

```bash
# 在工程根执行（或运行 build-apk.sh 一键复现工具链）
./gradlew :app:testDebugUnitTest      # 含 UiDesignGuardTest 8 条
./gradlew :app:assembleDebug          # 产出可安装 APK
./gradlew :app:verifyOffline          # 红线网关（已挂 preBuild / check）
```

判定：`BUILD SUCCESSFUL`、0 失败 / 0 错误、`aapt dump badging` 权限仍仅 VIBRATE。

### B1 实测结果（2026-11-13，本机便携工具链）

| 项 | 结果 |
|---|---|
| 构建 | `BUILD SUCCESSFUL`，Gradle 8.13，44 tasks；`verifyOffline` 网关通过 |
| 测试 | **156 条全绿**，0 失败 / 0 错误 / 0 跳过（原 148 + 新增 `UiDesignGuardTest` 8 条） |
| APK | 18 MB，versionCode 2 / versionName 2.0.0，debug 签名 |
| 权限 | `aapt dump badging` 仅 `VIBRATE`，红线未破 |
| 顺带清理 | `Icons.Filled.MenuBook` 改用 AutoMirrored 版本，消除一条 deprecation 警告 |

> 与 P0~P2 不同，B1 **经过真实 Kotlin 编译与真实 JUnit 执行**，不是静态自检。
> 编译期间暴露的问题（若有）会在本节如实记录；本批未出现编译错误。

**真机专项不可替代**：TalkBack 朗读顺序、200% 字体截断、深色模式观感、
弱视模拟下的状态辨识、PDF 中文字体与 SAF，这些必须人工走查，
静态断言只能保证「不退化」，不能保证「好看」。

---

## 七、待决事项与能力边界

1. **深色模式需求冲突**：工程方案写「只提供浅色」，测试清单又列了深色用例。
   `Theme.kt` 注释明确「产品定位是纸质感」。B5 前需要产品拍板，
   否则可能出现「做了深色但插画失真」的返工。
2. **插画生成需要生图模型**：本机没有图像生成能力，B4 需另行安排素材来源；
   可参考的开源方案见附录，但生成的素材仍需人工筛选后进 `res/`，不联网运行时。
3. **Compose 无专用 AI 美化工具**：GitHub 上主流 AI UI 项目几乎都是
   HTML / React / Next.js 栈，产物不能直接用于 Compose；能复用的是
   「设计规则（纯 Markdown）」与「素材生成」两类，不能指望一键生成 Kotlin UI。
4. **release 包**仍需用户准备 keystore；本任务只产出 debug 包。
5. **原 P3 质量基线**已在 B6 完成：26 张截图带 golden 指纹断言，不再是无断言产出器。

---

## 附录：移动端方向可参考的开源项目

| 项目 | 与移动端的关系 |
|---|---|
| `s1dashu/moe-ui-skill` | 明确同时面向 App 与 Web，含插画/头像/图标分离生成与风格预设，对应 B4 |
| `nextlevelbuilder/ui-ux-pro-max-skill` | 少数明确列出 Flutter / SwiftUI 技术栈的设计 Skill |
| `gabelul/stitch-kit` | 把 Google Stitch 接进编码 Agent，topics 覆盖 SwiftUI / React Native |
| `zanwei/design-dna` | 把参考界面量化成可版本控制的 Design DNA JSON，思路已被本批借鉴为「规范可回归」 |
| `pbakaus/impeccable`、`Nutlope/hallmark` | 确定性 UI 审计 / 反模板化检测，思路对应本批守卫测试；脚本本身只扫 HTML，未直接使用 |
| `patnir/miniapp-asset-generator`、`fjm1995/ios-asset-generator` | App 图标 / 启动屏 / 全套尺寸资产生成，对应 B4 |
| `GLips/Figma-Context-MCP` | 设计稿结构化喂给编码 Agent，框架无关 |

> 说明：以上是检索时的仓库事实，star 数随时间变化不作为选型依据；
> 这些工具均在**开发机**使用，不会、也不允许进入 APK 运行时。
