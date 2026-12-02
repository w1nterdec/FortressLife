# 筑基人生 FortressLife v3.0 Phase B（schema v3 + 极简数据视觉）

> v3.0 Phase A 已完成：极简数据设计系统、Noto Sans SC / IBM Plex Mono 子集字体、
> 今日 / 今日任务 / 记录三个核心界面、五入口底栏（今日 / 记录 / 堡垒 / 知识 / 我的）。
>
> v3.0 Phase B 已完成：存档 schema v3、自建任务（数量 / 时长 / 周频次 / 归档）、
> 最近 7 天历史补记与日历回填、周报与趋势、本地每日提醒、Glance 桌面小组件。
> 红线政策显式调整：允许 `POST_NOTIFICATIONS`（仅本机提醒），**仍然禁止 `INTERNET`**、
> 分析、埋点与广告 SDK。方向与规格见 `../../04_Docs/FortressLife_v3.0_UI改造方向.md` 第九节。
>
> 本工程已由 v1.0 原地升级，目前完成五批（B2~B6 合并为一批收官）：
> - **P0 核心正确性与红线加固**：时间防篡改、存档迁移与备份、基石幂等、检修建议锚点 CI 校验。
> - **P1 构建与发布可信**：release 签名、GitHub Actions CI、红线构建网关、内容结构断言。
> - **P2 界面与无障碍**：UI 时间口径统一、TalkBack 语义 / 44dp 热区 / 动态字体、断链修复、表单状态保存。
> - **B1 移动端 UI 美化地基**：配色分层修复可读性、设计刻度统一、WCAG 确定性守卫。
> - **B2~B6 视觉与质量收官**：全 UI 栅格对齐与按压反馈、6 张矢量插画、深色与 600dp 适配、
>   30 张截图 golden 基线（含 320dp / 200% 字体 / 深色参数化）。
>
> 完整清单见 `../../04_Docs/` 下四份文档：
> `FortressLife_v2.0_P0_变更说明.md`、`FortressLife_v2.0_P1_构建与发布可信.md`、
> `FortressLife_v2.0_P2_界面与无障碍.md`、`FortressLife_移动端UI设计美化任务书.md`、
> `FortressLife_v2.0_B2-B6_视觉与质量收官.md`。
>
> **v4.0（森林 UI）**：以 `server/web/` 为设计基准的整体换皮——森林色板与 17 令牌、
> 六树原生 Canvas 场景、悬浮胶囊底栏、树详情 Sheet / 建议卡 / 石头账本、P0 深浅色与无障碍。
> 六分区以代码枚举 `ZoneId` 为准：睡眠中枢 / 肌力库房 / 营养食堂 / 体表防线 / 精神中枢 / 体态骨架。
> 规格、令牌映射与遗留项见 `../../04_Docs/FortressLife_v4.0_森林UI设计说明.md`；
> v3.0 文档保留为历史记录。

单机离线现实健康养成 App。包名 `com.fortresslife.foundlife`，minSdk 26（Android 8.0），targetSdk 35，Kotlin 2.0 + Jetpack Compose。

> 这不是虚拟打怪游戏。游戏里没有角色属性、没有 buff、没有药水。
> 六个堡垒分区的侵蚀度，全部来自你手动录入的现实行为。

---

## 一、构建

```bash
# 环境：JDK 17+、Android SDK Platform 35、Build-Tools 35.0.0
# 1. 修改 local.properties 指向你本机的 SDK
sdk.dir=/path/to/Android/sdk

# 2. 编译
./gradlew :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

# 3. 跑测试（192 条；含视觉守卫、schema 迁移、自建任务、周报与 32 张截图 golden 断言）
./gradlew :app:testDebugUnitTest

# 4. release 包（需先配签名，见 04_Docs/FortressLife_v2.0_P1_构建与发布可信.md 第四节）
./gradlew :app:assembleRelease
# 未配置签名材料时会明确失败，不会再产出装不上的 unsigned 包
```

Gradle 版本由 `gradle/wrapper/gradle-wrapper.properties` 指定为 8.9。
若你的网络访问 `services.gradle.org` 较慢，可自行下载 `gradle-8.9-bin.zip` 并把 `distributionUrl` 改成 `file:///本地路径`。

---

## 二、工程结构

