# 美术资源准备说明（res_readme）

本项目**不依赖任何二进制图片**：v2.0 B4 起内置 6 张纯文本矢量插画
（`app/src/main/res/drawable-nodpi/zone_*.xml`），分别对应六个堡垒分区。
只有事件插图与首页背景仍由 Compose Canvas 画几何占位图。
你按本文命名把透明 PNG / WebP 放进 `app/src/main/res/drawable-nodpi/`，**不改一行代码**，App 下次启动就会自动替换成图片。

实现位置：`ui/art/Art.kt` 的 `ArtSlots` —— 它用资源名反射查找 drawable，找不到就回落到 Canvas 占位。

---

## 一、命名即生效的规则

| 项 | 规则 |
|---|---|
| 目录 | `app/src/main/res/drawable-nodpi/`（不随密度缩放，一张图通吃） |
| 文件名 | 只能小写字母、数字、下划线，**不要带中文、空格、括号** |
| 格式 | PNG（透明背景）或 WebP（质量 80，体积更小） |
| 尺寸 | 分区插图 512×512，事件插图 1024×576（16:9），首页背景 1440×900 |
| 体积 | 单张 ≤ 200 KB，全套 ≤ 8 MB（APK 体积会直接叠加） |
| 版权 | 只用可商用/CC0 素材（Pexels、Unsplash、Pixabay、OpenGameArt），保留授权截图 |

> 注意：drawable-nodpi 里同名文件会**覆盖**代码占位图。想恢复占位图，删掉文件即可。

---

## 二、分区插图（18 张，P0 必做）

六个分区各有绿/黄/红三种状态。三张图建议保持同一构图，只改灯光、裂纹、色调——
这样状态切换时不会「跳形」，玩家能感知到「同一个房间变差了」。

路径统一：`app/src/main/res/drawable-nodpi/`

| 文件名 | 分区 | 状态 | 搜索关键词（可直接粘到图库） |
|---|---|---|---|
| `zone_sleep_green.png` | 睡眠中枢 | 绿灯 | 简约手绘 塔楼 夜晚 暖光 扁平插画 |
| `zone_sleep_yellow.png` | 睡眠中枢 | 黄灯 | 简约手绘 塔楼 昏暗 窗户 微光 插画 |
| `zone_sleep_red.png` | 睡眠中枢 | 红灯 | 手绘 塔楼 深夜 红灯 警戒 插画 |
| `zone_strength_green.png` | 肌力库房 | 绿灯 | 简约手绘 石柱 横梁 仓库 扁平插画 |
| `zone_strength_yellow.png` | 肌力库房 | 黄灯 | 手绘 石柱 裂痕 仓库 插画 |
| `zone_strength_red.png` | 肌力库房 | 红灯 | 手绘 断裂 石柱 废墟 插画 |
| `zone_nutrition_green.png` | 营养食堂 | 绿灯 | 手绘 食堂 灶台 炊烟 温暖 插画 |
| `zone_nutrition_yellow.png` | 营养食堂 | 黄灯 | 手绘 空荡 厨房 冷灶 插画 |
| `zone_nutrition_red.png` | 营养食堂 | 红灯 | 手绘 废弃 厨房 破败 插画 |
| `zone_surface_green.png` | 体表防线 | 绿灯 | 简约 盾牌 屏障 扁平 插画 |
| `zone_surface_yellow.png` | 体表防线 | 黄灯 | 手绘 盾牌 裂纹 插画 |
| `zone_surface_red.png` | 体表防线 | 红灯 | 手绘 破碎 盾牌 插画 |
| `zone_mental_green.png` | 精神中枢 | 绿灯 | 简约手绘 灯塔 暖光 扁平插画 |
| `zone_mental_yellow.png` | 精神中枢 | 黄灯 | 手绘 灯塔 雾 微光 插画 |
| `zone_mental_red.png` | 精神中枢 | 红灯 | 手绘 灯塔 风暴 红光 插画 |
| `zone_posture_green.png` | 体态骨架 | 绿灯 | 简约 骨骼 支架 扁平 插画 |
| `zone_posture_yellow.png` | 体态骨架 | 黄灯 | 手绘 倾斜 骨架 支架 插画 |
| `zone_posture_red.png` | 体态骨架 | 红灯 | 手绘 断裂 骨骼 支架 插画 |

> 代码里的槽位名由 `ArtSlots.zone(zone, state)` 生成：
> `zone_` + `sleep|strength|nutrition|surface|mental|posture` + `_green|_yellow|_red`。
> **精神中枢是 `mental` 而不是 `mind`**，这是为了对齐产品文档里的命名，别写错。

---

## 三、事件插图（10 张，P1）

路径同上。建议 1024×576，构图留出中间区域（弹窗顶部会裁切为 16:9 横幅）。

| 文件名 | 事件 | 搜索关键词 |
|---|---|---|
| `event_exam_night.png` | 期末备考之夜 | 深夜 书桌 台灯 笔记 手绘插画 |
| `event_dinner_invite.png` | 朋友聚餐邀约 | 火锅 聚餐 朋友 手绘插画 |
| `event_joint_pain.png` | 训练后的刺痛 | 膝盖 护具 运动 手绘插画 |
| `event_overtime.png` | 连续第三周加班 | 夜晚 办公室 加班 手绘插画 |
| `event_acne.png` | 脸上突然爆了一片 | 镜子 护肤 手绘插画 |
| `event_sitting.png` | 一坐就是一整天 | 久坐 办公桌 电脑 手绘插画 |
| `event_supplement_pitch.png` | 健身房门口的推销 | 蛋白粉 补剂 健身房 插画 |
| `event_short_video.png` | 凌晨一点的短视频 | 深夜 手机 蓝光 床 插画 |
| `event_skipped_week.png` | 断签的第七天 | 空白 日历 手绘插画 |
| `event_photo_compare.png` | 翻到三个月前的照片 | 相册 照片 回忆 插画 |

