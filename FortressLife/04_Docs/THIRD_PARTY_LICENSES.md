# 第三方资源许可证

本文件记录随 App 一起分发的第三方字体与图标资源。许可证全文存放在 `04_Docs/licenses/`，
**不要**把这些文本放进 `app/src/main/`（离线红线网关会扫描源码与资源目录）。

---

## 1. Noto Sans SC（正文与标题）

| 项 | 内容 |
|---|---|
| 字体 | Noto Sans SC Regular / Medium / Bold |
| 版权 | Copyright 2014-2021 Adobe (http://www.adobe.com/), with Reserved Font Name 'Source' |
| 许可证 | SIL Open Font License 1.1（OFL-1.1） |
| 许可证全文 | `04_Docs/licenses/OFL-NotoSansSC.txt` |
| 上游 | https://fonts.google.com/noto/specimen/Noto+Sans+SC |
| 分发文件 | `app/src/main/res/font/noto_sans_sc_regular.otf`<br>`app/src/main/res/font/noto_sans_sc_medium.otf`<br>`app/src/main/res/font/noto_sans_sc_bold.otf` |
| 修改说明 | 使用 fontTools 做字符子集化，只保留 App 内出现过的字符；未修改字形轮廓。保留 Reserved Font Name 之外的原有家族名。 |

OFL 允许将字体嵌入、打包与再分发，前提是随附本许可证、不得单独售卖字体，
且修改版不得使用保留字体名。子集文件保留 Noto Sans SC 家族名（保留名为 'Source'，不冲突）。

---

## 2. IBM Plex Mono（数字与数据标签）

| 项 | 内容 |
|---|---|
| 字体 | IBM Plex Mono Regular / SemiBold / Bold |
| 版权 | Copyright © 2017 IBM Corp. with Reserved Font Name "Plex" |
| 许可证 | SIL Open Font License 1.1（OFL-1.1） |
| 许可证全文 | `04_Docs/licenses/OFL-IBMPlexMono.txt` |
| 上游 | https://github.com/IBM/plex |
| 分发文件 | `app/src/main/res/font/ibm_plex_mono_regular.ttf`<br>`app/src/main/res/font/ibm_plex_mono_semibold.ttf`<br>`app/src/main/res/font/ibm_plex_mono_bold.ttf` |
| 修改说明 | 字符子集化，并把内部家族名改为 **Fortress Data Mono**、PostScript 名改为 **FortressDataMono**，以遵守 OFL 对保留名 "Plex" 的限制。 |

子集仅包含 ASCII、常用标点与 App 内数字/单位字符；界面中的中文由 Noto Sans SC 或系统 CJK 字体承担。

---

## 3. Material Icons（Android / Compose）

底部导航与通用图标通过 `androidx.compose.material:material-icons-extended` 使用 Google Material Icons。

| 项 | 内容 |
|---|---|
| 版权 | Copyright Google LLC |
| 许可证 | Apache License 2.0 |
| 上游 | https://fonts.google.com/icons |
| 使用方式 | 编译期依赖，未复制图标源文件到仓库；仅使用 Today / BarChart / Shield / MenuBook / Person / ArrowBack / Check 等基础图标。 |

后续若替换为 Lucide（ISC）或 Phosphor（MIT），需在本文件追加对应条目，
并把 SVG/路径来源与许可证一并记录。

---

## 4. AndroidX WorkManager / Glance（v3.0 Phase B 新增）

本地每日提醒与桌面小组件使用 AndroidX 官方库，编译期依赖、未复制源码或素材到仓库。

| 项 | WorkManager | Glance |
|---|---|---|
| 坐标 | `androidx.work:work-runtime-ktx:2.9.1` | `androidx.glance:glance-appwidget:1.1.1` |
| 版权 | Copyright The Android Open Source Project | Copyright The Android Open Source Project |
| 许可证 | Apache License 2.0 | Apache License 2.0 |
| 许可证全文 | https://www.apache.org/licenses/LICENSE-2.0 | https://www.apache.org/licenses/LICENSE-2.0 |
| 用途 | 每日 20:00 本地提醒（无网络、无精确闹钟） | 2×2 / 4×2 只读小组件 |

两者都通过 `verifyOffline` 的 `androidx.` 依赖前缀白名单，未放宽任何许可证或网络策略。

---

## 5. 插画与截图

- 分区插图（`zone_*`）与事件插图（`event_*`）在无同名 drawable 时由 `ui/art/Art.kt`
  用 Compose Canvas 绘制，属本项目原创代码，不包含第三方素材。
- 截图基线（`app/screenshots-v3/*.png`）为本地 Robolectric 渲染产物，仅用于设计评审，未随 APK 分发。