# FortressLife v3.0 UI 改造方向（Phase A 样板 + Phase B 功能深度）

> 版本：v3.0.0-PhaseA  
> 范围：设计系统 + 今日 / 今日任务 / 记录三个核心界面 + 五入口底栏 + 字体/图标/插画  
> 不含：数据模型变更、自定义任务、历史补卡、通知/小组件、联网模块  
> 截图基线：`app/screenshots-v3/`（Phase A 30 张 + Phase B `05c_tasks_custom`，含 320dp / 200% 字体 / 深色）

---

## 一、为什么改

v2.0 的三个瓶颈在截图里可以直接看到：

1. **记录路径太长**：首页 → 今日任务 → 逐项勾选 → 底部「提交今日打卡」，至少 3 次跳转。
2. **信息架构主次颠倒**：底栏是「堡垒 / 日历 / 知识 / 故事 / 装饰」，故事与装饰占一级入口，
   真正的核心「今日任务」只是首页的一张卡片。
3. **视觉是 Material 模板**：暖纸底 + 系统字体 + 默认 Checkbox/ProgressBar + 每项任务一张卡片 +
   🔹🔸 分组 + 大量解释性文字，信息密度低、装饰噪声高。

v3.0 的方向：**健康管家 + 游戏化**，视觉用 **极简数据**，长期系统收束为 **堡垒年鉴**。

---

## 二、设计原则

1. **数据承担游戏感**：完成环 = 今日防守，六根分区条 = 堡垒血量，14 格关卡节奏 = 主线，
   热力图 = 战役记录，基石 = 顶栏数字。不用徽章墙和弹跳动画制造热闹。
2. **中性底 + 细节强调色**：黑/白/灰承担 95% 面积；蓝色只出现在选中态、完成圈、热力高等级、
   链接与焦点环；绿/黄/红只做状态语义，不做品牌色。
3. **发丝线代替卡片**：首页与任务页用 1dp 分隔线 + 留白 + 52dp 行高组织；
   `FortressCard` 只留在弹窗、详情与设置分组。
4. **主界面降噪**：主界面只留短标签、数值、动作；解释移入引导、帮助、关于、任务详情 BottomSheet。
5. **无完美主义**：不出现连续天数、全勤、零侵蚀；热力图只写「有记录 / 无记录」。
6. **不依赖颜色单通道**：状态同时给符号（● ▲ ■）与文字（绿灯 / 黄灯 / 红灯），
   所有数据组件都有 TalkBack `contentDescription`。

---

## 三、视觉系统

### 3.1 色板（`ui/theme/Color.kt`、`DarkColor.kt`、`DataColors.kt`）

| Token | 浅色 | 深色 | 用途 |
|---|---|---|---|
| Canvas / Paper | `#FAFAFA` | `#0A0A0A` | 页面底 |
| Surface | `#FFFFFF` | `#141414` | 浮层、弹窗 |
| Sunken | `#F4F4F5` | `#1F1F1F` | 空热力格、进度轨道 |
| Ink | `#09090B` | `#FAFAFA` | 主文字 |
| InkSoft | `#52525B` | `#A1A1AA` | 次要文字 |
| Line | `#E4E4E7` | `#27272A` | 发丝分隔线 |
| LineStrong | `#71717A` | `#71717A` | 可交互边界（≥3:1） |
| Accent | `#2563EB` | `#60A5FA` | 选中、完成、链接 |
| AccentSoft | `#DBEAFE` | `#1E3A8A` | 选中底 |
| Green / Yellow / Red | `#16A34A` / `#CA8A04` / `#DC2626` | `#4ADE80` / `#FACC15` / `#F87171` | 状态图形 |
| GreenInk / YellowInk / RedInk | `#166534` / `#5C3A0A` / `#8B1A1A` | `#86EFAC` / `#FDE047` / `#FCA5A5` | 状态文字 |
| Heat0..4 | `#F4F4F5` → `#2563EB` | `#1F1F1F` → `#60A5FA` | 热力图 0~4 级 |

规则：

