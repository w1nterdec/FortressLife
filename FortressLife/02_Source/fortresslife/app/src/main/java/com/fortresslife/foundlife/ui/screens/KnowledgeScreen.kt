package com.fortresslife.foundlife.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.content.KnowledgeEntry
import com.fortresslife.foundlife.data.content.KnowledgeTab
import com.fortresslife.foundlife.data.model.AchievementRecord
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.StoryEntry
import com.fortresslife.foundlife.ui.components.FortressCard
import com.fortresslife.foundlife.ui.components.QuoteBlock
import com.fortresslife.foundlife.ui.components.SectionHeader
import com.fortresslife.foundlife.ui.components.TopBar
import com.fortresslife.foundlife.ui.components.forest.AdviceCard
import com.fortresslife.foundlife.ui.components.forest.Confidence
import com.fortresslife.foundlife.ui.art.ZoneArt
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.LocalFortressColors

@Composable
fun KnowledgeScreen(
    bundle: ContentBundle,
    initialAnchor: String?,
    onBack: (() -> Unit)?,
) {
    val anchorEntry = bundle.knowledgeByAnchor(initialAnchor)
    // v3.0 Phase B 补丁：MANUAL 也成一个分栏，任务问号跳进来只需切换分栏并展开条目
    val tabs = listOf(
        KnowledgeTab.MYTH,
        KnowledgeTab.REDLINE,
        KnowledgeTab.MEDICAL,
        KnowledgeTab.SUPPLEMENT,
        KnowledgeTab.MANUAL,
    )
    var tab by remember(initialAnchor) {
        mutableIntStateOf(tabs.indexOf(anchorEntry?.tab).coerceAtLeast(0))
    }
    var expanded by remember(initialAnchor) { mutableStateOf(anchorEntry?.id) }
    // v2.0 P2 本地搜索；v3.0 起跨全部分栏（含 26 条内置手册），纯内存 contains，不联网
    var query by rememberSaveable { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(LocalFortressColors.current.canvas)) {
        TopBar(
            title = "知识库",
            subtitle = "全部内容内置，飞行模式可用",
            onBack = onBack,
        )
        // 五个分栏等宽平分一行：ScrollableTabRow 的 90dp 最小宽度会把第五栏挤出屏幕
        Row(Modifier.fillMaxWidth().background(LocalFortressColors.current.surface)) {
            tabs.forEachIndexed { index, t ->
                val selected = tab == index
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(role = Role.Tab) {
                            tab = index
                            expanded = null
                            query = ""
                        }
                        .padding(top = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        t.tabLabel(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) LocalFortressColors.current.accent else LocalFortressColors.current.inkSoft,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier
                            .width(24.dp)
                            .height(2.dp)
                            .background(if (selected) LocalFortressColors.current.accent else LocalFortressColors.current.surface),
                    )
                }
            }
        }

        
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(40) },
            label = { Text("搜索标题或正文") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignTokens.Space.Lg, vertical = DesignTokens.Space.Sm),
        )
        if (query.isBlank()) {
            Text(
                "搜全部 ${bundle.knowledge.size} 条，含内置手册",
                style = MaterialTheme.typography.bodySmall,
                color = LocalFortressColors.current.inkSoft,
                modifier = Modifier.padding(horizontal = DesignTokens.Space.Lg),
            )
        }

        // v3.0 补丁：搜索跨全部分栏，结果按分栏分组；四个分栏 + 内置手册都能被搜到
        if (query.isNotBlank()) {
            val results = bundle.knowledge.filter {
                it.title.contains(query, ignoreCase = true) || it.body.contains(query, ignoreCase = true)
            }
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(
                        if (results.isEmpty()) {
                            "没有匹配的条目。换个关键词试试。"
                        } else {
                            "${results.size} 条结果 · 来自全部分栏"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalFortressColors.current.inkSoft,
                    )
                }
                tabs.forEach { t ->
                    val group = results.filter { it.tab == t }
                    if (group.isNotEmpty()) {
                        item(key = "search-${t.name}") {
                            SectionHeader(t.tabLabel(), "${group.size} 条")
                        }
                        items(group.size, key = { "search-${group[it].id}" }) { index ->
                            val entry = group[index]
                            KnowledgeCard(entry, expanded == entry.id, originOf(entry)) {
                                expanded = if (expanded == entry.id) null else entry.id
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(30.dp)) }
            }
            return@Column
        }

        val entries = bundle.knowledgeTab(tabs[tab])
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Q3 / 手册锚点建议：从检修报告的「依据」跳进来时，先用共享 AdviceCard
            // 呈现该锚点命中的手册要点；内容来自本地知识库，五分栏与全局搜索不受影响。
            val anchorAdvice = initialAnchor?.let { bundle.knowledgeByAnchor(it) }
            if (anchorAdvice != null) {
                item {
                    AdviceCard(
                        headline = anchorAdvice.title,
                        zoneName = zoneOf(anchorAdvice.anchor)?.cn ?: "综合",
                        reason = anchorAdvice.body,
                        action = originOf(anchorAdvice),
                        confidence = Confidence.MEDIUM,
                        source = "内置手册",
                        adopted = false,
                        onAdopt = {},
                        onDismiss = {},
                        modifier = Modifier.padding(bottom = DesignTokens.Space.Sm),
                    )
                }
            }
            item {
                QuoteBlock(
                    when (tabs[tab]) {
                        KnowledgeTab.MYTH -> "这里记录的是常见误解。判断标准只有一条：有没有可靠证据。"
                        KnowledgeTab.REDLINE -> "这些行为不建议做。不是道德问题，是风险问题。"
                        KnowledgeTab.MEDICAL -> "红灯弹窗直接调用这一页。它不能替代医生，但能帮你判断该挂哪个科。"
                        KnowledgeTab.SUPPLEMENT -> "补剂是食品的补充，不是药。先看饮食，再看证据，最后才看产品。"
                        KnowledgeTab.MANUAL -> "任务与分区页的问号都指向这里。按分区查找。"
                    }
                )
            }
            if (tabs[tab] == KnowledgeTab.MANUAL) {
                manualGroups(entries).forEach { (title, group) ->
                    item(key = "zone-$title") {
                        SectionHeader(title, "${group.size} 条")
                    }
                    items(group.size, key = { "manual-${group[it].id}" }) { index ->
                        val entry = group[index]
                        KnowledgeCard(entry, expanded == entry.id, originOf(entry)) {
                            expanded = if (expanded == entry.id) null else entry.id
                        }
                    }
                }
            } else {
                if (entries.isEmpty()) {
                    item {
                        Text(
                            "这个分栏还没有条目。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalFortressColors.current.inkSoft,
                        )
                    }
                }
                items(entries.size, key = { "entry-${entries[it].id}" }) { index ->
                    val entry = entries[index]
                    KnowledgeCard(entry, expanded == entry.id, originOf(entry)) {
                        expanded = if (expanded == entry.id) null else entry.id
                    }
                }
            }
            item { Spacer(Modifier.height(30.dp)) }
        }
    }
}

