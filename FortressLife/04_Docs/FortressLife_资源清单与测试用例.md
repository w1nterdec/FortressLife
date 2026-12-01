# 筑基人生 FortressLife — 资源清单 & 测试用例清单

> 配套工程：`/workspace/fortresslife`（Gradle 8.9 / AGP 8.7.2 / Kotlin 2.0.21 / compileSdk 35）
> 本文档对应交付要求的第 4、5 项。第 1–3 项已直接落成工程文件，见文末"已生成文件索引"。

---

## 一、资源总览与体积预算

| 类别 | 数量 | 存放位置 | 格式 | 体积预算 |
|---|---|---|---|---|
| 堡垒全景（昼/夜） | 2 | `res/drawable-nodpi/` | WebP q80 | 1.6 MB |
| 分区插画（6 区 × 昼/夜） | 12 | `res/drawable-nodpi/` | WebP q80，含透明 | 4.8 MB |
| 破损蒙版（黄/红两级） | 2 | `res/drawable-nodpi/` | WebP 带 Alpha | 0.4 MB |
| 分区详情横幅 | 6 | `res/drawable-nodpi/` | WebP q80 | 1.8 MB |
| 关卡叙事插图 | 6 | `res/drawable-nodpi/` | WebP q80 | 2.4 MB |
| 事件插图 | 24 | `res/drawable-nodpi/` | WebP q80，16:9 | 6.0 MB |
| 皮肤底图 | 5 | `res/drawable-nodpi/` | WebP q80 | 4.0 MB |
| 图标（矢量） | 17 | `res/drawable/` | VectorDrawable XML | 60 KB |
| 启动图标 | 3 | `res/mipmap-anydpi-v26/` + `res/drawable/` | Adaptive Icon | 12 KB |
| 音效 | 6 | `res/raw/` | OGG Vorbis 96kbps | 0.4 MB |
| 中文字体子集 | 1 | `res/font/` | TTF（GB2312 3500 字） | 1.6 MB |
| 内容文本（JSON） | 8 | `assets/content/` | UTF-8 JSON | 0.9 MB |
| 许可文件 | 1 | `assets/licenses/` | TXT | 4 KB |
| **合计** | 93 | — | — | **≈ 24 MB**（APK 目标 ≤ 28 MB） |

> 全部资源随 APK 打包，运行期不下载、不缓存网络图片、不生成缩略图文件（相册图只记 Uri）。

---

## 二、图片资源清单（需手绘/外包）

### 2.1 堡垒全景

| 文件名 | 尺寸(px) | 说明 |
|---|---|---|
| `fortress_map_day.webp` | 1080 × 1440 | 3:4 竖版全景，六分区按 2×3 布局，每区预留 320×320 的"贴图锚点" |
| `fortress_map_night.webp` | 1080 × 1440 | 同上，冷色调；深色模式使用 |

绘制规范：
- 六个分区位置固定（睡眠左上、肌力右上、营养左中、体表右中、精神左下、骨架右下），便于 Compose 用**百分比坐标**打热区，不随屏幕尺寸错位。
- 分区本身画"完整状态"，黄/红不另画三套，改用 `overlay_crack_*.webp` + Compose 着色叠加（省 24 张图，且状态切换有过渡动画）。
- 留白处不要画文字，所有文案由 Compose 绘制（可随字体缩放）。

### 2.2 分区与副本插图

| 文件名 | 尺寸 | 用途 |
|---|---|---|
| `zone_sleep_day/night.webp` | 360×360 | 睡眠中枢贴图 |
| `zone_strength_day/night.webp` | 360×360 | 肌力库房 |
| `zone_nutrition_day/night.webp` | 360×360 | 营养食堂 |
| `zone_surface_day/night.webp` | 360×360 | 体表防线 |
| `zone_mind_day/night.webp` | 360×360 | 精神中枢 |
| `zone_posture_day/night.webp` | 360×360 | 体态骨架 |
| `overlay_crack_light.webp` | 720×960 | 黄灯裂纹蒙版，透明度 35% |
| `overlay_crack_heavy.webp` | 720×960 | 红灯裂纹蒙版，透明度 55% |
| `banner_zone_sleep.webp` … `banner_zone_posture.webp` | 1080×608 | 分区详情页头图（6 张） |
| `level_1.webp` … `level_6.webp` | 1080×608 | 通关叙事演出（6 张） |
| `event_exam_night.webp` 等 | 1080×608 | 事件插图（24 张，命名 = `event_<templateId>.webp`） |
| `skin_default_map.webp` … `skin_4_map.webp` | 1080×1440 | 皮肤底图（5 张，只换全景，不换分区插画） |