```
app/src/main/java/com/fortresslife/foundlife/
├── FortressApp.kt              应用入口 + 手写依赖容器
├── MainActivity.kt             唯一 Activity
├── core/time/                  时间源、时间防篡改守卫、游戏时钟
├── data/
│   ├── model/GameModels.kt     全部数据模型 + 阈值常量 + 状态机纯函数
│   ├── content/                内置内容包（tasks/events/levels/achievements/knowledge）
│   ├── SaveStore.kt            原子写 JSON 存档（tmp→fsync→rename + 备份轮转）
│   ├── BackupManager.kt        SAF 导入导出（零存储权限）
│   └── PdfExporter.kt          平台 PdfDocument 自绘 A4（零第三方库）
├── domain/
│   ├── engine/                 侵蚀、红灯、关卡、事件、检修、训练、结算、成就、周报洞察
│   └── economy/EconomyEngine.kt 皮肤购买（刻意不 import 任何侵蚀类型）
├── work/ReminderScheduler.kt   WorkManager 每日 20:00 本地提醒（不联网）
├── widget/FortressWidget.kt    Glance 2×2 / 4×2 只读小组件
└── ui/
    ├── GameViewModel.kt        唯一状态与动作入口
    ├── art/Art.kt              插图占位系统（有同名 drawable 就自动替换）
    ├── components/             通用组件 + 三种强制弹窗
    ├── screens/                页面（v3 新增记录 / 堡垒 / 我的 Hub）
    └── nav/FortressNav.kt      路由与模态仲裁（红灯 > 时间 > 事件）
```

---

## 三、已实现

- 页面：启动、引导、首页、记录、堡垒 Hub、我的 Hub、分区详情、今日任务、日历、检修问卷、检修报告、训练、关卡列表/详情、知识库/故事集/装饰/设置
- 6 个业务引擎：侵蚀（唯一写入口）、红灯状态机、关卡达成率、事件权重随机、检修建议（≤2 条）、训练趋势
- 时间防篡改：`drift = Δwall − Δelapsed`，回拨/前跳冻结进度但不封锁 App，时区变更豁免
- 存档：原子写 + CRC 诊断 + 备份回退 + SAF 导入导出 + 8MB 上限
- PDF：检修报告（含中文折行、分页、免责声明）+ 纸质打卡模板
- 测试：v1.0 的 63 条 JVM/Robolectric 用例 + 21 条截图产出；v2.0 新增 42 条断言型回归
  （时间 10 / 迁移 10 / 经济 5 / 检修 7 / 引擎 10），另扩充内容完整性 +4、红线静态 +4

### v2.0 第一批新增（详见 `04_Docs/FortressLife_v2.0_P0_变更说明.md`）

- **时间可信**：重启+前跳、时区配平、前跳后二次跟随三条绕过路径全部堵死；游戏时钟不再被系统墙钟播种污染；冻结态真正跳过结算与关卡推进
- **数据可信**：`schemaVersion` 2 + `SaveMigration`（v1→v2 自动回填基石账本）、拒绝未来版本存档、三代备份轮转、`save.tmp` 断电恢复、迁移后原子回写
- **红线可验证**：检修建议 12 条规则搬进 `content.json` 并由 CI 强制校验 `manualAnchor` 命中知识库；成就条件与引擎共用 `AchievementConditions`；静态扫描扩到业务层时间入口、钱包写入与文案资源
- **引擎正确性**：统一 `StoneLedger` 幂等发放、历史达成率不再被事后应急模式篡改、医嘱轮次重置、训练容量不再被组数平方、事件确定性种子与逐模板冷却、故事集上限

### v2.0 第二批新增（详见 `04_Docs/FortressLife_v2.0_P1_构建与发布可信.md`）

- **release 可交付**：签名材料只从环境变量 / gitignore 的 `keystore.properties` 读取，
  缺配置时 `assembleRelease` 明确失败，不再产出 unsigned 包；版本外置到 `gradle.properties`
- **CI 落地**：`.github/workflows/android.yml` 自动跑红线网关 + 145 条测试 + Lint + Debug 构建；
  手动触发可打 release（secrets 还原 jks 到 runner 临时目录）
- **网关加固**：`verifyOffline` 扫描面扩到全 `src/`、assets 与构建脚本，做依赖白名单 diff，
  同时挂 `preBuild` 与 `check`
- **发布保护**：`res/raw/keep.xml` 保住动态插图、`proguard-rules.pro` 补齐内容包 keep、
  `resConfigs("zh")` 瘦身、`tools:targetApi` 对齐 35