@Composable
private fun KnowledgeCard(
    entry: KnowledgeEntry,
    expanded: Boolean,
    source: String,
    onClick: () -> Unit,
) {
    FortressCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                entry.title,
                style = MaterialTheme.typography.bodyLarge,
                color = LocalFortressColors.current.ink,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Text(if (expanded) "−" else "+", style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.accent)
        }
        if (expanded) {
            Spacer(Modifier.height(10.dp))
            Text(entry.body, style = MaterialTheme.typography.bodyMedium, color = LocalFortressColors.current.inkSoft)
            Spacer(Modifier.height(6.dp))
            Text(source, style = MaterialTheme.typography.bodySmall, color = LocalFortressColors.current.inkSoft)
        }
    }
}

/**
 * 分栏短标签：五个分栏要在一行内全部可见（411dp），
 * 完整的「误区档案馆 / 红线黑名单…」由每个分栏顶部的说明块承担。
 */
private fun KnowledgeTab.tabLabel(): String = when (this) {
    KnowledgeTab.MYTH -> "误区"
    KnowledgeTab.REDLINE -> "红线"
    KnowledgeTab.MEDICAL -> "就医"
    KnowledgeTab.SUPPLEMENT -> "补剂"
    KnowledgeTab.MANUAL -> "手册"
}