### 2.3 矢量图标（可直接用 Material Symbols 改，不必手绘）

`res/drawable/` 下 17 个 XML：

```
ic_nav_home.ic_nav_calendar.ic_nav_book.ic_nav_story.ic_nav_skin   // 底部导航 5 个
ic_backup        ic_stone         ic_shield       ic_question
ic_alert         ic_chevron       ic_check        ic_lock
ic_pdf           ic_import        ic_export       ic_trash
```

规范：24×24 viewport，`?attr/colorControlNormal` 之外的填充色改为 `#FF2B2B2B`，由 Compose `Icon(tint=)` 着色，**不要**在 XML 里写死状态色。

### 2.4 启动图标（已生成，可替换）

| 文件 | 说明 |
|---|---|
| `res/mipmap-anydpi-v26/ic_launcher.xml` | Adaptive Icon（minSdk 26，无需低密度位图） |
| `res/drawable/ic_launcher_foreground.xml` | 堡垒轮廓前景（108×108 viewport，安全区 66dp） |
| `res/values/colors.xml` → `ic_launcher_background` | `#2F4F3F` 墨绿底 |

---

## 三、音频资源清单

`res/raw/`，OGG Vorbis，单声道 44.1kHz，单个 ≤ 60 KB：

| 文件 | 时长 | 触发点 |
|---|---|---|
| `sfx_task_check.ogg` | 0.3s | 勾选任务 |
| `sfx_stone.ogg` | 0.4s | 基石入账 |
| `sfx_level_pass.ogg` | 1.5s | 关卡通关 |
| `sfx_red_alert.ogg` | 1.0s | 红灯弹窗出现（低频，不刺耳） |
| `sfx_emergency.ogg` | 0.6s | 应急模式开关 |
| `sfx_page.ogg` | 0.2s | 翻页/切换 Tab |

> 不做背景音乐（长时间挂机易扰），设置页提供总开关 `soundEnabled`。

---

## 四、字体资源

| 文件 | 说明 |
|---|---|
| `res/font/noto_sans_sc_subset.ttf` | Noto Sans SC 子集，GB2312 3500 常用字 + 标点，约 1.6 MB，OFL 许可 |
| `assets/licenses/OFL.txt` | 字体许可原文，随包分发（合规要求） |

必须在 `Theme`/Compose `Typography` 里显式指定，**禁止依赖系统字体**——部分 ROM 缺字会把中文渲染成方框，PDF 里尤其明显。

---

## 五、文本资源清单

### 5.1 `res/values/`（短文案，参与编译期检查）

| 文件 | 内容 | 条目数（估） |
|---|---|---|
| `strings.xml` | 应用名、导航、按钮、弹窗标题/按钮、Toast、错误提示 | ~120 |
| `strings_tasks.xml` | 基础防守 5 项 + 进阶演练 8 项的标题与一句话标准 | ~30 |
| `strings_zones.xml` | 6 分区名称、三态标签、状态说明 | ~30 |
| `strings_levels.xml` | 6 关卡名称、通关条件说明 | ~20 |
| `strings_red_alert.xml` | 红灯弹窗骨架文案（正文引用手册槽位） | ~12 |
| `strings_onboarding.xml` | 引导 4 页文案 + 风险提示 | ~15 |
| `strings_settings.xml` | 设置项、备份/导入/清除确认 | ~40 |

### 5.2 `assets/content/`（长文本，随包只读，不参与编译但参与单测校验）

