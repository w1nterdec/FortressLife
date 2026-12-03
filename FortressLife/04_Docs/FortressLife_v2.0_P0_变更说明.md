# 筑基人生 FortressLife v2.0 — 第一批（P0：核心正确性与红线加固）

> 基线：`FortressLife_v1.0.zip`。本批**原地升级** `02_Source/fortresslife` 工程，
> 未改动 `01_APK/app-debug.apk`（它仍是 v1.0 的构建产物，**不代表本批代码**）。
> 版本号已升为 `versionCode = 2 / versionName = "2.0.0"`。

---

## 一、本批目标

把 v1.0 审计中「会真实损害用户数据或破坏产品核心承诺」的问题修掉，并把
五条红线的保障从「靠人工核对」升级为「CI 强制断言」。分为三个可独立验收的模块：

| 模块 | 内容 | 验收方式 |
|---|---|---|
| 时间可信 | 时间防篡改的三条绕过路径、时钟双口径、冻结死字段 | `ClockGuardV2Test` / `GameClockTest` / `ClockGuardTest` |
| 数据可信 | schema v2 迁移、三代备份、tmp 断电恢复、拒绝未来版本 | `SaveMigrationTest` / `SaveStoreBackupTest` |
| 红线可验证 | 建议规则数据驱动 + 锚点 CI、成就条件同源、经济幂等、静态扫描扩面 | `ContentIntegrityTest` / `RedLineStaticTest` / `ReviewEngineTest` / `StoneLedgerTest` / `EngineRegressionTest` |

**红线兼容性**：本批未新增任何权限、依赖、网络调用或支付路径。
`EconomyEngine` / `StoneLedger` 仍不 import 任何侵蚀类型；`tryClearRed` 仍只读
「已就医 + 72h」；成就条件常量集仍无任何 STREAK / PERFECT 类条件。

---

## 二、逐项修复清单

| 编号 | 问题（v1.0） | 修复 | 回归用例 |
|---|---|---|---|
| P0-01 | 改系统时间到未来 + 重启设备 → `ClockGuard.kt:85` `rebooted -> null` 无条件放过，一次跳完所有关卡 | 重启分支改为「相对历史最大值的跨度」判定，单次最多追赶 24h，超出记为 FORWARD 且游戏时间不跟随 | `ClockGuardV2Test.改时间到未来三十天并重启设备不再跳关` |
| P0-02 | `GameClock.kt:23` 用系统墙钟播种 + `refresh` 只增不减 → 守卫冻结时 `now()` 仍返回未来时间，污染导出/PDF/清档 | 未 refresh 前不提供有效时间；`refresh` 直接采用 `effectiveNowMillis`；`bootstrap` 改为先 refresh 再建档 | `GameClockTest.冷启动系统时间在未来时now与守卫结论一致` |
| P0-03 | 时区豁免基于「改时区会改变 epoch millis」的错误假设，可被「改时区 + 等量改墙钟」配平绕过 | 豁免条件改为「时区变了且墙钟几乎没动」 | `ClockGuardV2Test.改时区加等量改墙钟不能配平豁免` |
| P0-04 | `frozen` / `isFrozen` 是死字段，冻结期照常跑结算与关卡推进 | `bootstrap` / `onResume` 在 `isFrozen` 时跳过 settle 与 level refresh | 人工：`test_checklist` E-02 / E-04 |
| P0-05 | 正常分支 `maxOf(maxWallSeen, wall)` 会在前跳后的下一次 onResume 偷偷追上未来墙钟 | 增加**推进速率上限**：每次最多按真实 `elapsedRealtime` 流逝量推进 | `ClockGuardV2Test.重启追赶后下一次刷新不会偷偷跟随未来墙钟` |
| P0-06 | 离开红灯只清 `followUpDays`，漏清 `followUpRounds` → 第二次红灯永久关闭医嘱通道 | `ErosionEngine` leavingRed 一并归零 | `EngineRegressionTest.红灯解除后医嘱轮次与天数一并归零` |
| P0-07 | 事后开启应急模式可追溯改写历史日达成率与漏做判定（不改时间即可刷通关） | `LevelEngine.buildCycles` / `SettlementEngine` 改用当日落库的 `mode` 与 `baselineRequired` 快照 | `EngineRegressionTest.buildCycles使用当日落库快照…`、`结算使用历史日的模式快照` |
| P0-08 | 训练锐痛 opId 用基于 now 的随机 id → 反复勾可无限 +9 侵蚀刷红灯 | 改为按逻辑日去重的稳定 opId | `EngineRegressionTest.同一天反复记录关节锐痛不会无限累加侵蚀` |
| P0-09 | `ExerciseSet.volume` 已含 `sets`，趋势判定又乘一次 → 改组数时容量被平方，误判进步/退步 | 统一用 `volume` | `EngineRegressionTest.训练容量按真实volume比较不被组数平方放大` |
| P0-10 | `seedKey` 只写不读 + `Random.Default` → 概率未命中时重进 App 可反复重掷刷事件 | 默认改用 `saveId:逻辑日` 派生的确定性随机源，测试仍可注入 `Random` | `EngineRegressionTest.同一存档同一天的事件抽取结果可复现` |
| P0-11 | `EventDef.minGapDays` 是死字段，所有事件统一 21 天冷却 | 按每个模板自己的 `minGapDays` 过滤 | `EngineRegressionTest.事件冷却按模板各自的minGapDays生效` |
| P0-12 | `chooseEvent` 返回 null 时直接 return，而 `EventDialog.onFinished` 是空实现 → 弹窗永久卡死 | 失效事件自动 dismiss 并提示 | 人工：构造损坏存档点选事件 |
| P0-13 | 取消再勾任务 / 重复提交问卷可重复领基石；钱包写入分散在 3 处 | 新增 `StoneLedger` 统一账本，`GameSave.stoneGrants` 持久化，所有发放走稳定 opId | `StoneLedgerTest`、`EngineRegressionTest.取消再勾选任务不会重复发放基石`、`ReviewEngineTest.同一周期重复提交不再重复发放基石` |
| P0-14 | 检修下调侵蚀的 opId 含随机 reportId → 重复提交可反复 -3 把侵蚀刷到 0 | 改为 `review:类型:周期:分区` 稳定键 | `ReviewEngineTest.同一周期重复提交不再重复下调侵蚀` |
| P0-15 | `stories` 无上限，长期用会撑爆 8MB 备份上限导致导出失败 | `Balance.MAX_STORIES = 400`，6 处追加点统一 `takeLast` | `EngineRegressionTest.故事集不会无限增长` |
| P0-16 | 检修建议 12 条规则硬编码，`manualAnchor` 无人校验（五条红线里保障最弱的一条） | `content.json` 新增 `suggestionRules`（12 条，含 MEDICAL / KEEP 角色），`ReviewEngine` 改为数据驱动；CI 强制断言每条 anchor 命中知识库 | `ContentIntegrityTest.每条检修建议的锚点都能命中知识库` |
| P0-17 | 红旗时给 2 条建议（与「1 条 + 就医提示」的设计不符），且就医规则挤掉睡眠建议 | 红旗只保留 1 条就医引导 | `ReviewEngineTest.命中红旗时只保留一条就医引导` |
| P0-18 | 成就 `condition` 是死字段，改 `evaluate()` 加 streak 而 JSON 不变时静态测试发现不了 | 新增 `AchievementConditions` 作为引擎与内容包的共同真相，CI 断言两者集合完全一致并同时扫完美主义词 | `ContentIntegrityTest.成就条件与引擎常量集合完全一致` |
| P0-19 | `schemaVersion` 只写不读；改字段即静默丢档；只有 1 代备份；tmp 残留无条件删除 | `SaveMigration`（v1→v2 含基石账本基线重建）、拒绝未来版本、三代轮转、tmp 优先恢复、迁移后原子回写 | `SaveMigrationTest`（6 条）、`SaveStoreBackupTest`（4 条） |
| P0-20 | `savedAt` 与部分 UI 用系统墙钟，时间篡改时出现两套日期 | 存档层改注入可信游戏时钟；UI 层剩余 12 处留待下一批 | `SaveStoreBackupTest` 间接覆盖 |

