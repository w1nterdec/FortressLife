package com.fortresslife.foundlife.domain.economy

import com.fortresslife.foundlife.data.model.Balance
import com.fortresslife.foundlife.data.model.SaveFactory
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** 基石统一账本的幂等性回归（v2.0） */
class StoneLedgerTest {

    private val now = 1_760_000_000_000L
    private fun save() = SaveFactory.newSave("ledger", now)

    @Test
    fun `同一操作只发一次基石`() {
        val opId = StoneLedger.taskOpId("2026-11-13", "baseline.sleep.lights_out")

        val first = StoneLedger.grant(save(), opId, 3)
        val second = StoneLedger.grant(first.save, opId, 3)

        assertThat(first.granted).isEqualTo(3)
        assertThat(first.save.wallet.stones).isEqualTo(3)
        assertThat(first.save.wallet.lifetimeEarned).isEqualTo(3)
        assertThat(second.granted).isEqualTo(0)
        assertThat(second.duplicate).isTrue()
        assertThat(second.save.wallet.stones).isEqualTo(3)
    }

    @Test
    fun `不同操作各自发放一次`() {
        val a = StoneLedger.grant(save(), "task:2026-11-13:a", 3)
        val b = StoneLedger.grant(a.save, "task:2026-11-13:b", 5)

        assertThat(b.save.wallet.stones).isEqualTo(8)
        assertThat(b.save.stoneGrants).hasSize(2)
    }

    @Test
    fun `非正数金额与空操作键不会污染账本`() {
        val s = save()
        assertThat(StoneLedger.grant(s, "", 3).granted).isEqualTo(0)
        assertThat(StoneLedger.grant(s, "op", 0).granted).isEqualTo(0)
        assertThat(StoneLedger.grant(s, "op", -1).granted).isEqualTo(0)
        assertThat(StoneLedger.grant(s, "", 3).save.stoneGrants).isEmpty()
    }

    @Test
    fun `账本容量受上限保护`() {
        var s = save()
        repeat(Balance.MAX_STONE_GRANTS + 50) { i ->
            s = StoneLedger.grant(s, "op:$i", 1).save
        }
        assertThat(s.stoneGrants.size).isEqualTo(Balance.MAX_STONE_GRANTS)
        assertThat(s.stoneGrants).doesNotContain("op:0")
    }

    @Test
    fun `报告键按类型与周期结束日稳定`() {
        assertThat(StoneLedger.reportOpId("MONTHLY", "2026-11-13"))
            .isEqualTo(StoneLedger.reportOpId("MONTHLY", "2026-11-13"))
        assertThat(StoneLedger.reportOpId("MONTHLY", "2026-11-13"))
            .isNotEqualTo(StoneLedger.reportOpId("QUARTERLY", "2026-11-13"))
    }
}