- 十六进制只允许出现在 `Color.kt`、`DarkColor.kt`、`Art.kt`（插画）三处。
- 新界面通过 `LocalFortressColors.current` 取主题感知色；旧页面仍读 `FortressPalette`。
- 改色后先跑 `UiDesignGuardTest`（WCAG 确定性校验），再更新 golden。

### 3.2 字体（`ui/theme/Type.kt`）

| 角色 | 字体 | 字级 |
|---|---|---|
| 数据/数字 | Fortress Data Mono（IBM Plex Mono 子集） | MetricL 28/34 Bold、MetricM 22/26 Bold、MetricS 16/20 SemiBold，开启 `tnum` |
| 标题 | Noto Sans SC 子集 | TitleL 22/28、TitleM 18/24、TitleS 16/22 SemiBold |
| 正文 | Noto Sans SC 子集 | BodyL 15/23、BodyM 14/21 |
| 标签 | Noto Sans SC 子集 | LabelS 12/16 Medium、Micro 11/15、NavLabel 11/14 |

- 字体文件：`app/src/main/res/font/`，共 6 个（3 中文 + 3 等宽），合计约 1.4 MB。
- 子集字符集：`assets/content/content.json` + `res/**/*.xml` + `app/src/main/java/**/*.kt`
  中出现过的字符，加 ASCII、常用标点与全角符号，共约 1960 字符（其中汉字 1331）。
- 子集外字符由系统 CJK 字体逐字回退，不会出现豆腐块。
- IBM Plex Mono 子集的内部家族名改为 **Fortress Data Mono**，以符合 OFL 的保留名 "Plex" 限制。
- 许可证与上游：见 `04_Docs/THIRD_PARTY_LICENSES.md` 与 `04_Docs/licenses/`。

复现子集：

```bash
# 1) 生成字符集（工程根目录）
python - <<'PY'
import json, io, pathlib
chars = set()
def walk(o):
    if isinstance(o, str): chars.update(o)
    elif isinstance(o, dict):
        for v in o.values(): walk(v)
    elif isinstance(o, list):
        for v in o: walk(v)
walk(json.load(io.open('app/src/main/assets/content/content.json', encoding='utf-8')))
for p in pathlib.Path('app/src/main/res').rglob('*.xml'):
    chars.update(p.read_text(encoding='utf-8', errors='ignore'))
for p in pathlib.Path('app/src/main/java').rglob('*.kt'):
    chars.update(p.read_text(encoding='utf-8', errors='ignore'))
chars.update(chr(c) for c in range(0x20, 0x7f))
pathlib.Path('app/build/font-chars.txt').write_text(''.join(sorted(chars)), encoding='utf-8')
PY

# 2) 子集化（Noto 用系统安装的 Noto Sans SC；Plex 从 IBM/plex 下载）
python -m fontTools.subset "/c/Windows/Fonts/Noto Sans SC (TrueType).otf" \
  --text-file=app/build/font-chars.txt --layout-features='*' --name-IDs='*' \
  --output-file=app/src/main/res/font/noto_sans_sc_regular.otf
# Medium / Bold 同理替换源文件与输出名
```

> 改内容后若新增了生僻字，重新跑一遍子集；否则该字会回退到系统字体。

### 3.3 图标

- Phase A 先把底栏 5 个图标从 Material Filled 换成 **Outlined**（Today / BarChart / Shield / MenuBook / Person），
  视觉重量与发丝线更接近。
- 下一步（Phase D）再换 Lucide（ISC）或 Phosphor（MIT）的 20 个核心图标，转 `ImageVector`，
  许可证记录到 `THIRD_PARTY_LICENSES.md`。
- 任务行不再放问号按钮；帮助入口统一放在页面顶栏（保留 48dp 触控目标）。

### 3.4 尺寸与栅格（`ui/theme/DesignTokens.kt`）