另外顺手修了：`LevelEngine` 的 `startDate` 解析保护（坏存档不再启动即崩）、
`SettlementEngine` 漏做阈值提取为 `Balance.SETTLEMENT_PASS_RATE`、
`EventEngine.eligibleTemplates` 的坏日期解析保护。

---

## 三、新增 / 修改的文件

**新增（源码）**
```
domain/economy/StoneLedger.kt            统一基石发放账本（幂等）
domain/engine/AchievementConditions.kt   成就条件唯一真相
data/SaveMigration.kt                    schema 迁移（纯 JVM，可单测）
```

**新增（测试，共 42 条）**
```
core/time/ClockGuardV2Test.kt            7 条：重启/时区/速率攻击
core/time/GameClockTest.kt              3 条：冷启动播种
domain/economy/StoneLedgerTest.kt       5 条：幂等与容量
domain/engine/ReviewEngineTest.kt       7 条：锚点/条数/红旗/重复提交
domain/engine/EngineRegressionTest.kt  10 条：M2/M4/M7/M8/M3/M10/L3/M5
data/SaveMigrationTest.kt              6 条：v1→v2、未来版本拒绝、账本回填
data/SaveStoreBackupTest.kt            4 条：三代轮转、损坏回退、tmp 恢复
```
另在 `ContentIntegrityTest` 新增 4 条、`RedLineStaticTest` 新增 4 条断言，
并**修正** `ClockGuardTest` 的「跨时区东移」用例（原用例把 wall 也加了 1 小时，
与 `System.currentTimeMillis()` 的真实行为不符，掩盖了豁免条件的错误）。

**修改（源码）**：`ClockGuard.kt`（重写）、`GameClock.kt`、`GameModels.kt`、
`SaveStore.kt`（重写）、`FortressApp.kt`、`GameViewModel.kt`、
`ContentModels.kt`、`content.json`、`ReviewEngine.kt`（重写）、
`TaskEngine.kt`、`LevelEngine.kt`、`SettlementEngine.kt`、`TrainingEngine.kt`、
`AchievementEngine.kt`、`EventEngine.kt`、`ErosionEngine.kt`、`app/build.gradle.kts`。