| 文件 | 内容 | 规模 |
|---|---|---|
| `tasks.json` | 任务定义：id / tier / zone / 标题 key / 标准 / 手册锚点 / 侵蚀增量 | 13 条 |
| `events.json` | 事件模板：id / tags / guard / body / 2–3 选项 / 每选项 hint + delta | 24 条 |
| `levels.json` | 6 关卡叙事 + 解锁分区 + 通关条件 | 6 条 |
| `achievements.json` | 12 成就：条件表达式 / 叙事 | 12 条 |
| `skins.json` | 5 皮肤：id / 价格 / 预览图 / 解锁顺序 | 5 条 |
| `knowledge_base.json` | 4 个 Tab：误区档案馆 / 红线黑名单 / 就医导航 / 补剂参考库 | 40–60 条 |
| `review_rules.json` | 月度检修建议规则：触发条件 / 分区 / 手册锚点 / do / skip | 20 条 |
| `manual_index.json` | 手册原文锚点索引（`[[MANUAL:xxx]]` → 原文段落） | ~80 条 |

### 5.3 内容规模估算（供文案排期）

| 内容 | 字数 |
|---|---|
| 知识库 4 Tab | 30,000–50,000 字（手册原文为主） |
| 事件 24 条 ×（描述 120 + 3 条提示 60） | ≈ 8,000 字 |
| 关卡叙事 6 × 300 字 | 1,800 字 |
| 成就叙事 12 × 80 字 | 960 字 |
| 报告建议 20 条 × 3 字段 | ≈ 2,400 字 |
| **合计** | **≈ 5 万字** |

> 全部走 `[[MANUAL:*]]` 槽位，**未替换的槽位会导致 `ContentSchemaTest` 失败，禁止出包**。

---

## 六、需手动准备清单（按优先级）

| P | 资源 | 数量 | 负责 | 备注 |
|---|---|---|---|---|
| P0 | 手册原文锚点索引 `manual_index.json` | 1 | 内容 | 所有文案的地基，必须先做 |
| P0 | 知识库正文（4 Tab） | 40–60 条 | 内容 | 只做搬运与分段，不改写 |
| P0 | 基础防守 5 项 + 进阶 8 项的任务标准 | 13 条 | 内容+产品 | 对应手册"懒人底线" |
| P0 | 台账字体子集 | 1 | 开发 | 可用 `fonttools pyftsubset` 生成 |
| P1 | 堡垒全景 + 6 分区贴图（昼/夜） | 14 | 美术 | 决定第一印象，优先 |
| P1 | 事件插图 | 24 | 美术 | 可先用占位色块，不阻塞开发 |
| P1 | 红灯弹窗就医导航原文 | 6 段 | 内容 | 按分区各一段 |
| P2 | 关卡插图 + 皮肤底图 | 11 | 美术 | 二期可补 |
| P2 | 音效 6 个 | 6 | 音效 | 可先用系统提示音占位 |
| P2 | 成就/皮肤/报告规则 JSON | 3 | 产品 | 数值与文案 |

---

## 七、测试用例清单

### 7.1 已完成并通过的自动化用例（44 条，全部绿）

> 实测环境：kotlinc 2.0.21 + JUnit 4.13.2 + Truth 1.4.4，`OK (44 tests)`。
> 工程内执行：`./gradlew :app:testDebugUnitTest`

**A. 时间防篡改（`ClockGuardTest`，12 条）**

| # | 用例 | 断言要点 |
|---|---|---|
| T-01 | 首次运行建立基准且不报警 | `maxWallSeen = now`，`tamperCount = 0` |
| T-02 | 正常推进一小时不算篡改 | `tamper == null`，`effective = now + 1h` |
| T-03 | 回拨一小时判定为篡改且进度冻结 | `kind = BACKWARD`，`effective = maxWallSeen`，`isFrozen` |
| T-04 | 前跳两小时判定为篡改 | `kind = FORWARD` |
| T-05 | 跨时区东移一小时被豁免 | `kind = OFFSET_JUMP`，`exempted = true`，不弹窗不冻结 |
| T-06 | 设备重启不会误判为前跳 | `elapsed` 归零后 `tamper == null` |
| T-07 | 重启后又把时间改早仍能识别 | `kind = BACKWARD` |
| T-08 | 容忍范围内小幅回拨（3 min）不报警 | `tamper == null` |
| T-09 | 容忍范围内小幅前跳（9 min）不报警 | `tamper == null` |
| T-10 | 把时间改回历史基准后自动解冻 | 二次评估 `tamper == null`，`isFrozen = false` |
| T-11 | 同一次回拨不会被重复计数 | `tamperCount` 保持 1 |
| T-12 | 游戏时间永不倒退（12 次随机折腾） | 每轮 `effective` 单调不减 |

