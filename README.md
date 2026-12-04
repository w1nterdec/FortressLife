# 筑基人生 · FortressLife

> **⚠️ 本分支 `feature/cream-island` 与 `main` 没有共同祖先，是一条孤立的 UI 改造线，尚未合入 `main`。**
> 分支上的 UI 是「奶油岛屿」方向（IslandCard / IslandDock / 长按浇灌 / 液态玻璃），`main` 上是 v4.0「森林」方向。两者是并行的设计路线，**尚未决定合并哪一条**。本 README 描述的是本分支的实际状态，与 `main` 的 README 已有出入。

一款**单机离线**的现实健康养成 App。把用户每天手动录入的真实行为，换算成六个身体分区（睡眠中枢 / 肌力库房 / 营养食堂 / 体表防线 / 精神中枢 / 体态骨架）的"侵蚀度"。六片叶长成六棵树，用一座看得见的森林替代打卡清单。

> **设计方向（2026-12-01，owner 已定）：** 本质上它现在还只是一个打卡记录软件，游戏谈不上。目标是把它往**游戏**去设计，同时不忘记它本来的用处就是**健康**。方向参考 Finch（温柔陪伴、不惩罚）和 Forest（一棵看得见的活物）：六个分区长成六棵树（Grove 式森林），侵蚀度就是树的健康度，红灯是树枯了需要照顾，而不是失败惩罚。**v4.0 已按此完成 UI 重构**（`FortressLife/04_Docs/FortressLife_v4.0_森林UI设计说明.md`）：APK 界面按 `server/web/` 森林设计基准重做，六区森林成为首页主视觉。后端 Phase 0–3 已完成（`FortressLife/server/`），App 仍保持单机离线，云同步客户端与真实部署由 owner 后续决定。

> **本分支在此之上追加了 4 个提交（12-03 → 12-04）的「奶油岛屿」改造**，详见下方"奶油岛屿改造（本分支）"一节。`main` 上没有这些改动。

- **零联网**：Manifest 不声明 `INTERNET`，构建期有 `verifyOffline` 网关强制拦截网络依赖与 URL 字面量，源码中另有一道静态扫描测试兜底。
- **零账号**：无登录、无云同步，所有数据仅存本机。
- **零多余权限**：仅 `VIBRATE`（红灯提醒）与 `POST_NOTIFICATIONS`（本地每日提醒，运行时申请）；WorkManager 会合并 3 条普通权限（`WAKE_LOCK` / `RECEIVE_BOOT_COMPLETED` / `FOREGROUND_SERVICE`）。备份导入导出走系统 SAF，不需要存储权限。

| 项 | 值 |
|---|---|
| 包名 | `com.fortresslife.foundlife` |
| 技术栈 | Kotlin 2.0 + Jetpack Compose |
| minSdk / targetSdk | 26（Android 8.0）/ 35 |
| 当前版本 | `3.1.0`（versionCode 5，v4.0 森林 UI 重构 + 树冠六叶启动图标） |
| 构建 | Gradle 8.9，JDK 17，Android SDK Platform 35 |

> **版本号未递增**：奶油岛屿改造没有改 `gradle.properties` 里的 `versionCode=5` / `versionName=3.1.0`，`01_APK/` 里也没有对应的安装包。若要发布这条分支，需先决定版本号并重新构建。

---

## 奶油岛屿改造（本分支，12-03 → 12-04）

4 个提交，在 v4.0 森林 UI 基础上换了一条视觉与交互路线：

| 提交 | 内容 |
|---|---|
| `1540274` | P0–P4：奶油岛屿 UI 改造（Token 主题 / 岛屿卡与坞 / 六树形态 / 三页组装 / 收尾） |
| `280704e` | 打磨：对比度 / 按压 / 繁茂反馈 / 间距统一等 7 项细节优化 |
| `64b570f` | C+D 融合：长按浇灌手势 + 浇水时刻仪式 |
| `f3aab82` | 打卡改按住加载条 + 液态玻璃按键 / dock 收窄 + 开屏动画与双字体落地，删 Onboarding |

**新增/改动的 UI 组件**（`ui/components/forest/`）：`IslandCard.kt`、`IslandDock.kt`、`WateringMoment.kt`，以及重做的 `ForestChrome` / `ForestScene` / `ForestButtons` / `ZoneCard` / `TreeArt` / `ForestTreeSheet`。