---

## 四、schema v2 迁移说明

- `Balance.SCHEMA_VERSION: 1 → 2`，`GameSave` 新增 `stoneGrants: List<String>`（默认空）。
- 读档与 SAF 导入统一走 `SaveMigration.decode()`：
  - 声明版本 **> 2**：明确报错「请升级 App 后再导入，不要覆盖原文件」，不再静默进损坏页；
  - 声明版本 **= 1**：补 `schemaVersion=2`、写一条 `MIGRATION` 审计，并**从历史打卡明细与报告列表重建基石发放幂等账本**（否则老用户升级后重复打卡会再拿一次基石），随后原子回写；
  - 迁移只发生一次，回写后 CRC 重新计算。
- `save.bak` 升级为 `save.bak.1/.2/.3` 三代轮转，旧 `save.bak` 仍可被读取（向下兼容）。
- **CRC 仍只作诊断、不拒读**：项目官方允许手改导出 JSON 来构造测试数据
  （`test_checklist` 0.3 / 0.4）。改 CRC 语义会自断回归路径。现在结果通过
  `LoadResult.checksumMismatch` 暴露，不再只是一行日志。

---

## 五、如实说明的能力边界

1. **没有网络校时源**（红线禁止联网）。设备关机期间真实流逝了多久，与「用户把时间改到未来」
   在信息论上不可区分。因此重启后的追赶设有 `maxRebootAdvanceMillis = 24h` 上界：
   - 攻击从「一次跳 30 天」降为「一次最多推进 1 天，且必须真实重启设备」；
   - 副作用：长期不打开 App 且期间重启过的用户，游戏时间会落后于真实时间，
     需要几次打开逐步追平，期间可能看到一次「时间校验提醒」。
   这是**保守取舍，不是完美防护**。若产品侧更看重「长期不用也不落后」，
   可把该常量调大，但放宽即等价于放宽攻击上限，需要产品决策。
2. **本批交付时本机没有 JDK / Android SDK / Gradle**，当时只做了静态自检
   （JSON 有效性、锚点、括号平衡、重复 import、红线文本扫描）。
   > 后续已补齐便携工具链并完成真实编译、打包与 148 条测试，见
   > `FortressLife_v2.0_打包验收报告.md`。**真机验证仍未覆盖**。
3. `01_APK/app-debug.apk` 仍是 v1.0 产物，**不能用来验收本批**。
4. 下一批之前的已知遗留：`assembleRelease` 仍无 `signingConfigs`（产出 unsigned 包）；
   21 个截图测试仍无断言；UI 层仍有 12 处 `LocalDate.now()`；
   无障碍 / 深色 / 动态字体 / `rememberSaveable` 尚未实现；
   `GameViewModel` 读-改-写未用 Mutex 串行化；维稳时代季度评估仍是空壳。

---

## 六、请在本地 / CI 上这样验收

```bash
cd FortressLife/02_Source/fortresslife
# 1) 配好 local.properties 的 sdk.dir（Android Studio 打开会自动生成）
# 2) 全量单测（含新增 42 条回归）
./gradlew :app:testDebugUnitTest          # Windows: gradlew.bat :app:testDebugUnitTest
# 3) 构建 debug 包
./gradlew :app:assembleDebug
# 4) 红线构建网关
./gradlew :app:preBuild
```

重点看 4 组结果：
- `ClockGuardV2Test` 全绿 ⇒ 三条时间绕过路径已堵；
- `SaveMigrationTest` + `SaveStoreBackupTest` 全绿 ⇒ 老档升级不丢数据；
- `ContentIntegrityTest` + `RedLineStaticTest` 全绿 ⇒ 红线由 CI 保障；
- `ReviewEngineTest` + `EngineRegressionTest` 全绿 ⇒ 经济与引擎逻辑不再可刷。

**真机回归建议**（JVM 测试覆盖不到）：
把 v1.0 的 `app-debug.apk` 装上并随便打几天卡 → 导出 JSON → 覆盖安装 v2.0
（注意 v1/v2 版本号不同但包名相同，可直接覆盖）→ 确认关卡进度、基石余额、
故事集都在，且重复勾历史任务不再加基石。

---

## 七、后续批次

- **P1（已完成）**：`release 签名配置 + CI`、红线构建网关、内容结构断言、
  业务层时间口径收口 → 见 `FortressLife_v2.0_P1_构建与发布可信.md`。
- **P2（已完成）**：UI 层时间口径收敛、TalkBack 语义 / 44dp 热区 / 动态字体、
  断链修复、`rememberSaveable` 状态保存 → 见 `FortressLife_v2.0_P2_界面与无障碍.md`。
- **P3 候选（待确认）**：`截图测试 golden 基线` → `深色 / 横屏 / 平板适配`
  → `维稳时代季度评估` → `ViewModel 读-改-写串行化` → `玩法与内容深化`
  → `上架元数据与提审清单`。
