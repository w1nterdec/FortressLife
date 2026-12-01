# 筑基人生 FortressLife v2.0 — 第二批（P1：构建与发布可信）

> 承接 `FortressLife_v2.0_P0_变更说明.md`。本批把红线从「单元测试断言」推到
> 「构建流水线」，并修掉 v1.0 遗留的 release 包根本装不上的问题。
> 同样**原地修改** `02_Source/fortresslife`，未重新打包 `01_APK`。

---

## 一、本批目标与范围

| 模块 | 内容 | 验收 |
|---|---|---|
| P1-A | release 签名、版本外置、资源/混淆保护 | `:app:assembleRelease` 产出已签名可安装包；缺配置时明确失败 |
| P1-B | 红线网关加固 + GitHub Actions CI | 每次 push / PR 自动跑网关、测试、Lint、Debug 构建 |
| P1-C | `ContentSchemaTest` + 业务层时间口径收口 | 新增 9 条内容结构断言 + 2 条静态断言 |

**红线兼容性**：未新增任何权限、依赖、网络调用或支付路径。
`verifyOffline` 反而把「零联网」的守门范围扩大了；release 签名不涉及任何数据外发。

---

## 二、逐项修复清单

| 编号 | 问题（v1.0 / P0 遗留） | 修复 |
|---|---|---|
| P1-01 | `assembleRelease` 完全没有 `signingConfigs`，产出 `app-release-unsigned.apk`，装不上也上不了架 | `app/build.gradle.kts` 新增 `fortressRelease` 签名配置，材料只来自环境变量或 gitignore 的 `keystore.properties`；新增 `assertReleaseSigning` 门禁，材料缺失时**直接 fail**，不再悄悄产出废包 |
| P1-02 | `versionCode/versionName` 硬编码在构建脚本里，CI 无法递增 | 外置到 `gradle.properties`（`fortresslife.versionCode/versionName`），支持 `-P` 覆盖 |
| P1-03 | `verifyOffline` 只扫 `src/main/java` 的 `import xxx`，只挂 `preBuild`；全限定名调用、构建脚本坐标、assets URL、`./gradlew test` 全部绕过 | 重写网关：扫 `src/`（含 test/debug）、`assets`、构建脚本与版本目录；按 token 匹配而非只匹配 import；新增**依赖白名单 diff**；同时挂 `preBuild` 与 `check` |
| P1-04 | 工程方案 1.5「依赖白名单 CI 校验」只存在于文档 | 网关提取 `module = "group:artifact"` 与 `implementation("group:artifact...")` 坐标，只允许 `androidx.` / `org.jetbrains.kotlinx:` / `junit:` / `com.google.truth:` / `org.robolectric:` 前缀（现有 23 个坐标全部合规） |
| P1-05 | 项目完全没有 CI，文档里承诺的 detekt / grep 双拦截无承载 | 新增 `.github/workflows/android.yml`：verify job 跑网关 + 单测 + Lint + Debug 构建并上传报告与 APK；release job 仅 `workflow_dispatch` 手动触发，从 secrets 还原 jks 到 runner 临时目录 |
| P1-06 | `isShrinkResources = true` 下，`Art.kt` 用 `getIdentifier` 动态查找的插图可能被当作未使用资源剔除，「放 PNG 即自动替换」在 release 包静默失效 | 新增 `res/raw/keep.xml` 显式保留 `zone_* / event_* / skin_* / fortress_home_bg / app_icon` |
| P1-07 | `proguard-rules.pro` 只 keep `data.model.**`，`data.content.**`（ContentBundle / 建议规则）依赖 consumer rules 兜底，release 有静默变空风险 | 补齐 `data.content.**` 的 serializer / Companion / 枚举 keep |
| P1-08 | `resourceConfigurations` 被注释掉，androidx 全语言资源打进包；`tools:targetApi="34"` 与 targetSdk 35 不一致 | 启用 `resConfigs("zh")` 瘦身；Manifest 改 `tools:targetApi="35"` |
| P1-09 | 工程方案附录 D 承诺的 `ContentSchemaTest` 从未存在，`[[MANUAL:` 槽位无 CI 防线 | 新增 9 条断言：槽位残留、URL、商业/药剂字段、空串与超长、命名规范、插图资源名、数值范围、冷却与规则字段、顶层段落 |
| P1-10 | `BackupManager.suggestedFileName` / `PdfExporter.writePaperTemplate` / `UiState.today` 用 `LocalDate.now()`，与游戏时钟两套口径 | 两处默认参数改为**必填调用方传游戏逻辑日**；`UiState.today` 改为 loading 占位值，bootstrap 后由可信时钟覆盖；`RedLineStaticTest` 扫描面扩到整个 `data/` 与 `GameViewModel.kt` |
| P1-11 | 私钥一旦误提交无从拦截 | `.gitignore` 忽略 `keystore.properties` / `*.jks`；新增静态断言校验构建脚本不含明文口令且签名走 `System.getenv` |

---

## 三、新增 / 修改文件

**新增**
```
.github/workflows/android.yml                         CI（verify + 手动 release）
.gitignore                                           私钥与构建产物排除
keystore.properties.example                          签名配置模板（无任何真实口令）
app/src/main/res/raw/keep.xml                        动态插图资源保护
app/src/test/java/.../ContentSchemaTest.kt           9 条内容结构断言
```

