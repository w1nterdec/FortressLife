# 筑基人生 FortressLife

> **v2.0 提示**：以下内容描述的是 v1.0 基线。`02_Source/fortresslife` 已升级到
> v2.0 第一批（P0：核心正确性与红线加固）。本页的页面数、测试数、已实现清单
> 均以 v1.0 为准；最新状态请读 `FortressLife_v2.0_P0_变更说明.md` 与工程内 README。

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

# 3. 跑测试（85 条，含 Robolectric 启动冒烟与 21 张页面截图）
./gradlew :app:testDebugUnitTest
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
│   ├── engine/                 侵蚀、红灯、关卡、事件、检修、训练、结算、成就
│   └── economy/EconomyEngine.kt 皮肤购买（刻意不 import 任何侵蚀类型）
└── ui/
    ├── GameViewModel.kt        唯一状态与动作入口
    ├── art/Art.kt              插图占位系统（有同名 drawable 就自动替换）
    ├── components/             通用组件 + 三种强制弹窗
    ├── screens/                12 个页面
    └── nav/FortressNav.kt      路由与模态仲裁（红灯 > 时间 > 事件）
```

---

## 三、已实现

- 12 个页面：启动、引导、首页、分区详情、今日任务、日历、检修问卷、检修报告、训练、关卡列表、关卡详情、知识库/故事集/装饰/设置
- 6 个业务引擎：侵蚀（唯一写入口）、红灯状态机、关卡达成率、事件权重随机、检修建议（≤2 条）、训练趋势
- 时间防篡改：`drift = Δwall − Δelapsed`，回拨/前跳冻结进度但不封锁 App，时区变更豁免
- 存档：原子写 + CRC 诊断 + 备份回退 + SAF 导入导出 + 8MB 上限
- PDF：检修报告（含中文折行、分页、免责声明）+ 纸质打卡模板
- 85 条单元测试：时间 12、侵蚀 14、红灯 11、结算 4、内容完整性 11、红线静态 7、启动冒烟 4、页面截图 22
- 截图测试产物在 `screenshots/`，`./gradlew :app:testDebugUnitTest -PshotDir=./screenshots` 可重新生成

---

## 四、红线与工程化保障

| 红线 | 保障方式 |
|---|---|
| 无网络 | Manifest 不声明 `INTERNET`；`verifyOffline` 构建任务扫描依赖与 URL 字面量；`RedLineStaticTest` 再扫一遍 |
| 基石不降侵蚀 | `EconomyEngine` 不 import 任何 `Erosion*`；红灯期 `TASK_*` 增量恒为 0（引擎内硬编码） |
| 打卡不解除红灯 | `RedLightMachine.tryClear` 只读「已就医 + 72h」，不读任何打卡数据 |
| 无完美主义成就 | `ContentIntegrityTest` 断言不存在 STREAK/PERFECT/ZERO_EROSION 条件 |
| 不编造手册说法 | 每条建议带 `manualAnchor`，`ContentIntegrityTest` 断言锚点必须能命中知识库；违禁词扫描 |

---

## 五、还没做的（交付时请知悉）

1. **没有一张二进制插图**。全部由 Canvas 画几何占位。按 `res_readme.md` 命名放图即自动替换。
2. **没有音效**。`res/raw` 为空，也没有音频播放代码。
3. **没在真机跑过**。沙箱无 Android 设备，仅完成编译 + JVM/Robolectric 测试。
   PDF 的中文字体渲染、SAF 文件选择器、edge-to-edge 安全区必须真机确认。
4. 关卡结算、事件触发这类需要真实时间流逝的路径，建议按 `test_checklist.md` 第 0.3/0.4 节构造存档验证。

---

## 六、许可

代码为项目自带产出。图片素材需你自行获取并确认授权（建议 CC0）。
文本内容基于《男性长期保养手册·20岁版》，不构成医疗建议。