**字体**：新增 `manrope_extrabold.ttf` 与 `noto_serif_sc_black.otf`，配合已有的 IBM Plex Mono / Noto Sans SC 构成双字体方案。

**移除**：Onboarding 引导流程及其截图指纹基线 `02_onboarding.fp`（本分支上已删除，`main` 上仍保留）。

---

## 截图

<p align="center">
  <img src="FortressLife/03_Screenshots/screenshots/03_home.png" width="200" alt="首页（v3.0 旧版）" />
  <img src="FortressLife/03_Screenshots/screenshots/04_tasks.png" width="200" alt="今日任务（v3.0 旧版）" />
  <img src="FortressLife/03_Screenshots/screenshots/06_calendar.png" width="200" alt="日历（v3.0 旧版）" />
</p>

完整截图见 `FortressLife/03_Screenshots/`，其中 `screenshots/index.html` 是横滑画廊；`v3-phase-a/` 与 `v3-phase-b/` 是 v3.0 界面基线。**v4.0 森林 UI 的 31 张截图指纹已更新在 `app/src/test/resources/golden/*.fp`，但尚未导出 PNG** —— 需在真机或模拟器上重新截取。

---

## 目录结构

```
.
├── FortressLife/
│   ├── 00_请先读我.txt          交付包说明（v1.0 与 v2.0+ 的产物对应关系）
│   ├── 01_APK/                  已编译安装包
│   ├── 02_Source/fortresslife/  完整可编译 Android 工程
│   ├── 03_Screenshots/          真机运行截图
│   ├── 04_Docs/                 技术方案、变更说明、验收报告、测试清单、许可证
│   └── server/                  后端（FastAPI + PostgreSQL + Redis + Caddy，见“后端”一节）
├── docs/                        系统设计文档（类图 / 时序图 / 设计说明书）
└── .workbuddy/                  构建过程记录（PRD / 设计 / 实现 / QA 报告）
```

### 可直接安装的 APK

| 文件 | 版本 | 说明 |
|---|---|---|
| `FortressLife_v3.1.0-debug.apk` | 3.1.0 | **最新**，v4.0 森林 UI 重构 + 树冠六叶启动图标 |
| `FortressLife_v3.0.0-PhaseB-debug.apk` | 3.0.0-PhaseB | v3.0 UI 改造 Phase A + Phase B（旧版界面） |
| `FortressLife_v2.0-debug.apk` | 2.0.0 | v2.0 收官版（P0+P1+P2） |
| `app-debug.apk` | 1.0.0 | v1.0 基线，**不能用于验收当前代码** |

均为 debug 签名，安装时需允许"未知来源应用"。正式上架需自行配置 release keystore。

---

## 构建

```bash
cd FortressLife/02_Source/fortresslife

# 1. 指向本机 SDK（工程内未附带 local.properties）
echo "sdk.dir=/path/to/Android/sdk" > local.properties

# 2. 编译
./gradlew :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk

# 3. 测试（192 条，含 Robolectric 启动冒烟、页面截图与静态红线守卫）
./gradlew :app:testDebugUnitTest

# 4. 有意改动 UI 后，重生成 31 张截图指纹基线并逐张人工查看
./gradlew :app:testDebugUnitTest -PupdateGolden=true
```

环境：JDK 17、Android SDK Platform 35、Build-Tools 35.0.0。Gradle wrapper 已内置，首次构建会自动下载依赖（约 130 MB）。

一份 `build-apk.sh` 放在工程根目录，可一键完成编译、测试、红线网关与 APK 收集。它优先读取工程同级 `.build-tools/` 下的便携 JDK / SDK，找不到时回退到系统 `JAVA_HOME` / `ANDROID_HOME`。

---

## 架构