槽位名 = `content.json` 里事件对象的 `illustration` 字段，改字段即可换图。

---

## 四、可选素材（P2，不影响运行）

| 文件名 | 用途 | 搜索关键词 |
|---|---|---|
| `fortress_home_bg.png` | 首页背景（当前未强制引用，可在 HomeScreen 里加一层 Image） | 手绘 堡垒 建筑 全景 柔和配色 |
| `level_1.png` ~ `level_6.png` | 关卡详情插图（当前用分区图代替） | 手绘 关卡 场景 插画 |
| `skin_dawn.png` / `skin_moss.png` / `skin_ember.png` / `skin_night.png` / `skin_paper.png` | 皮肤预览图（当前用配色渲染） | 堡垒 建筑 配色 变体 插画 |

---

## 五、App 图标（P0）

当前是纯矢量自适应图标，已可正常显示。若要换成插画：

1. 准备 432×432 PNG（前景透明，主体占中间 66%）；
2. 覆盖 `app/src/main/res/drawable/ic_launcher_foreground.xml` 不方便，改为：
   - 把 PNG 放到 `app/src/main/res/drawable-nodpi/ic_launcher_foreground.png`；
   - 修改 `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` 的 `android:drawable="@drawable/ic_launcher_foreground"` 保持不变（同名 PNG 会覆盖 XML？不会）。
   - 更稳妥：新增 `mipmap-hdpi/ic_launcher.png` 等五套密度图，并把 Manifest 的 `android:icon` 指向它。
3. 搜索关键词：`堡垒 简约 扁平 蓝绿 健康 手绘 图标`。

---

## 六、音效（可选，当前未接入）

项目没有 `res/raw` 音频，也没有音频播放代码。若后续要加：

| 文件名 | 场景 | 说明 |
|---|---|---|
| `sfx_tap.ogg` | 勾选任务 | ≤ 30 KB，短促木质点击 |
| `sfx_level_pass.ogg` | 关卡通关 | ≤ 60 KB，温和上扬 |
| `sfx_red_alert.ogg` | 红灯触发 | ≤ 60 KB，低频提示，**不要用刺耳警报** |

接音效时必须遵守：无网络加载、随包内置、可在设置里关闭。

---

## 七、内容文本在哪

| 类型 | 位置 | 说明 |
|---|---|---|
| 短文案 / 弹窗文案 | `app/src/main/res/values/strings.xml` | 时间篡改、红灯确认、备份横幅等硬性文案 |
| 任务 / 事件 / 关卡 / 成就 / 知识库 | `app/src/main/assets/content/content.json` | 47 条知识库、14 个任务、10 个事件、6 关、12 个成就、7 个训练动作 |
| 长篇叙事 | 同上，`narrative` / `passNarrative` / `narrative` 字段 | 改 JSON 即改文案，无需重新编译代码（但要重新打包 APK） |

改完 JSON 后建议跑一次：

```bash
./gradlew :app:testDebugUnitTest --tests "com.fortresslife.foundlife.ContentIntegrityTest"
```

它会校验：锚点是否都能命中、基础任务数是否等于 6、事件选项是否都能解析、成就是否出现完美主义条件。

---

## 八、验收清单

- [ ] 18 张分区图齐备，三态构图一致
- [ ] 10 张事件图齐备，主体在画面中间 60% 区域内
- [ ] 所有图片为透明背景，无白底方块
- [ ] 单张 ≤ 200 KB，全套 ≤ 8 MB
- [ ] 文件名为纯小写 + 下划线，无中文
- [ ] 已保留素材授权凭证（CC0 / 商用许可截图）
- [ ] 安装后首页六个分区显示的是插画而不是几何占位图
- [ ] 三态切换时图片正确变化（可导入测试存档修改 erosion 验证）


---

## 三、v2.0 B4 内置的矢量插画

| 文件 | 分区 | 主题 |
|---|---|---|
| `zone_sleep.xml` | 睡眠中枢 | 月牙与星点 |
| `zone_strength.xml` | 肌力库房 | 杠铃与配重 |
| `zone_nutrition.xml` | 营养食堂 | 餐碗与蒸汽 |
| `zone_surface.xml` | 体表防线 | 盾牌 |
| `zone_mental.xml` | 精神中枢 | 脑纹与中线 |
| `zone_posture.xml` | 体态骨架 | 脊柱与横梁 |

统一构图：暖纸圆盘 + 内圈细线 + 墨线主题符号 + 暖金基座线；
配色取自 `FortressPalette`，单文件约 1.5–2.2 KB，全套 < 12 KB。

**状态如何表达**：`Art.kt` 先找 `zone_<key>_<state>.xml`（状态专属图），
找不到就回落到上表的 `zone_<key>.xml`（分区基图），最后才画 Canvas。
内置图走基图分支，绿/黄/红由卡片上的 `StatePill`、侵蚀条与 ●▲■ 形状符号表达，
符合「状态不靠颜色单通道」的红线。

想做状态差异：按上表同名加 `zone_sleep_green.xml` / `_yellow.xml` / `_red.xml` 即可，
无需改代码。想换风格：直接替换同名 XML 或放同名 PNG（PNG 优先级由资源编译决定）。

矢量插画不消耗生图额度、可版本控制、离线可用，也不增加 APK 体积。