| Token | 值 | 用途 |
|---|---|---|
| Space.Xs ~ Xxxl | 4 / 8 / 12 / 16 / 24 / 32 / 48 dp | 间距 |
| Radius.Xs / Sm / Md / Lg | 4 / 8 / 12 / 16 dp | 圆角 |
| Touch.Min / Comfortable | 44 / 48 dp | 触控目标 |
| Layout.Hairline | 1 dp | 分隔线 |
| Layout.RowMin | 52 dp | 任务行最小高度 |
| Layout.BottomBarHeight | 64 dp | 底栏 |
| RingSize / RingStroke | 148 / 10 dp（紧凑 112 / 8） | 完成环 |
| HeatCell / HeatGap | 11 / 3 dp（记录页 12 / 3） | 热力格 |
| ZoneBarHeight / Width | 56 / 10 dp | 分区脉条 |

---

## 四、数据组件（`ui/components/data/`）

| 组件 | 职责 | 替换掉的旧组件 |
|---|---|---|
| `CompletionRing` | 分段完成环、80% 径向刻度、中心计数；200% 字体时只留数字 | `LinearProgressIndicator` |
| `ZonePulseStrip` | 6 根竖条、数值、状态符号、80% 红线 | 2 列分区卡 + `ErosionBar` |
| `LevelTrack` | 14 格关卡节奏、当前格高亮 | 主线卡进度条 |
| `Heatmap` | 12 / 52 周热力格，12 周整体居中，52 周横向滚动 | 无 |
| `CheckCircle` | 24dp 视觉圆 / 48dp 触控，完成实心 + 对勾 | Material `Checkbox` |
| `TaskCheckRow` | 52dp 紧凑行：标题、分区、侵蚀 `-3`、基石、完成圈 | 卡片 + Checkbox + 问号 |
| `DataSectionLabel` | 12sp 分组标签 + 发丝线 + 右侧动作 | 🔹🔸 `GroupBanner` |
| `ScoreScale` | 1~5 五格离散选择，44dp 触控 | `Slider` |
| `DataTopBar` | 标题、副标题、返回、右侧动作；无 elevation | 表单式顶栏 |
| `FeedbackBar` | 底部浮条：`已记录 · 侵蚀 −3 · ◆+3` + `取消记录` | 默认 Snackbar |

### 4.1 反馈语义

`TaskEngine.toggle(done = false)` **只取消记录**，不回退侵蚀、不回收基石。
因此反馈文案必须是「取消记录」，不能写「撤销」；任务详情里也明确说明这一点。

### 4.2 热力图规格

- 列 = 周（周一~周日），行 = 周一~周日；首页 12 周，记录页 12 / 52 周可切。
- 强度 = 当日基础任务完成率：0 无记录、1 <40%、2 40~59%、3 60~79%、4 ≥80%。
- 无记录格用 `Heat0` + 1dp 边框；未来日期更淡；不用红色表达失败。
- 12 周时「星期标签 + 网格」整体居中；52 周时标签固定、网格横向滚动。
- 点击某格显示日期与完成数（Phase B 接历史补卡）；TalkBack 读「M 月 D 日，完成 X / Y」。
- 文案只写「14 天有记录」「本周 5 / 7 天有记录」，不写连续天数。

---

## 五、信息架构

### 5.1 底栏（5 个一级入口）

| 入口 | route | 内容 |
|---|---|---|
| 今日 | `home` | 完成环 + 关卡节奏 + 内联基础打卡 + 六分区 + 12 周热力图 + 应急开关 + 页脚 |
| 记录 | `records` | 12 / 52 周热力图、六分区侵蚀与近 4 周任务影响、月度检修入口 |
| 堡垒 | `fortress` | 主线关卡、分区、成就、基石、皮肤、故事、训练 |
| 知识 | `knowledge` | 内置手册（后续接外部资料库） |
| 我的 | `me` | 设置与备份、日历日志、月度 / 季度检修、关于与免责声明 |

旧 route（`calendar` / `levels` / `level` / `review` / `report` / `training` / `settings` / `stories` / `skins`）全部保留，
只是不再占底栏；`stories` / `skins` 改为 push 页，返回用 `popBackStack`。

### 5.2 今日（HomeScreen）