/** 手册条目的锚点以分区开头（sleep. / strength. …），据此分区；其余归入「综合」 */
private fun zoneOf(anchor: String): ZoneId? =
    ZoneId.values().firstOrNull { anchor.startsWith(it.name.lowercase() + ".") }

private fun manualGroups(entries: List<KnowledgeEntry>): List<Pair<String, List<KnowledgeEntry>>> {
    val byZone = entries.groupBy { zoneOf(it.anchor) }
    val known = ZoneId.values().mapNotNull { zone ->
        byZone[zone]?.takeIf { it.isNotEmpty() }?.let { zone.cn to it }
    }
    val misc = byZone[null].orEmpty()
    return if (misc.isEmpty()) known else known + ("综合" to misc)
}

/**
 * 给用户看的出处，不暴露 `manual.sleep.duration.seven_half` 这种 CI 锚点。
 * 锚点仍保留在 content.json，供检修建议与静态测试校验。
 */
private fun originOf(entry: KnowledgeEntry): String {
    val zone = zoneOf(entry.anchor)
    return when {
        entry.tab == KnowledgeTab.MANUAL && zone != null -> "出处：内置手册 · ${zone.cn}"
        entry.tab == KnowledgeTab.MANUAL -> "出处：内置手册"
        else -> "出处：内置手册 · ${entry.tab.cn}"
    }
}

@Composable
fun StoriesScreen(
    save: GameSave,
    bundle: ContentBundle,
    onBack: (() -> Unit)?,
) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(LocalFortressColors.current.canvas)) {
        TopBar(title = "故事集 & 成就", subtitle = "记录你撑过的日子", onBack = onBack)
        Row(Modifier.fillMaxWidth().background(LocalFortressColors.current.surface)) {
            listOf("成就", "堡垒故事集").forEachIndexed { i, label ->
                Column(
                    Modifier
                        .weight(1f)
                        .clickable { tab = i }
                        .padding(vertical = DesignTokens.Space.Md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (tab == i) LocalFortressColors.current.accent else LocalFortressColors.current.inkSoft,
                        fontWeight = if (tab == i) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    Spacer(Modifier.height(DesignTokens.Space.Xs))
                    androidx.compose.foundation.layout.Box(
                        Modifier
                            .width(28.dp)
                            .height(2.dp)
                            .background(if (tab == i) LocalFortressColors.current.accent else androidx.compose.ui.graphics.Color.Transparent)
                    )
                }
            }
        }

        if (tab == 0) {
            AchievementList(save, bundle)
        } else {
            StoryList(save.stories)
        }
    }
}

@Composable
private fun AchievementList(save: GameSave, bundle: ContentBundle) {
    val records = save.achievements.ifEmpty {
        bundle.achievements.map { AchievementRecord(it.id) }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            QuoteBlock("成就只奖励「坚持过、回来过、如实记录过」。这里没有全勤奖，也没有零侵蚀奖。")
        }
        items(records.size) { index ->
            val rec = records[index]
            val def = bundle.achievement(rec.achievementId)
            val unlocked = rec.unlockedAt != null
            FortressCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (unlocked) "◆" else "◇", color = if (unlocked) LocalFortressColors.current.stone else LocalFortressColors.current.line)
                    Spacer(Modifier.width(DesignTokens.Space.Sm))
                    Column(Modifier.weight(1f)) {
                        Text(
                            def?.name ?: rec.achievementId,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (unlocked) LocalFortressColors.current.ink else LocalFortressColors.current.inkSoft,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            if (unlocked) "已解锁" else "未解锁",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (unlocked) LocalFortressColors.current.green else LocalFortressColors.current.inkSoft,
                        )
                    }
                }
                if (unlocked && def != null) {
                    Spacer(Modifier.height(DesignTokens.Space.Sm))
                    Text(def.narrative, style = MaterialTheme.typography.bodyMedium, color = LocalFortressColors.current.inkSoft)
                }
            }
        }
    }
}