```
app/src/main/java/com/fortresslife/foundlife/
├── core/time/        时间源、时间防篡改守卫、游戏时钟
├── data/
│   ├── model/        数据模型 + 阈值常量 + 状态机纯函数
│   ├── content/      内置内容包（任务 / 事件 / 关卡 / 成就 / 知识库）
│   ├── SaveStore     原子写 JSON 存档（tmp → fsync → rename + 备份轮转）
│   ├── BackupManager SAF 导入导出
│   └── PdfExporter   平台 PdfDocument 自绘 A4，零第三方库
├── domain/
│   ├── engine/       侵蚀、红灯、关卡、事件、检修、训练、结算、成就
│   ├── economy/      皮肤购买
│   └── grove/        六棵树状态纯推导（本地版，与后端 grove.py 同阈值）
└── ui/
    ├── art/          插图占位系统（放同名 drawable 即自动替换）
    ├── components/   通用组件 + 三种强制弹窗
    ├── components/forest/  森林 / 岛屿组件（六树场景 / 分区卡 / 岛屿卡与坞 / 浇灌时刻 / 胶囊底栏 / 建议卡 / 石头账本）
    ├── theme/        森林色板令牌（浅 / 深两套）+ 设计刻度 + 字体（本分支新增 Manrope / Noto Serif SC）
    ├── screens/      页面
    └── nav/          路由与模态仲裁（红灯 > 时间 > 事件）
```

---

## Web 前端（`FortressLife/server/web/`）

零依赖静态页面，由 Caddy 托管，同源调用 `/api`。它是本次 APK UI 重构的**唯一设计基准**：五视图（森林 / 任务 / 建议 / 账本 / 设置）、六棵树场景、分区卡、胶囊底栏、树详情 BottomSheet，以及完整的深色模式与无障碍支持。详情见 `FortressLife/server/web/README.md`。

---

## 后端（`FortressLife/server/`）

可选的同步与游戏后端，**已完成（Phase 0–3）**，详见 `FortressLife/server/README.md`：

- **云同步**：JWT 账号、版本化 GameSave 同步（旧版本写入 → 409 并附带服务端副本，按版本号而非墙钟判定先后）。
- **远程内容**：内容版本化，管理员发布；**v2 已发布**（18 任务 / 16 事件 / 53 知识条目，v1 原样保留可查），v1 任何条目未被改动。
- **个性化建议**：基于用户自己最近 14 天记录的确定性引擎（个人基线而非固定阈值），历史不足 7 天时明确标注通用兜底，无 LLM。
- **服务端游戏引擎**：任务完成、事件结算、每日结算、关卡、石头账本、12 项成就，全部由服务端按已发布内容确定性计算。
- **推送通知（服务端）**：温柔文案、每天最多 2 条、23:00–07:00 静默、按类型可退订；设备 token 只存哈希，不接真实 FCM。
- **Grove 森林状态**：`GET /game/state` 返回每区一棵树（seedling / sapling / growing / flourishing / withered），由侵蚀度与连续打卡天数纯推导，供前端画森林用。
- **备份与运维**：用户级备份端点 + 整机备份/恢复脚本（7 天保留）、auth 限流、结构化 JSON 日志、扩展健康检查、生产部署指南（已准备，未执行）。

**v4.0 期间另修复了 13 项前后端联调 / 数据展示问题**（CORS 开发环境默认值、文档 curl 路径、409 分类提示、逻辑日期时区口径、加载失败误登出、红灯锁定原因等），新增 17 条契约测试 `server/api/tests/test_web_contract.py`。

**重要：App 仍未接入后端。** v4.0 重构只改表现层（主题色、森林组件、页面组合），数据仍走本机 `SaveStore`；零联网 / 零账号红线不变。接入需要 App 内同步客户端（INTERNET 权限、登录界面）与真实部署，由 owner 后续决定。

验证情况：Android 192 条单测全绿；后端 pytest 128/131（3 条既存失败，均非本次引入）、契约测试 17/17、live 验证 21/21、worker 调度实测通过。Docker Compose、真实 Postgres/Redis、真实 FCM、真实 Android 客户端均未验证，见 server README 的“NOT verified”。

---

## 设计红线

这几条是产品设计的硬约束，由测试和构建任务保证不被破坏：