- 顶栏：`今日`、日期、`◆ 基石`、溢出菜单（导出备份 / 主线关卡 / 设置）。
- Hero：完成环 + `第 N 关 · 第 D / 14 天` + 14 格关卡节奏 + `本周 X / 7 天有记录` + `任务 ›`。
- 达标（≥80%）后出现「结束今天」，调用 `submitDay`；未达标只显示「还差 N 项」。
- 基础防守直接内联勾选，单击即时落库；`全部记录` 二次确认后补记剩余项。
- 六分区脉条、12 周热力图、应急堡垒开关、页脚（本地保存 · 导出备份 · 免责声明）。

### 5.3 今日任务（TodayTasksScreen）

- 头部：64dp 完成环（只画环，不写字）、`基础防守`、`4 / 6 · 达标线 80%`、`结束今天` / `还差 N 项`。
- 基础防守 + 进阶演练两个分组；应急模式隐藏进阶。
- 今日体感默认折叠，展开后 1~5 刻度即时保存，不参与达标。
- 点任务行打开 BottomSheet：提示、分区/侵蚀/基石/类型、手册锚点、完成/取消。
- 顶部保留一个 48dp 帮助入口，跳到该任务的手册锚点。

### 5.4 记录（RecordsScreen）

- 摘要：本周有记录天数、记录日平均完成率、当前最高侵蚀分区。
- 热力图 12 / 52 周切换，图例 + 有记录天数。
- 六分区：侵蚀值、状态符号、近 4 周任务影响（由 `TaskItemRecord.erosionDelta` 汇总，不编造历史）。
- 检修入口。

### 5.5 堡垒 / 我的

两个 Hub 只做导航与摘要，不新增业务逻辑：

- 堡垒：`第 N 关` + 基石 + 主线 / 收集 / 档案。
- 我的：数据（设置与备份、日历日志）、报告（月度检修、季度评估）、关于（版本 / 存储 / 网络）。

---

## 六、堡垒年鉴（长期结构）

```text
日：今日记录（六分区 + 基础/进阶 + 体感）
  ↓
周：周报（完成率、侵蚀变化、一个关注点；不做连续天数）
  ↓
月：月度检修（问卷 → ≤2 条锚定手册的建议 → PDF）
  ↓
季：季度评估（维稳时代；趋势与计划调整）
  ↓
年：年鉴（52 周热力图、章节、印章、故事、训练与检修记录）
```

关卡 = 6 个分区章节，每关 14 天、80% 通关、7 天宽限；事件 = 年鉴里的「插曲」；
成就 / 基石 / 皮肤 / 故事 = 「年鉴印章 + 收集」层；训练 / 检修 = 「体检与训练档案」。

---

## 七、Phase A 交付与验收

### 7.1 已交付

- 全局切到极简数据色板；新界面走 `LocalFortressColors`，旧界面保留 `FortressPalette`。
- Noto Sans SC + IBM Plex Mono 子集字体，许可证入库。
- 数据组件库 `ui/components/data/`。
- 重写 Home、TodayTasks；新增 Records、FortressHub、MeHub。
- 底栏改为「今日 / 记录 / 堡垒 / 知识 / 我的」，图标改 Outlined。
- 事件弹窗：插图带固定 132dp 高度，修复「插图吃掉正文」；占位虚线框改为按分区绘制的几何线稿。
- 30 张截图基线（含 320dp / 200% 字体 / 深色 / 弹窗 / FeedbackBar）。

### 7.2 验收命令

```bash
bash build-apk.sh :app:testDebugUnitTest :app:verifyOffline :app:lintDebug
bash build-apk.sh                      # 产出 01_APK/FortressLife_v3.0.0-PhaseA-debug.apk
```

- 169 条测试全绿；APK 权限仍只有 `VIBRATE`；APK 体积增量主要来自字体（约 1.4 MB）。
- golden 只在有意改 UI 时用 `-PupdateGolden=true` 更新，更新后必须逐张看 PNG。

### 7.3 已知限制

