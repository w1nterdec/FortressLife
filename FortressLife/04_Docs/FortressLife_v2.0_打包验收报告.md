# 筑基人生 FortressLife v2.0 — 打包与验收报告

> 日期：2026-11-13。本报告记录**真实编译打包**的全过程与结果，
> 取代此前三份变更说明里「本机无法编译」的阶段性描述。

---

## 一、成果

| 项 | 结果 |
|---|---|
| 构建 | `BUILD SUCCESSFUL`（Gradle 8.13，44 tasks） |
| 测试 | **148 条全部通过**，0 失败 / 0 错误 / 0 跳过 |
| 产物 | `01_APK/FortressLife_v2.0-debug.apk`，17 MB |
| 版本 | `versionCode=2` / `versionName=2.0.0`，minSdk 26 / targetSdk 35 / compileSdk 35 |
| 权限 | `aapt dump badging` **仅 `android.permission.VIBRATE`**（零联网、零危险权限） |
| 签名 | `apksigner verify` 通过（Android Debug 证书，可直接 adb 安装） |
| 红线网关 | `verifyOffline` 在 preBuild 阶段通过 |

`01_APK/app-debug.apk` 保留为 v1.0 基线产物，未覆盖。

---

## 二、便携工具链（不污染系统、不需要管理员）

本机原本没有 JDK / Android SDK / Gradle，也没有任何系统环境变量。
全部工具装在工作区 `D:/health for ad/.build-tools/`：

| 组件 | 来源 | 说明 |
|---|---|---|
| JDK 17.0.13 (Zulu) | Azul CDN | 解压为 `jdk17/`，实测 1.3 MB/s，38 秒 |
| Android cmdline-tools | dl.google.com | 解压到 `sdk/cmdline-tools/latest/` |
| `platforms;android-35`、`build-tools;35.0.0`、`platform-tools` | sdkmanager | 预写 licenses 避免交互，共 409 MB |
| Gradle 8.13 | 复用 `~/.gradle/wrapper/dists` 缓存 | 内置 Kotlin 2.0.21，与项目一致；避开下载 8.9 |

`local.properties` 指向便携 SDK（已在 `.gitignore` 中忽略）。
一键脚本：`02_Source/fortresslife/build-apk.sh`，在 Git Bash 里 `bash build-apk.sh` 即可复现，
也可传其它任务，例如 `bash build-apk.sh :app:testDebugUnitTest`。

等价命令（PowerShell）：
```powershell
$env:JAVA_HOME = "D:\health for ad\.build-tools\jdk17"
$env:ANDROID_HOME = "D:\health for ad\.build-tools\sdk"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
gradle -p "D:\health for ad\FortressLife\02_Source\fortresslife" `
  :app:assembleDebug :app:testDebugUnitTest --no-daemon
```

---

## 三、真实编译暴露并修掉的问题

静态自检看不出来的错误，这一轮全部由编译器/测试运行器抓出并修复：

| # | 类型 | 问题 | 修复 |
|---|---|---|---|
| 1 | Kotlin 编译 | `SaveMigration.kt` 的 `buildJsonObject { put("at", now) }` — `JsonObjectBuilder` 只接受 `JsonElement` | 全部包 `JsonPrimitive(...)` |
| 2 | Kotlin 编译 | `GameViewModel.kt` 用实例访问嵌套类 `levelEngine.RefreshResult(s)` | 改为 `LevelEngine.RefreshResult(s)` |
| 3 | Kotlin 编译 | `HomeScreen.kt` 引用了不存在的 `SemanticsPropertyReceiver.onClickLabel` | 删该 import 与 `semantics { onClickLabel = ... }`；保留 `Modifier.clickable(onClickLabel = ...)` 命名参数 |
| 4 | Gradle | `verifyOffline` 的 Kotlin DSL `doLast` 捕获脚本对象，Gradle 8.13 配置缓存直接判构建失败 | `gradle.properties` 关闭 `configuration-cache`，注明待迁 buildSrc 后可重开 |
| 5 | 测试编译 | 3 个测试文件 import 了不存在的顶层 `parseToJsonElement`（它是 `Json` 的成员方法） | 删无效 import；补 `jsonObject` 扩展 import |
| 6 | 测试编译 | `SaveStoreBackupTest` 两处 `put` 传原始类型 | 包 `JsonPrimitive` |
| 7 | 测试运行 | Robolectric 4.13 最高支持 SDK 34，未指定 `@Config` 时按 targetSdk 35 启动即崩 | 加 `@Config(sdk = [34])` |
| 8 | 测试断言 | `ClockGuard.kt` 注释里出现 `System.currentTimeMillis()` 字面量，触发 v1.0 的静态红线测试 | 注释改为「系统墙钟 API」 |
| 9 | 测试断言 | `RedLineStaticTest` 用相对路径向上数三层定位工程根，在 app/ 作为工作目录时得到 null | 改为向上查找 `settings.gradle.kts` |
| 10 | Manifest 合并 | androidx.core 自动注入 `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`，使 `aapt` 输出多出一条权限 | 加 `tools:node="remove"`，DoD「仅 VIBRATE」达成 |

此外编译器给出 4 条 deprecation 警告（`quadraticBezierTo`、`Icons.Filled.MenuBook`、`HelpOutline`），
不阻塞构建，列入后续清理项。

---

## 四、后续使用与注意

1. 这是 **debug 签名**包，可直接 `adb install` 或传到手机安装；正式上架须按
   `FortressLife_v2.0_P1_构建与发布可信.md` 第四节配置 release 签名后打 `assembleRelease`。
2. 覆盖安装 v1.0 时，v1 存档会由 `SaveMigration` 自动升级到 schema v2 并回填基石账本
   （已有 `SaveMigrationTest` / `SaveStoreBackupTest` 覆盖）。建议先导出 JSON 备份再升级。
3. 仍有**真机专项**未覆盖：PDF 中文字体渲染、SAF 文件选择器、TalkBack 全流程、
   200% 字体与 320dp 小屏、edge-to-edge 状态栏对比度。
4. 截图测试仍是「产出器、零断言」，UI 改动没有 golden 基线保护（见 P3 路线）。
5. `.build-tools/` 约 1 GB，属于本机构建缓存，不需要随交付包分发；
   换机器时用 `build-apk.sh` 的逻辑重新准备或改用 Android Studio 自带工具链即可。

---

## 五、下一步优化路线（P3 候选，待选）

| 方向 | 价值 | 风险/成本 | 依赖 |
|---|---|---|---|
| A. 发布就绪 | 打通 release 签名、AAB、分阶段发布、商店素材与提审清单，App 真正可上架 | 中：需要 keystore / 商店账号 | P1 签名配置已就绪 |
| B. 测试与质量基线 | 21 条截图测试加 golden 基线 + 参数化 320dp / 200% 字体 / 深色，UI 回归不再靠人眼 | 低-中：纯工程 | 无 |
| C. 玩法与内容深化 | 维稳时代季度评估（目前空壳）、检修三步表单 + 相册、训练趋势图、通关叙事演出 | 中-高：涉及多个引擎与页面 | 产品需求确认 |
| D. 适配与视觉 | 深色模式、横屏/平板、替换 Canvas 占位图为真实插画、音效 | 中：需美术素材与产品决策 | 素材授权 |
| E. 工程化收尾 | 把 verifyOffline 迁到 buildSrc 以重开配置缓存、清理 deprecation 警告、包体积优化、无障碍真机回归 | 低：纯技术债 | 无 |

**建议顺序**：`B（把刚建立的编译/测试能力变成长期回归防线）→ A（发布）→ E（技术债）→ C/D（产品向）`。