- **内容结构防线**：新增 `ContentSchemaTest`（9 条，含附录 D 的 `[[MANUAL:` 槽位断言）；
  业务层时间入口收敛到游戏时钟并加静态断言

### v2.0 第三批新增（详见 `04_Docs/FortressLife_v2.0_P2_界面与无障碍.md`）

- **时间口径统一**：`LocalGameToday` CompositionLocal + `MainActivity` provide `ui.today`，
  UI 层 12 处系统时钟清零，且 21 张截图测试签名零改动
- **无障碍**：分区卡/侵蚀条/日历格合并语义与 `stateDescription`、红灯弹窗 `paneTitle`、
  44dp 热区、帮助按钮 48dp、edge-to-edge 安全区
- **动态字体**：固定 `dp` 高度改 `heightIn(min)`、TopBar 去掉 `maxLines=1`、事件弹窗上限放宽
- **断链修复**：备份横幅「导出」可点、分区详情→手册跳转、知识库本地搜索、事件弹窗兜底关闭
- **状态保存**：引导进度 / 检修问卷 11 字段 / 日历月份与选中日 / 体感滑块 / 事件已选项
  全部改 `rememberSaveable`

### v2.0 第四批 · B1 移动端 UI 美化地基（详见 `04_Docs/FortressLife_移动端UI设计美化任务书.md`）

- **配色可读性**：颜色按图形层 / 文字层分离；状态文字对比度由最低 2.41:1 提升到全部 ≥ 4.89:1
- **设计刻度**：新增 `DesignTokens`（4dp 栅格 / 圆角 / 44dp 触控 / 600dp 内容宽 / 动效时长），
  `Theme` 挂载统一 `Shapes`
- **确定性守卫**：`UiDesignGuardTest`（8 条）按 WCAG 公式校验对比度、禁止裸颜色与图形色误用，
  纯 JVM、无需真机或模型，可直接进 CI
- **真实验证**：169 条测试全绿，`assembleDebug` 成功，权限仍仅 `VIBRATE`

### B2~B6 收官（详见 `04_Docs/FortressLife_v2.0_B2-B6_视觉与质量收官.md`）

- **B2/B3**：10 个 UI 文件共 99 处栅格对齐；`FortressCard` 按压反馈；不改任何 Screen 签名
- **B4**：6 张纯文本矢量插画 + 状态图→基图→Canvas 两级回落，全套 < 12 KB
- **B5**：深色色板（暗桌纸卡）、跟随系统、`widthIn(max=600dp)` 平板居中；两套配色均由守卫校验
- **B6**：截图时间源固定；指纹基线（尺寸 + 64位 dHash + 48位颜色签名）取代无断言产出器；
  新增 320dp / 200% 字体 / 深色 5 条参数化用例
- 生成基线：`./gradlew :app:testDebugUnitTest -PupdateGolden=true`（有意改 UI 后才跑）

### v3.0 Phase B：功能深度（详见 `04_Docs/FortressLife_v3.0_UI改造方向.md` 第九节）

- **自建任务（schema v3）**：`TaskDef` 支持布尔 / 数量 / 时长、每天 / 每周 N 次 / 指定星期、
  归档；用户任务存 `GameSave.customTasks`，不写内置内容包，也不参与检修建议。
  固定 `-1` 侵蚀 / `+1` 基石，每天前 3 项生效，红灯期增量为 0。
- **历史补记**：`toggleTask(date, id, done)`；日历日详情可补最近 7 天，二次确认，
  补记只补记录，不重跑结算 / 事件 / 关卡；周报区分当天记录与补记。
- **周报与趋势**：`InsightEngine` 只读既有数据，输出记录天数、记录日平均完成率、
  训练次数、侵蚀变化与一个关注点；周一到周日柱条与 12 / 52 周热力图全部 Canvas 自绘。
- **本地提醒与小组件**：`POST_NOTIFICATIONS` + WorkManager 每日提醒（达标日不提醒）；
  Glance 小组件展示今日进度与前 3 项基础任务，点击打开 App；不做跨进程写入。
- **迁移**：`SaveMigration` 增加 v2→v3；老档自动补齐字段并写迁移审计，可回滚到备份。
- **知识库补丁**：搜索跨全部分栏（含 26 条内置手册），结果按分栏分组；新增「手册」分栏
  按六个分区浏览；界面不再显示 `manual.sleep…` 这类 CI 锚点，改为人类可读的出处。