- 没有安装模拟器/系统镜像，真机项（字体渲染、TalkBack、PDF、SAF、edge-to-edge）仍需真机复核。
- 深色模式目前只覆盖新界面；旧页面仍用固定浅色 `FortressPalette`，Phase D 再逐屏迁移。
- 事件弹窗仍是阻断式；「事件改为年鉴条目 + 可回看」在 Phase D。
- 字体子集之外的新字会回退系统字体；新增大量文案后需重跑子集。

---

## 八、后续路线

### Phase B：功能深度（已完成，见第九节）

- `GameSave` schema v3：自定义任务、频次、数量/时长型、归档。
- 历史补卡：`toggleTask(date, id, done)`、日历日详情、补记标记与二次确认。
- 趋势与周报：复用 `dailyRecords` / `zones` / `training` / `reports`，不引图表库。
- 本地提醒 + Glance 小组件：需要显式调整红线政策（允许 `POST_NOTIFICATIONS`，仍禁 `INTERNET`）。

### Phase C：联网知识模块（预案）

- 只做「健康内容数据库 + 检索/延伸阅读」，不做社交、不上传个人健康数据。
- 核心层仍禁网；只有 `data/remote` 允许 HTTPS 与白名单域名。
- 个性化建议仍必须锚定内置手册；外部资料不参与侵蚀 / 关卡 / 建议引擎。

### Phase D：全量铺开

- 12 个页面逐屏迁移到新设计系统；深色 / 320dp / 600dp / 200% / TalkBack 全量验收。
- 故事 / 皮肤 / 成就收进「堡垒」；事件改为年鉴条目 + 可回看。
- release 签名、CI、上架元数据。
---

## 九、Phase B 交付与验收（2026-11-13）

### 9.1 交付内容

**4.1 自建任务 / 频次 / 数量型（schema v3）**

- `TaskDef` 扩展 `kind`（BOOLEAN / COUNT / DURATION）、`target`、`unit`、
  `schedule`（DAILY / WEEKLY_N / WEEKDAYS）、`source`（BUILTIN / USER）、`archived`。
- 用户任务存 `GameSave.customTasks`，不写 `content.json`；内置任务仍强制 `manualAnchor`，
  用户任务不参与检修建议（个人安排不是手册声明）。
- `DailyTaskRecord.items` 增加 `actual` / `done` / `backfilled`；`DailyTaskRecord` 增加
  `customDone` / `backfilledCount`。
- `SaveMigration` 增加 v2→v3：老档补齐默认字段，审计记录 `v2→v3`；v1 老档会连走两步。
- `TaskEngine`：数量型分步记录（`setProgress`）、完成项单调不回退、周目标达成后只记事实、
  `TaskTier.CUSTOM` 独立于 `baselineRequired`；自建任务固定 `-1` 侵蚀 / `+1` 基石，
  每天前 3 项生效（`CUSTOM_TASK_EFFECT_CAP_PER_DAY`），红灯期 `TASK_CUSTOM` 增量为 0。
- UI：任务页「自建」区、新建任务 BottomSheet、数量 `− / 值 / +`（时长每步 5 分钟）、
  周频次标签、归档与恢复；任务详情区分内置 / 自建。

**4.2 历史补记**

- `GameViewModel.toggleTask(date, id, done)`；日历日详情显示当天任务并可补记。
- 只允许最近 7 天（`BACKFILL_MAX_DAYS`）且不能是未来；补记前二次确认，文案明确
  「不会重跑当日结算、事件或关卡」。
- 补记项带 `backfilled` 标记；日历格显示 `◌`，月视图语义与周报区分当天记录 / 事后补记。

**4.3 趋势 / 周报**

- 新增纯函数 `InsightEngine`：本周记录天数、记录日平均完成率（无记录时为 `null`，显示 `—`）、
  当天 / 补记项数、训练次数、任务与事件实际侵蚀变化、唯一关注点、周一到周日柱条。
- `RecordsScreen`：顶部三项指标、「本周」柱条（未来日子只留空槽）、任务 / 训练 / 自建小计、
  `WeeklyBars` 与 12 / 52 周热力图（Canvas 自绘，无图表库）。