**修改**：`app/build.gradle.kts`（重写网关 + 签名 + 版本）、`gradle.properties`、
`app/proguard-rules.pro`、`app/src/main/AndroidManifest.xml`、
`data/BackupManager.kt`、`data/PdfExporter.kt`、`ui/GameViewModel.kt`、
`RedLineStaticTest.kt`（+3 条断言）、`README.md`、`00_请先读我.txt`。

---

## 四、release 签名怎么用（重要）

**本机**
```bash
cd FortressLife/02_Source/fortresslife

# 1) 生成密钥（只做一次，jks 与口令务必离线备份，丢了无法升级已有安装）
keytool -genkeypair -v -keystore fortresslife.jks \
  -keyalg RSA -keysize 2048 -validity 10000 -alias fortresslife

# 2) 复制模板并填写（keystore.properties 已被 gitignore）
cp keystore.properties.example keystore.properties

# 3) 打 release 包
./gradlew :app:assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

**或完全用环境变量**（推荐 CI）
```
FORTRESSLIFE_KEYSTORE=/path/to/fortresslife.jks
FORTRESSLIFE_KEYSTORE_PASSWORD=...
FORTRESSLIFE_KEY_ALIAS=fortresslife
FORTRESSLIFE_KEY_PASSWORD=...
```

**CI 手动发布**：在 GitHub 仓库 Settings → Secrets 配置
`FORTRESSLIFE_KEYSTORE_BASE64`（`base64 -w0 fortresslife.jks` 的输出）、
`FORTRESSLIFE_KEYSTORE_PASSWORD`、`FORTRESSLIFE_KEY_ALIAS`、
`FORTRESSLIFE_KEY_PASSWORD`，然后 Actions → `FortressLife CI` → Run workflow
（选 `workflow_dispatch`）。密钥只在 runner 临时目录还原，不写入仓库、不打印。

> 未配置任何签名材料时执行 `assembleRelease` 会**明确报错**，这是刻意设计：
> 宁可构建失败，也不再产出一个看似成功、实际装不上的 unsigned 包。

---

## 五、CI 与红线网关

`verify` job（每次 push / PR）：
`verifyOffline` → `testDebugUnitTest` → `lintDebug` → `assembleDebug`，
并上传测试报告与 Debug APK 为 artifact。

`verifyOffline` 现在检查四件事：
1. Manifest 不含 `INTERNET` / `ACCESS_NETWORK_STATE` / `ACCESS_WIFI_STATE`；
2. `src/` 下 Kotlin/Java 不含被禁 SDK token（含全限定名调用），红线测试文件自身跳过以免自锁；
3. `src/` 下 Kotlin/Java/JSON 不含 `http(s)://` 字面量（XML 的 Android 命名空间不算）；
4. 版本目录与构建脚本里的依赖坐标全部落在白名单前缀内。

它同时挂在 `preBuild` 与 `check`，所以 `./gradlew test`、`lint`、CI 都拦得住。

---

## 六、静态自检结果（本机无法编译，见下节）

| 检查 | 结果 |
|---|---|
| `content.json` 结构 / 12 条建议规则锚点 | 通过，锚点全部命中知识库 |
| 全部 `.kt` 括号平衡、重复 import | 通过 |
| 依赖白名单正则模拟（4 个构建文件，23 个坐标） | 通过，0 违规 |
| `verifyOffline` 全文模拟（banned token / URL） | 通过，0 命中 |
| 业务层系统时钟扫描（domain + data + GameViewModel） | 通过，0 命中 |
| `ContentSchemaTest` 断言前提逐项复核 | 全部成立（无槽位/无 URL/无空串/数值在范围内） |
| 当前 `@Test` 总数 | **145**（P0 后 134 + ContentSchemaTest 9 + RedLineStaticTest 2） |

---

## 七、如实说明的限制与遗留

1. **本批交付时本机仍没有 JDK / Android SDK / Gradle**。
   > 后续已补齐便携工具链：debug APK 编译通过、148 条测试全绿、`verifyOffline` 网关实跑通过，
   > 见 `FortressLife_v2.0_打包验收报告.md`。
   > **release 包仍未实际产出**（需要签名材料），CI workflow 也尚未在真实仓库跑过；
   > `01_APK/app-debug.apk` 仍保留为 v1.0 基线。
2. `resourceConfigurations.addAll(listOf("zh"))`、`signingConfigs.create(...)`、
   `tasks.matching { }.configureEach { }` 这些 AGP 8.7 Kotlin DSL 写法按官方 API 编写，
   但**未经本机 Gradle 实跑**，若版本差异报错，按 Gradle 提示微调即可。
3. `packaging.excludes` 仍排除 `/META-INF/LICENSE*`。这在合规上有讨论空间
   （会移除依赖许可证文本），本批未改以免引入重复文件导致构建失败，**上架前请法务确认**。
4. UI 屏幕层的 `LocalDate.now()` / `YearMonth.now()` 已由 **P2** 全部收敛到
   `LocalGameToday`（见 `FortressLife_v2.0_P2_界面与无障碍.md`），P2 同时补了
   TalkBack 语义、44dp 热区、动态字体与 `rememberSaveable` 表单状态。
5. **P3 候选**：深色模式与横屏/平板适配、截图测试 golden 基线、
   ViewModel 读-改-写串行化、维稳时代季度评估、玩法与内容深化、上架元数据与提审清单。

---

## 八、验收命令

```bash
cd FortressLife/02_Source/fortresslife
./gradlew :app:verifyOffline                 # 红线网关
./gradlew :app:testDebugUnitTest            # 145 条（含 21 条截图产出）
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease             # 需先配签名；未配应明确失败
./gradlew :app:check                       # 应触发网关（验证挂点）
```
