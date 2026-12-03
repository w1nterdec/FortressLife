# AGENTS.md

## 仓库布局（先读这里，避免走错目录）

仓库根目录**不是**工程，是一个交付包外壳。两套代码各自独立：

- `FortressLife/02_Source/fortresslife/` — Android App（Kotlin 2.0 + Jetpack Compose，单模块 `:app`）
- `FortressLife/server/` — 可选后端（FastAPI + PostgreSQL + Redis + Caddy，`server/web/` 是零依赖静态前端）

**文档口径陷阱**：`02_Source/fortresslife/CLAUDE.md` 描述的是 v3.0 Phase B，已过时（且含 `D:\...` Windows 路径）。当前状态以根 `README.md`（v4.0 / v3.1.0）与 `FortressLife/server/README.md` 为准。`04_Docs/PROJECT_README.md` 和 `00_请先读我.txt` 只描述 v1.0。

## Android（`FortressLife/02_Source/fortresslife/`）

环境：JDK 17 + Android SDK Platform 35。工程内无 `local.properties`，需自行指向 SDK，或用一键脚本：

```bash
bash build-apk.sh                              # 编译并收集 APK 到 ../../01_APK/（会重写 local.properties）
bash build-apk.sh :app:testDebugUnitTest       # 192 条单测
./gradlew :app:testDebugUnitTest --tests "*RedLightMachineTest*"   # 单个测试
./gradlew :app:verifyOffline                   # 红线网关（挂在 preBuild/check，CI 第一步就跑它）
./gradlew :app:testDebugUnitTest -PupdateGolden=true   # 仅有意改 UI 后重生成 golden 指纹基线
```

- CI（`.github/workflows/android.yml`）只跑 `verifyOffline` + `assembleDebug`，**不跑单测**——本地必须自己跑。
- `org.gradle.configuration-cache=false` 是刻意关闭的，不要打开。
- `assembleRelease` 缺签名材料会**故意**构建失败；不要提交任何 `.jks` / `keystore.properties`。
- debug 包名固定 `com.fortresslife.foundlife`，无 `.debug` 后缀。

## 后端（`FortressLife/server/api/`）

```bash
pip install -r requirements.txt
pytest -q                  # SQLite scratch DB，无需 Docker/Postgres/Redis
pytest -k test_grove       # 单个测试
```

- 文档口径：128/131 通过，3 条既存失败非近期引入（本环境无 PyPI 访问，未复验）。
- 本地起服务：`DATABASE_URL=sqlite:///./dev.db JWT_SECRET=dev-secret CORS_ORIGINS=http://127.0.0.1:8090 uvicorn app.main:app --port 8000`；`python scripts/seed_dev.py` 造 dev 账号（**仅限开发**）。Web 前端另开 `cd ../web && python3 -m http.server 8090`。
- FastAPI 内部路由**不带** `/api` 前缀；`/api` 是 Caddy 剥掉的前缀。curl 本地直连用 `:8000/<path>`，经 Caddy 用 `:8080/api/<path>`。
- 生产路径是 `docker compose`（`infra/deploy/local-up.sh`），但 Compose / 真实 Postgres / Redis / FCM 均未实机验证过。
- 已知既存缺陷：`login_limit()` 未挂到 `/auth/login`，登录限流实际未生效（见根 README「已知缺口」，不要顺手「修」）。

## 红线（构建期即拦截，失败是刻意设计）

**不要通过改测试、注释网关、扩白名单来「修复」红线失败。**

- App 零联网：无 `INTERNET`/`ACCESS_NETWORK_STATE`；源码/assets/构建脚本中 `http(s)://` 字面量**连注释也会被 `verifyOffline` 扫**；依赖坐标必须在 `app/build.gradle.kts` 白名单内。
- `data/model/GameModels.kt` 不得 import Android SDK（保持纯 JVM 单测）。
- 时间纪律：业务/UI 层禁止 `System.currentTimeMillis()` / `LocalDate.now()`，统一 `GameClock.now()/today()`；唯一例外 `work/ReminderScheduler.kt`（已登记）。截图/演示数据固定 `Demo.FIXED_TODAY = 2026-11-13`，改回 `now()` 会让 golden 漂移。
- `ErosionEngine` 是唯一侵蚀写入口；`EconomyEngine` 不得 import 侵蚀类型；红灯解除只走 `RedLightMachine.tryClear`（已就医 + 72h，不读打卡）。
- **App 刻意未接入后端**。不要给 App 加 INTERNET 权限、登录界面或同步客户端——这是 owner 明确保留的产品决策。

## 跨端一致性（改一处要想到另一处）

- 内容包双份：App `assets/content/content.json` 与 server `api/content/content.json`（v1 逐字副本）。server 的内容版本是 append-only，改内容走 `scripts/build_content_v2.py` 模式 + 管理员 publish，**绝不改已发布版本**。
- 阈值双份：App `domain/grove/` 与 server `app/grove.py` 同阈值；server `game_engine.py` 的数字来自 App `GameModels.kt` 的 `Balance` 常量。改平衡参数两边同步。
- 每条任务/事件/建议的 `manualAnchor` 必须命中知识库锚点，两端都有测试断言。

## 测试怪癖

- Android golden 基线是指纹文件（dHash + 颜色签名，`app/src/test/resources/golden/*.fp`）不是 PNG；Screen composable 签名改动会波及 31+ 张截图用例。
- 静态守卫测试（`RedLineStaticTest` / `ContentSchemaTest` / `UiDesignGuardTest`）直接读源码与资源文件，改架构或 UI 后先看它们。
- Android 测试工作目录可能是工程根或 `app/`（已有双路径回退）；新增读文件的测试同样处理。
- 用户可见文案为简体中文（`resConfigs("zh")`）。