- 不生成连续天数、全勤、完美一周；空白日不插值。

**4.4 本地提醒 + 小组件**

- `POST_NOTIFICATIONS`（运行时、仅本地）+ WorkManager 每日 20:00 提醒；
  达标日不提醒，关闭开关后取消后台任务；不用精确闹钟权限，不联网。
- Glance 小组件 2×2 / 4×2：今日 `done / required`、分段进度、前三项基础任务，点击打开今日页。
- 小组件第一步只读展示 + 打开 App，不做跨进程写入；一键完成留到有单一写入队列之后。

**知识库补丁（Phase B 交付前）**

- 搜索从「只搜当前分栏」改为跨全部分栏：四个分栏 + 26 条内置手册都能被搜到，
  结果按分栏分组并显示条数。
- 新增第五个分栏「手册」：26 条分区操作条目按六个分区浏览；任务 / 分区页的问号
  直接切到该分栏并展开对应条目，删除原来的「返回知识库四个分栏」临时分支。
- 界面不再显示 `manual.sleep.duration.seven_half` 这类 CI 锚点，改为
  「出处：内置手册 · 睡眠中枢」；锚点仍保留在 `content.json` 供检修建议与静态测试校验。
- 五个分栏改为等宽一行（`ScrollableTabRow` 的 90dp 最小宽度会把第五栏挤出屏幕）。

**红线政策显式调整**

- 允许：`android.permission.POST_NOTIFICATIONS`（仅本机提醒）。
- 仍然禁止：`INTERNET`、`ACCESS_NETWORK_STATE`、`ACCESS_WIFI_STATE`、存储 / 相机 /
  精确闹钟 / 通讯录 / 定位 / 麦克风权限；分析、埋点、广告 SDK；任何 URL 字面量。
- `RedLineStaticTest` 新增 `本地提醒与小组件仍然不含联网能力`，扫描 `work/` 与 `widget/`；
  允许的运行时权限断言改为「`POST_NOTIFICATIONS` + `VIBRATE`，其余仍禁」。
- `ReminderScheduler` 是唯一在基础设施层读系统墙钟的文件（WorkManager 冷启动时没有可信游戏时钟），
  已在静态测试中单独登记；业务判定仍只走 `GameClock`。

### 9.2 验收

```bash
bash build-apk.sh :app:testDebugUnitTest :app:verifyOffline :app:lintDebug
bash build-apk.sh   # 01_APK/FortressLife_v3.0.0-PhaseB-debug.apk
```

- 192 条测试全绿（Phase A 169 + 新增 23 条：自建任务 12、周报 7、迁移 / 合并权限移除等）。
- 32 张截图（Phase A 30 + 自建任务区 `05c_tasks_custom` + 知识库全局搜索 `13b_knowledge_search`），
  golden 全部重生成并人工查看。
- `verifyOffline` 与 `lintDebug` 通过；依赖白名单未放宽（WorkManager / Glance 属 `androidx.` 前缀）。
- APK 权限：`VIBRATE`、`POST_NOTIFICATIONS`（运行时、仅本地提醒），以及 WorkManager
  运行所需的普通权限 `WAKE_LOCK` / `RECEIVE_BOOT_COMPLETED` / `FOREGROUND_SERVICE`；
  无 `INTERNET`。WorkManager 会合并 `ACCESS_NETWORK_STATE`，已在 Manifest 用
  `tools:node="remove"` 显式移除，`verifyOffline` 与 `RedLineStaticTest` 均有反向断言。

### 9.3 已知限制

- 小组件不提供一键完成：跨进程写存档尚无单一写入队列，先只读展示 + 打开 App。
- 提醒默认关闭，需要用户在设置里打开并授予通知权限；国产 ROM 的后台限制仍需真机验证。
- 周报的侵蚀变化只汇总任务与事件里逐条留痕的 `erosionDelta`；每日结算惩罚没有逐条历史，
  因此不做「侵蚀曲线」的假历史。
- 日历补记只覆盖最近 7 天；更早的历史仍以存档原样保留，不提供批量补录。
