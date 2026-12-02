# 筑基人生 · FortressLife

一款**单机离线**的现实健康养成 App。把用户每天手动录入的真实行为，换算成六个身体分区（睡眠中枢 / 肌力库房 / 营养食堂 / 体表防线 / 精神中枢 / 体态骨架）的"侵蚀度"，用守城隐喻替代打卡清单。

> **重构方向（2026-12-01，owner 已定）：** 本质上它现在还只是一个打卡记录软件，游戏谈不上。目标是把它往**游戏**去设计，同时不忘记它本来的用处就是**健康**。方向参考 Finch（温柔陪伴、不惩罚）和 Forest（一棵看得见的活物）：六个分区长成六棵树（Grove 式森林），侵蚀度就是树的健康度，红灯是树枯了需要照顾，而不是失败惩罚。**后端已经按这个方向完成**（`FortressLife/server/`，见下文“后端”一节），App 本身目前仍保持单机离线，云同步客户端与真实部署由 owner 后续决定。

- **零联网**：Manifest 不声明 `INTERNET`，构建期有 `verifyOffline` 网关强制拦截网络依赖与 URL 字面量，源码中另有一道静态扫描测试兜底。
- **零账号**：无登录、无云同步，所有数据仅存本机。
- **零权限**：唯一权限是 `VIBRATE`。备份导入导出走系统 SAF，不需要存储权限。

| 项 | 值 |
|---|---|
| 包名 | `com.fortresslife.foundlife` |
| 技术栈 | Kotlin 2.0 + Jetpack Compose |
| minSdk / targetSdk | 26（Android 8.0）/ 35 |
| 当前版本 | `3.1.0`（versionCode 5，新增原生「森林 / Grove」页） |
| 构建 | Gradle 8.9，JDK 17，Android SDK Platform 35 |

---

## 截图

<p align="center">
  <img src="FortressLife/03_Screenshots/screenshots/03_home.png" width="200" alt="首页" />
  <img src="FortressLife/03_Screenshots/screenshots/04_tasks.png" width="200" alt="今日任务" />
  <img src="FortressLife/03_Screenshots/screenshots/06_calendar.png" width="200" alt="日历" />
</p>

完整截图见 `FortressLife/03_Screenshots/`，其中 `screenshots/index.html` 是横滑画廊，浏览器直接打开即可浏览；`v3-phase-a/` 与 `v3-phase-b/` 是 v3.0 改版后的界面基线（含 320dp 窄屏、200% 字体、深色模式）。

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
└── .workbuddy/                  构建过程记录
```

### 可直接安装的 APK

| 文件 | 版本 | 说明 |
|---|---|---|
| `FortressLife_v3.0.0-PhaseB-debug.apk` | 3.0.0-PhaseB | **最新**，v3.0 UI 改造 Phase A + Phase B |
| `FortressLife_v3.0.0-PhaseA-debug.apk` | 3.0.0-PhaseA | 设计系统与核心三界面改版 |
| `FortressLife_v2.0-debug.apk` | 2.0.0 | v2.0 收官版（P0+P1+P2） |
| `FortressLife_v2.0-B6-debug.apk` | 2.0.0 | v2.0 视觉与质量收官中间稿 |
| `FortressLife_v2.0-B1-debug.apk` | 2.0.0 | v2.0 首批（P0） |
| `app-debug.apk` | 1.0.0 | v1.0 基线，**不能用于验收 v2.0+ 代码** |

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

# 3. 测试（85 条，含 Robolectric 启动冒烟与页面截图）
./gradlew :app:testDebugUnitTest
```

环境：JDK 17、Android SDK Platform 35、Build-Tools 35.0.0。Gradle wrapper 已内置，首次构建会自动下载依赖（约 130 MB）。

一份 `build-apk.sh` 放在工程根目录，可直接一键复现构建。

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
│   └── economy/      皮肤购买
└── ui/
    ├── art/          插图占位系统（放同名 drawable 即自动替换）
    ├── components/   通用组件 + 三种强制弹窗
    ├── screens/      页面
    └── nav/          路由与模态仲裁（红灯 > 时间 > 事件）
```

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

**重要：App 目前仍未接入后端。** 零联网 / 零账号红线仍在，`02_Source` 未被改动。接入需要 App 内同步客户端（INTERNET 权限、登录界面）与真实部署，这两步由 owner 后续决定。后端验证情况：pytest 108 通过、live 验证 19/19、worker 调度实测通过；Docker Compose、真实 Postgres/Redis、真实 FCM、真实 Android 客户端均未验证，见 server README 的“NOT verified”。

---

## 设计红线

这几条是产品设计的硬约束，由测试和构建任务保证不被破坏：

| 红线 | 保障方式 |
|---|---|
| 无网络 | Manifest 无 `INTERNET`；`verifyOffline` 构建任务扫描依赖与 URL 字面量；`RedLineStaticTest` 再扫一遍 |
| 基石不降侵蚀 | `EconomyEngine` 不 import 任何侵蚀类型；红灯期任务增量恒为 0（引擎内硬编码） |
| 打卡不解除红灯 | `RedLightMachine.tryClear` 只读"已就医 + 72 小时"，不读任何打卡数据 |
| 无完美主义成就 | `ContentIntegrityTest` 断言不存在 STREAK / PERFECT / ZERO_EROSION 类条件 |
| 不编造手册说法 | 每条建议绑定 `manualAnchor`，测试断言锚点必须命中知识库；违禁词扫描 |

---

## 已知缺口

1. **没有二进制插图**——界面插画全部是 Canvas 绘制的几何占位图，按 `04_Docs/res_readme.md` 的命名放入 `res/drawable-nodpi/` 即自动替换，无需改代码。
2. **没有音效**——`res/raw` 为空，无音频播放代码。
3. **未做真机验证**——PDF 中文渲染、SAF 文件选择器、edge-to-edge 安全区需真机确认（模拟器的 DocumentsUI 行为有差异）。

---

## 文档索引

| 文档 | 内容 |
|---|---|
| `04_Docs/FortressLife_工程方案.md` | 技术栈、权限、页面、数据模型、红线 |
| `04_Docs/FortressLife_v2.0_P0_变更说明.md` | 核心正确性与红线加固 |
| `04_Docs/FortressLife_v2.0_P1_构建与发布可信.md` | release 签名、CI、红线网关 |
| `04_Docs/FortressLife_v2.0_P2_界面与无障碍.md` | UI 时间口径、TalkBack、动态字体 |
| `04_Docs/FortressLife_v2.0_打包验收报告.md` | 148 条测试的打包验收记录 |
| `04_Docs/FortressLife_v3.0_UI改造方向.md` | v3.0 设计系统与改版方向 |
| `04_Docs/FortressLife_资源清单与测试用例.md` | 美术资源清单 + 红线测试用例 |
| `04_Docs/test_checklist.md` | 上线前测试清单 |
| `04_Docs/THIRD_PARTY_LICENSES.md` | 第三方字体与图标许可证 |

---

## 许可

代码为项目自有产出。字体（Noto Sans SC）与图标按 `04_Docs/THIRD_PARTY_LICENSES.md` 记录的方式分发。文本内容基于《男性长期保养手册 · 20 岁版》，**不构成医疗建议**。
本项目采用 MIT 许可证，详见根目录 LICENSE 文件。