**B. 侵蚀引擎与红线（`ErosionEngineTest`，14 条）**

| # | 用例 | 对应红线 |
|---|---|---|
| E-01 | 绿灯下基础任务降低侵蚀 | — |
| E-02 | 侵蚀不会低于 0 | 数值边界 |
| E-03 | 单次涨幅被限制在 20 点以内 | 防"一 bug 冲顶" |
| E-04 | 侵蚀上限恒为 100 | 数值边界 |
| E-05 | 小数增量通过进位累积（0.3×4 = +1） | 禁浮点 |
| E-06 | 同一个 opId 只生效一次 | 防连点刷分 |
| E-07 | 侵蚀达到 80 触发红灯事件 + 审计 | 状态机 |
| E-08 | **红灯期基础任务打卡不产生任何侵蚀变化** | **R6** |
| E-09 | **红灯期进阶演练同样为零** | **R6** |
| E-10 | **红灯期事件负向减免归零** | **R6** |
| E-11 | 红灯期事件正向照常生效 | 不做道德折扣 |
| E-12 | **红灯期月度检修不能把侵蚀压到阈值以下（地板 80）** | **R6** |
| E-13 | 医嘱执行可下调并解除红灯（85→80→75） | 合法通道 |
| E-14 | 红灯解除后 ack / 就医记录被清空 | 状态复位 |

**C. 红灯状态机（`RedLightMachineTest`，11 条）**

| # | 用例 | 对应约束 |
|---|---|---|
| R-01 | 未确认阅读指引时任务被全局锁定 | 强制弹窗 |
| R-02 | **确认阅读后解锁操作但红灯与侵蚀都保留** | **R6 / PRD 四.1** |
| R-03 | **确认阅读后打卡依然不能降低侵蚀** | **R6** |
| R-04 | **未就医时不允许解除红灯** | **R6** |
| R-05 | 已就医但不足 72 小时不允许解除 | 时间闸门 |
| R-06 | 三条件齐备时解除红灯并定点复位到 79 | 状态机 |
| R-07 | **解除红灯不依赖任何打卡记录（dailyRecords 为空仍可解除）** | **R6** |
| R-08 | 未就医时不允许记录医嘱执行 | 流程顺序 |
| R-09 | 医嘱执行满七天才折算一次下调 | 7 天/轮 |
| R-10 | 医嘱执行最多三轮 | 上限 |
| R-11 | 非红灯分区调用解除会被拒绝 | 幂等 |

**D. 红线静态校验（`RedLineStaticTest`，7 条）**

| # | 用例 | 对应红线 |
|---|---|---|
| S-01 | Manifest 不得声明 INTERNET / ACCESS_NETWORK_STATE / ACCESS_WIFI_STATE | R1 |
| S-02 | Manifest 不得声明存储 / 相机 / 通知权限 | R1、权限最小化 |
| S-03 | 源码不得引用任何网络 / 埋点 / 广告 SDK | R1 |
| S-04 | 源码不得出现任何 URL 字面量 | R1 |
| S-05 | **侵蚀引擎不得依赖基石钱包（`Wallet`）** | **R2** |
| S-06 | 除时间源外不得直接读取系统时间 | 时间可信 |
| S-07 | 红线文案不得出现医疗承诺类词汇（治愈/根治/壮阳/补肾…） | R8 |

### 7.2 待补的自动化用例（随功能模块落地）