@Composable
private fun StoryList(stories: List<StoryEntry>) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (stories.isEmpty()) {
            item { Text("还没有故事。通关、解锁成就、做出抉择后，这里会慢慢变厚。", color = LocalFortressColors.current.inkSoft) }
        }
        items(stories.size) { index ->
            val story = stories[stories.size - 1 - index]
            FortressCard(Modifier.fillMaxWidth()) {
                Text(story.title, style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
                Spacer(Modifier.height(6.dp))
                Text(story.body, style = MaterialTheme.typography.bodyMedium, color = LocalFortressColors.current.inkSoft)
            }
        }
    }
}

@Composable
fun SkinsScreen(
    save: GameSave,
    onBack: (() -> Unit)?,
    onPurchase: (String) -> Unit,
    onEquip: (String) -> Unit,
) {
    val all = com.fortresslife.foundlife.domain.economy.SkinCatalog.all
    Column(Modifier.fillMaxSize().background(LocalFortressColors.current.canvas)) {
        TopBar(
            title = "装饰收藏",
            subtitle = "基石只能买外观，不能买数值",
            onBack = onBack,
            actions = { com.fortresslife.foundlife.ui.components.StoneChip(save.wallet.stones) },
        )
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                QuoteBlock("皮肤只改变首页插图的配色。它不会降低侵蚀、不会增加基石、不会让任务变简单。")
            }
            items(all.size) { index ->
                val skin = all[index]
                val owned = skin.id in save.skins.unlocked
                val equipped = save.skins.equipped == skin.id
                val palette = save.let { com.fortresslife.foundlife.ui.theme.SkinPalettes.of(skin.id) }
                FortressCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.layout.Box(
                            Modifier
                                .size(66.dp)
                                .clip(RoundedCornerShape(DesignTokens.Radius.Sm))
                                .background(palette.second),
                            contentAlignment = Alignment.Center,
                        ) {
                            ZoneArt(ZoneId.SLEEP, ZoneState.GREEN, Modifier.size(58.dp), accent = palette.first)
                        }
                        Spacer(Modifier.width(DesignTokens.Space.Md))
                        Column(Modifier.weight(1f)) {
                            Text(skin.name, style = MaterialTheme.typography.titleMedium, color = LocalFortressColors.current.ink)
                            Text(skin.description, style = MaterialTheme.typography.bodySmall, color = LocalFortressColors.current.inkSoft)
                        }
                        Spacer(Modifier.width(DesignTokens.Space.Sm))
                        when {
                            equipped -> Text("使用中", style = MaterialTheme.typography.bodySmall, color = LocalFortressColors.current.greenInk)
                            owned -> androidx.compose.material3.OutlinedButton(onClick = { onEquip(skin.id) }) { Text("使用") }
                            else -> androidx.compose.material3.Button(
                                onClick = { onPurchase(skin.id) },
                                enabled = save.wallet.stones >= skin.price,
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = LocalFortressColors.current.accent,
                                    disabledContainerColor = LocalFortressColors.current.line,
                                ),
                            ) { Text("◆ ${skin.price}") }
                        }
                    }
                }
            }
            item {
                Text(
                    "基石来源：完成每日任务、月度检修、季度评估。没有内购，没有抽奖，没有看广告换基石。",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalFortressColors.current.inkSoft,
                )
            }
        }
    }
}
