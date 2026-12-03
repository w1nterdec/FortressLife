package com.fortresslife.foundlife.ui.components.forest

/**
 * 森林组件的 UI 只读视图模型。
 *
 * 这些类型只在渲染层存在，不写回 `GameSave`，不参与任何业务计算。
 * `LedgerRow` / `LedgerItem` 对应 Q4「按逻辑日聚合的真实留痕」；
 * `TaskItemView` 供 `ForestTreeSheet` 展示该分区的任务；
 * `Confidence` 供 `AdviceCard` 映射三色可信度胶囊。
 */
data class LedgerRow(
    val logicalDate: String,
    val stonesEarned: Int,
    val items: List<LedgerItem>,
)

data class LedgerItem(
    val title: String,
    val zoneCn: String,
    val erosionDelta: Int,
    val backfilled: Boolean,
)

data class TaskItemView(
    val title: String,
    val done: Boolean,
    val tierLabel: String,
)

enum class Confidence { HIGH, MEDIUM, LOW }