| # | 用例 | 类型 | 断言 | 红线 |
|---|---|---|---|---|
| L-01 | 关卡达成率：正常 5 项/天、应急 2 项/天混合 14 天 | 单测 | 分母按天累加，阈值恒 0.8 | — |
| L-02 | 应急模式下进阶演练完成不影响达成率 | 单测 | `attainment` 不变 | PRD 二.5 |
| L-03 | 关卡周期未走完不结算 | 单测 | `status` 保持 ACTIVE | 不可快进 |
| L-04 | 未达 80% 进入 7 天补时，不判失败 | 单测 | `status = GRACE` | 反焦虑 |
| L-05 | 事件同一天杀进程重进不重抽 | 单测 | 两次 `roll()` 结果一致 | 防读档 |
| L-06 | 事件冷却 8h / 每日 ≤2 | 单测 | 超限返回空 | — |
| L-07 | 月度建议恒 ≤2 条且不同分区 | 单测 | `size ∈ 0..2` | PRD 三.5 |
| L-08 | 命中红旗时首条替换为就医导航引用 | 单测 | `redFlagHit = true` | R8 |
| L-09 | 存档原子写：tmp 写一半被杀 → 仍能读旧档 | 单测(Robolectric) | 读到上一版 | 数据安全 |
| L-10 | 导入高版本存档被拒绝且当前存档不变 | 单测 | `Rejected` + 字段 diff 为空 | 数据安全 |
| L-11 | 导入非法 JSON 不崩溃 | 单测 | 返回错误态 | 数据安全 |
| L-12 | 相册 Uri 失效 → 占位图不崩溃 | 仪器 | 无 crash | 边界 |
| L-13 | PDF 中文无方框、页码连续 | 仪器 | 截图比对 | 交付质量 |
| L-14 | 消费 999 基石后所有分区 erosion 不变 | 单测 | 字段 diff 为空 | **R2** |
| L-15 | 成就条件 schema 不含 streak/全勤/零 | 单测 | 正则校验 | **R7** |
| L-16 | 内容 JSON 无 `[[MANUAL:` 残留 | 单测 | 全量扫描 | **R8** |

### 7.3 手工验收（每次发版必做）

| # | 场景 | 步骤 | 通过标准 |
|---|---|---|---|
| M-01 | **飞行模式全流程** | 开飞行模式 → 新手引导 → 打卡 → 触发事件 → 通关第 1 关 → 导出 PDF | 全流程无一次等待/报错，无"网络不可用"提示 |
| M-02 | **权限检查** | `adb shell dumpsys package com.fortresslife.foundlife \| grep permission` | 仅 `VIBRATE`，运行时权限 0 |
| M-03 | **首次启动无授权弹窗** | 全新安装后启动 | 不出现任何系统权限框 |
| M-04 | **改时间实测** | 系统设置把时间回拨 3 天 → 打开 App | 弹 6.2 文案（逐字），进度条不动 |
| M-05 | **改时区实测** | 切换到 UTC-5 | 不弹窗，进度不跳 |
| M-06 | **红灯全链路** | 录入关节锐痛 → 红灯 → 返回键无效 → 滚到底 → 确认 → 打卡无减免 | 侵蚀不变；打卡提示"红灯期不计算减免" |
| M-07 | **杀进程恢复** | 事件弹窗出现时强杀 → 重进 | 事件仍待处理，勾选状态完整 |
| M-08 | **导出→清空→导入** | 导出 JSON → 清除数据 → 导入 | 各页面数据与截图逐项一致 |
| M-09 | **卸载提示** | 首页横幅常驻 | 不可关闭，文案完整 |
| M-10 | **无障碍** | TalkBack 走完"红灯→阅读→确认" | 每步有朗读，焦点不丢 |
| M-11 | **字体 200% / 深色 / 320dp** | 三项分别切换 | 无截断、无重叠、对比度 ≥ 4.5:1 |
| M-12 | **PDF 打印** | 导出纸质闯关模板 → 实体打印 | 表格线完整、30 天列不串行 |

### 7.4 红线覆盖矩阵

