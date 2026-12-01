package com.fortresslife.foundlife.core.time

/**
 * 时间源抽象。
 *
 * 存在的唯一目的：让时间防篡改逻辑可以在纯 JVM 单测里被完全驱动，
 * 不需要 Robolectric，也不需要真的去改系统时间。
 *
 * 生产实现见 [SystemTimeSource]；测试实现见 test 目录下的 FakeTimeSource。
 */
interface TimeSource {

    /** 系统墙上时钟，可被用户/网络校时修改 */
    fun wallMillis(): Long

    /** 开机以来的毫秒数（含深睡），设备重启归零；用户改系统时间不影响它 */
    fun elapsedRealtimeMillis(): Long

    /** 当前时区相对 UTC 的总偏移秒数（含夏令时） */
    fun zoneOffsetSeconds(): Int
}

object SystemTimeSource : TimeSource {

    override fun wallMillis(): Long = System.currentTimeMillis()

    override fun elapsedRealtimeMillis(): Long = android.os.SystemClock.elapsedRealtime()

    override fun zoneOffsetSeconds(): Int {
        val now = System.currentTimeMillis()
        return java.util.TimeZone.getDefault().getOffset(now) / 1000
    }
}