---

## 四、红线与工程化保障

| 红线 | 保障方式 |
|---|---|
| 无网络 | Manifest 不声明 `INTERNET`；v2.0 P1 的 `verifyOffline` 扫 `src/`（含 test/debug）、assets、构建脚本与版本目录，并做依赖白名单 diff，同时挂 `preBuild` 与 `check`；`RedLineStaticTest` 再扫一遍。v3.0 Phase B 允许 `POST_NOTIFICATIONS`（仅本机提醒），`work/` 与 `widget/` 另有独立断网扫描 |
| 基石不降侵蚀 | `EconomyEngine` 不 import 任何 `Erosion*`；红灯期 `TASK_*` 增量恒为 0（引擎内硬编码） |
| 打卡不解除红灯 | `RedLightMachine.tryClear` 只读「已就医 + 72h」，不读任何打卡数据 |
| 无完美主义成就 | `ContentIntegrityTest` 断言不存在 STREAK/PERFECT/ZERO_EROSION 条件 |
| 不编造手册说法 | v2.0：12 条建议规则全部来自 `content.json`，`ContentIntegrityTest` 逐条断言 `anchor` 命中知识库；`RedLineStaticTest` 断言 `ReviewEngine` 不得硬编码文案/锚点；违禁词扫描扩到 `res/values` |
| 无完美主义成就（v2.0 加固） | `AchievementConditions` 是引擎与内容包的共同真相，CI 断言两者集合完全一致并同时扫禁词，堵住「改 evaluate() 而 JSON 不变」的漏洞 |
| 基石不降侵蚀（v2.0 加固） | `StoneLedger` 是唯一发放入口；`RedLineStaticTest` 断言 `domain/engine` 不得出现 `wallet.copy(` |

---

## 五、还没做的（交付时请知悉）

1. **没有一张二进制插图**。全部由 Canvas 画几何占位。按 `res_readme.md` 命名放图即自动替换。
2. **没有音效**。`res/raw` 为空，也没有音频播放代码。
3. **没在真机跑过**。沙箱无 Android 设备，仅完成编译 + JVM/Robolectric 测试。
   PDF 的中文字体渲染、SAF 文件选择器、edge-to-edge 安全区必须真机确认。
4. 关卡结算、事件触发这类需要真实时间流逝的路径，建议按 `test_checklist.md` 第 0.3/0.4 节构造存档验证。
5. **已真实编译打包并全量测试通过**（2026-11-13）：便携 JDK 17 + Android SDK 35 +
   Gradle 8.13，`BUILD SUCCESSFUL`，**192 条测试 0 失败**，产物
   `01_APK/FortressLife_v3.0.0-PhaseB-debug.apk`（debug 签名）。
   `aapt dump permissions`：`VIBRATE`、`POST_NOTIFICATIONS`（运行时、仅本地提醒），
   以及 WorkManager 运行所需的普通权限 `WAKE_LOCK` / `RECEIVE_BOOT_COMPLETED` / `FOREGROUND_SERVICE`；
   无 `INTERNET`，`ACCESS_NETWORK_STATE` 已用 `tools:node="remove"` 显式移除。
   一键复现用 `bash build-apk.sh`。
   **仍未做**：release 包（需签名材料）、真机 TalkBack / 200% 字体 / PDF 中文 / SAF 验证。
   `01_APK/app-debug.apk` 保留为 v1.0 基线，请勿用它验收 v3.0。
6. **下一批待办**：旧 9 个页面迁移到极简数据设计系统与深色、季度评估空壳、
   ViewModel 读-改-写串行化、小组件一键完成（需单一写入队列）、
   真机通知权限 / 国产 ROM 后台限制验证、`packaging` 排除 LICENSE 的合规确认。
7. **TalkBack 与 200% 字体需真机实测**：静态断言只能防止修复被回退，不能替代真机观察。
8. **小组件与提醒的系统差异**：桌面启动器对 Glance 的圆角 / 尺寸支持不一致；
   部分 ROM 默认限制后台任务，提醒可能延迟，需在真机上逐项确认。

---

## 六、许可

代码为项目自带产出。图片素材需你自行获取并确认授权（建议 CC0）。
文本内容基于《男性长期保养手册·20岁版》，不构成医疗建议。