| 红线 | 保障方式 |
|---|---|
| 无网络 | Manifest 无 `INTERNET`；`verifyOffline` 构建任务扫描依赖与 URL 字面量（含注释）；`RedLineStaticTest` 再扫一遍 |
| 基石不降侵蚀 | `EconomyEngine` 不 import 任何侵蚀类型；红灯期任务增量恒为 0（引擎内硬编码） |
| 打卡不解除红灯 | `RedLightMachine.tryClear` 只读"已就医 + 72 小时"，不读任何打卡数据 |
| 无完美主义成就 | `ContentIntegrityTest` 断言不存在 STREAK / PERFECT / ZERO_EROSION 类条件 |
| 不编造手册说法 | 每条建议绑定 `manualAnchor`，测试断言锚点必须命中知识库；违禁词扫描 |
| 不编造健康数据 | 界面只用存档内真实留痕；石头账本不推算单笔金额；缺失数据显示空态而非伪造绿灯 |
| 无障碍达 AA | `UiDesignGuardTest` 用 WCAG 公式校验正文 / 状态文字对比度；森林色板三处原色不达标已加深兼容，不放宽断言 |

---

## 已知缺口

1. **没有二进制插图**——界面插画全部是 Canvas 绘制的几何占位图，按 `04_Docs/res_readme.md` 的命名放入 `res/drawable-nodpi/` 即自动替换，无需改代码。
2. **没有音效**——`res/raw` 为空，无音频播放代码。
3. **未做真机验证**——新启动图标的桌面观感、森林场景、PDF 中文渲染、SAF 文件选择器、edge-to-edge 安全区需真机确认（模拟器的 DocumentsUI 行为有差异）。
4. **截图基线未逐张人工查看**——31 张 golden 指纹已随 v4.0 更新，但仍需逐张查看 PNG 确认视觉。
5. **既存安全缺陷**——`login_limit()` 未挂到 `/auth/login`，登录限流实际未生效（与本次改动无关，建议单独排期）。
6. **本分支尚未构建验收**——奶油岛屿 4 个提交没有对应的 APK，`01_APK/` 里仍是 v3.1.0 的包；单测与 golden 指纹基线是否仍通过未复验。
7. **奶油岛屿改动没有设计文档**——`04_Docs/` 下没有对应的设计说明，新增的 Manrope / Noto Serif SC 字体许可证也未登记到 `THIRD_PARTY_LICENSES.md`。
8. **与 `main` 分叉且无共同祖先**——两条 UI 路线无法直接 merge，需要人工决定走向（合并、择一、或另起版本分支）。

---

## 文档索引

| 文档 | 内容 |
|---|---|
| `04_Docs/FortressLife_v4.0_森林UI设计说明.md` | v4.0 森林设计系统、令牌映射、组件清单、遗留项 |
| `04_Docs/FortressLife_v3.0_UI改造方向.md` | v3.0 设计系统与改版方向（历史记录） |
| `04_Docs/FortressLife_工程方案.md` | 技术栈、权限、页面、数据模型、红线 |
| `04_Docs/FortressLife_v2.0_P0_变更说明.md` | 核心正确性与红线加固 |
| `04_Docs/FortressLife_v2.0_P1_构建与发布可信.md` | release 签名、CI、红线网关 |
| `04_Docs/FortressLife_v2.0_P2_界面与无障碍.md` | UI 时间口径、TalkBack、动态字体 |
| `04_Docs/FortressLife_v2.0_打包验收报告.md` | 148 条测试的打包验收记录（历史） |
| `04_Docs/FortressLife_资源清单与测试用例.md` | 美术资源清单 + 红线测试用例 |
| `04_Docs/test_checklist.md` | 上线前测试清单 |
| `04_Docs/THIRD_PARTY_LICENSES.md` | 第三方字体与图标许可证 |
| `docs/system_design.md` | v4.0 系统设计与任务分解 |
| `docs/class-diagram.mermaid` | 类图（38 类 / 44 关系） |
| `docs/sequence-diagram.mermaid` | 时序图（森林交互 + Web API 调用） |
| `.workbuddy/software-company/` | PRD / 设计 / 实现 / QA 四份过程报告（本地过程记录，未入库） |

---

## 许可

代码为项目自有产出。字体（Noto Sans SC）与图标按 `04_Docs/THIRD_PARTY_LICENSES.md` 记录的方式分发。文本内容基于《男性长期保养手册 · 20 岁版》，**不构成医疗建议**。
本项目采用 MIT 许可证，详见根目录 LICENSE 文件。
