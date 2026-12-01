package com.fortresslife.foundlife.domain.economy

import com.fortresslife.foundlife.data.model.GameSave

/**
 * 装饰收藏（外观皮肤）。
 *
 * 这个类**刻意不 import 任何与侵蚀相关的类型**：
 * 基石只能买外观，不能买数值。构建期由 RedLineStaticTest 断言本文件不出现 Erosion/Delta。
 */
object SkinCatalog {

    data class Skin(
        val id: String,
        val name: String,
        val price: Int,
        val description: String,
        /** 皮肤只改变插图的配色，不改变任何业务数值 */
        val palette: List<Long>,
    )

    val all: List<Skin> = listOf(
        Skin(
            id = "skin_default",
            name = "原色夯土",
            price = 0,
            description = "默认外观。土黄与青灰，像刚垒起来的样子。",
            palette = listOf(0xFFF0E6D2, 0xFF8C7A5E, 0xFF4C8C5A),
        ),
        Skin(
            id = "skin_dawn",
            name = "晨曦",
            price = 120,
            description = "把外墙刷成日出的颜色。仍然会漏风，但看起来暖和。",
            palette = listOf(0xFFFFF1E0, 0xFFE0A15C, 0xFF7A9E7E),
        ),
        Skin(
            id = "skin_moss",
            name = "苔原",
            price = 200,
            description = "墙角长出了一层苔。它不挡雨，但说明这里有人住。",
            palette = listOf(0xFFE8EFE2, 0xFF6E8B5A, 0xFF3F5D46),
        ),
        Skin(
            id = "skin_ember",
            name = "余烬",
            price = 320,
            description = "壁炉烧过的颜色。适合冬天，也适合刚从红灯里走回来的那段日子。",
            palette = listOf(0xFFF6E3DA, 0xFFB5563F, 0xFF7A3B2E),
        ),
        Skin(
            id = "skin_night",
            name = "夜航",
            price = 480,
            description = "深蓝的屋顶，像值夜班的人抬头看见的那片天。",
            palette = listOf(0xFF1F2A3A, 0xFF3E5C76, 0xFF9FB8C9),
        ),
        Skin(
            id = "skin_paper",
            name = "纸上堡垒",
            price = 600,
            description = "线稿风格。提醒你：这一切原本只是几张纸上的计划。",
            palette = listOf(0xFFFAF7F0, 0xFF5A5A5A, 0xFF9A9A9A),
        ),
    )

    fun byId(id: String): Skin = all.firstOrNull { it.id == id } ?: all.first()
}

class EconomyEngine {

    sealed interface PurchaseResult {
        data class Success(val save: GameSave, val skin: SkinCatalog.Skin) : PurchaseResult
        data class Insufficient(val missing: Int) : PurchaseResult
        data class AlreadyOwned(val skin: SkinCatalog.Skin) : PurchaseResult
        data class NotFound(val skinId: String) : PurchaseResult
    }

    fun purchase(save: GameSave, skinId: String): PurchaseResult {
        val skin = SkinCatalog.all.firstOrNull { it.id == skinId }
            ?: return PurchaseResult.NotFound(skinId)
        if (skin.id in save.skins.unlocked) return PurchaseResult.AlreadyOwned(skin)
        if (save.wallet.stones < skin.price) {
            return PurchaseResult.Insufficient(skin.price - save.wallet.stones)
        }
        val updated = save.copy(
            wallet = save.wallet.copy(
                stones = save.wallet.stones - skin.price,
                spent = save.wallet.spent + skin.price,
            ),
            skins = save.skins.copy(
                unlocked = save.skins.unlocked + skin.id,
                equipped = skin.id,
            ),
        )
        return PurchaseResult.Success(updated, skin)
    }

    fun equip(save: GameSave, skinId: String): GameSave? {
        if (skinId !in save.skins.unlocked) return null
        return save.copy(skins = save.skins.copy(equipped = skinId))
    }
}