| 红线 | 自动化用例 | 手工用例 |
|---|---|---|
| R1 零联网/无埋点/无广告 | S-01 ~ S-04 + `verifyOffline` 构建任务 | M-01、M-02 |
| R2 基石不降侵蚀 | S-05、L-14 | M-08（导入后数值一致） |
| R3 无保健品/药剂道具 | S-07、L-16（内容 schema） | 评审"补剂参考库"只读 |
| R4 无排行榜/社交 | S-01（无账号体系，无对应实体） | M-01 |
| R5 不能改参数改善状态 | E-03、E-04、`reconciled()` 加载重算 | M-04（改时间无效） |
| R6 红灯不能靠打卡解除 | **E-08 ~ E-12、R-02 ~ R-07** | M-06 |
| R7 无完美主义成就 | L-15 | 成就页人工过一遍 |
| R8 不编造手册外说法 | S-07、L-16 | 文案双人签核 |

### 7.5 执行命令

```bash
# 单元测试（含红线静态校验，44 条已通过）
./gradlew :app:testDebugUnitTest

# 构建期红线闸门（verifyOffline 会在 preBuild 自动执行）
./gradlew :app:assembleDebug

# 查看测试报告
open app/build/reports/tests/testDebugUnitTest/index.html

# 权限自检（真机）
adb shell dumpsys package com.fortresslife.foundlife | grep -i permission
```

---

## 八、已生成文件索引

### 8.1 构建与清单（交付项 1、2）

| 文件 | 说明 |
|---|---|
| `build.gradle.kts` | 根脚本，只声明 4 个插件 |
| `settings.gradle.kts` | 仓库与模块声明 |
| `gradle/libs.versions.toml` | 版本目录（唯一版本来源） |
| `gradle.properties` | 构建参数 |
| `app/build.gradle.kts` | **模块配置 + 依赖白名单 + `verifyOffline` 红线任务** |
| `app/proguard-rules.pro` | 序列化模型保留规则 |
| `app/src/main/AndroidManifest.xml` | **仅 VIBRATE 一个权限，无 INTERNET** |
| `app/src/main/res/xml/data_extraction_rules.xml` | 云备份/D2D 全量排除 |
| `app/src/main/res/xml/backup_rules.xml` | Android 11- 备份排除 |
| `app/src/main/res/xml/file_paths.xml` | FileProvider 路径（默认未启用） |

### 8.2 可直接复制的业务实现（交付项 3）

| 文件 | 内容 |
|---|---|
| `core/time/TimeSource.kt` | 时间源抽象 + 系统实现（可测性的前提） |
| `core/time/ClockGuard.kt` | **时间篡改检测完整实现**（含时区豁免、重启分支、解冻逻辑） |
| `core/time/GameClock.kt` | 单调游戏时钟（StateFlow，业务唯一取时入口） |
| `data/model/GameModels.kt` | 全部数据模型 + `ZoneStateMachine` + 日志日工具 + 存档工厂 |
| `domain/engine/ErosionEngine.kt` | **侵蚀唯一写入口 + 红灯地板 + 步长限制 + 幂等** |
| `domain/engine/RedLightMachine.kt` | **红灯状态机完整实现**（ack / 就医 / 医嘱执行 / 解除） |

### 8.3 测试（交付项 5 的可执行部分）

| 文件 | 条数 |
|---|---|
| `app/src/test/.../ClockGuardTest.kt` | 12 |
| `app/src/test/.../ErosionEngineTest.kt` | 14 |
| `app/src/test/.../RedLightMachineTest.kt` | 11 |
| `app/src/test/.../RedLineStaticTest.kt` | 7（含 Manifest 权限扫描） |
| **合计** | **44，实测全绿** |

---

## 九、两个需要产品确认的取舍

1. **红灯地板 80**：红灯期间除"医嘱执行"与"定点复位"外，任何来源（含月度检修）都不能把侵蚀压到 80 以下。好处是彻底堵死"用问卷消红灯"，代价是月度检修在红灯期的 −8 只能表现为"止血"，不能通关。若产品希望检修能单独解除红灯，把 `ErosionEngine` 里 `flooredErosion` 的例外列表加上 `MONTHLY_REVIEW` 即可（一行改动）。
2. **红灯固定 72h 最短观察期**：来自 PRD 未明说的"体检周期"常识（本文档 4.1 定义）。若改为 24h，只需改 `Balance.RED_MIN_HOLD_MS`，测试 T/R-05 同步调整。
