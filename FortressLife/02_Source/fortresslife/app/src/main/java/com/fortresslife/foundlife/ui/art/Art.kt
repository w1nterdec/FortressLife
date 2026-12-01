package com.fortresslife.foundlife.ui.art

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.data.model.ZoneState
import com.fortresslife.foundlife.ui.theme.FortressPalette

/**
 * 插画占位系统。
 *
 * 规则：
 * 1. 如果 `res/drawable/` 下存在同名图片（如 `zone_sleep_green.png`），**自动用它**；
 * 2. 否则用 Canvas 画一个几何占位图（本文件），保证 APK 不含任何二进制素材也能跑；
 * 3. 图片名约定见 res_readme.md，用户把搜到的透明 PNG 丢进 drawable-nodpi 即生效。
 *
 * 这样既满足"代码只写占位引用"，又不需要在编译期依赖任何图片资源。
 */
object ArtSlots {
    fun zone(zone: ZoneId, state: ZoneState): String =
        "zone_${key(zone)}_${state.name.lowercase()}"

    fun zoneBase(zone: ZoneId): String = "zone_${key(zone)}"

    /** 精神中枢的素材名沿用产品文档里的 mental 前缀 */
    private fun key(zone: ZoneId): String =
        if (zone == ZoneId.MIND) "mental" else zone.name.lowercase()

    const val FORTRESS_HOME = "fortress_home_bg"
    const val APP_ICON = "app_icon"

    fun event(illustration: String): String = illustration
}

@Composable
fun rememberDrawableId(slot: String): Int {
    val context = LocalContext.current
    return remember(slot) {
        runCatching {
            context.resources.getIdentifier(slot, "drawable", context.packageName)
        }.getOrDefault(0)
    }
}

/** 分区插图：优先用 drawable，缺失时画占位 */
@Composable
fun ZoneArt(
    zone: ZoneId,
    state: ZoneState,
    modifier: Modifier = Modifier,
    accent: Color = FortressPalette.Accent,
) {
    // B4：优先「状态专属图」zone_xxx_green，缺失时回落到「分区基图」zone_xxx，
    // 两者都没有才画 Canvas。内置六张矢量插画走基图分支：状态由卡片上的
    // StatePill / 侵蚀条 / 形状符号表达，颜色始终不是唯一信息通道。
    val exactId = rememberDrawableId(ArtSlots.zone(zone, state))
    val baseId = rememberDrawableId(ArtSlots.zoneBase(zone))
    val id = if (exactId != 0) exactId else baseId
    Box(modifier) {
        if (id != 0) {
            Image(
                painter = painterResource(id),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        } else {
            Canvas(Modifier.fillMaxSize()) { drawZone(zone, state, accent) }
        }
    }
}

/**
 * 事件插图。
 *
 * 有同名 drawable 时直接用图；没有时按事件所属分区画一幅几何线稿，
 * 不再显示「插图占位」虚线框——占位提示会破坏弹窗的完成度。
 */
@Composable
fun EventArt(
    illustration: String,
    zone: ZoneId,
    modifier: Modifier = Modifier,
    accent: Color = FortressPalette.Accent,
) {
    val id = rememberDrawableId(illustration)
    Box(modifier) {
        if (id != 0) {
            Image(
                painter = painterResource(id),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Canvas(Modifier.fillMaxSize()) { drawEventPlate(zone, accent) }
        }
    }
}

private fun stateColor(state: ZoneState): Color = when (state) {
    ZoneState.GREEN -> FortressPalette.Green
    ZoneState.YELLOW -> FortressPalette.Yellow
    ZoneState.RED -> FortressPalette.Red
}

private fun DrawScope.drawZone(zone: ZoneId, state: ZoneState, accent: Color) {
    val w = size.width
    val h = size.height
    val tint = stateColor(state)
    // 深色皮肤（如「夜航」）下，墨线会糊在底色里；按底色亮度自动切浅色描边
    val ink = if (accent.luminance() < 0.35f) Color.White.copy(alpha = 0.82f)
    else FortressPalette.Ink.copy(alpha = 0.78f)
    val soft = tint.copy(alpha = 0.18f)
    val stroke = (h * 0.012f).coerceAtLeast(1.2f)

    // 地面阴影
    drawOval(
        color = Color(0xFF000000).copy(alpha = 0.06f),
        topLeft = Offset(w * 0.10f, h * 0.80f),
        size = Size(w * 0.80f, h * 0.12f),
    )

    when (zone) {
        ZoneId.SLEEP -> {
            // 塔楼 + 月亮
            drawCircle(
                color = tint.copy(alpha = 0.22f),
                radius = h * 0.115f,
                center = Offset(w * 0.72f, h * 0.24f),
            )
            drawCircle(color = FortressPalette.Paper, radius = h * 0.075f, center = Offset(w * 0.755f, h * 0.215f))
            val body = Path().apply {
                moveTo(w * 0.30f, h * 0.80f)
                lineTo(w * 0.30f, h * 0.42f)
                lineTo(w * 0.42f, h * 0.30f)
                lineTo(w * 0.54f, h * 0.42f)
                lineTo(w * 0.54f, h * 0.80f)
                close()
            }
            drawPath(body, soft)
            drawPath(body, ink, style = Stroke(width = stroke))
            // 窗
            drawRoundRect(
                color = tint.copy(alpha = 0.55f),
                topLeft = Offset(w * 0.385f, h * 0.52f),
                size = Size(w * 0.07f, h * 0.10f),
                cornerRadius = CornerRadius(w * 0.015f),
            )
            drawRoundRect(
                color = Color(0xFF000000).copy(alpha = 0.35f),
                topLeft = Offset(w * 0.385f, h * 0.52f),
                size = Size(w * 0.07f, h * 0.10f),
                cornerRadius = CornerRadius(w * 0.015f),
                style = Stroke(width = stroke * 0.8f),
            )
            drawLine(ink, Offset(w * 0.30f, h * 0.80f), Offset(w * 0.54f, h * 0.80f), stroke)
        }

        ZoneId.STRENGTH -> {
            // 两根立柱 + 横梁
            val left = w * 0.28f
            val right = w * 0.64f
            drawRoundRect(
                color = soft,
                topLeft = Offset(left, h * 0.36f),
                size = Size(w * 0.10f, h * 0.44f),
                cornerRadius = CornerRadius(w * 0.02f),
            )
            drawRoundRect(
                color = soft,
                topLeft = Offset(right, h * 0.36f),
                size = Size(w * 0.10f, h * 0.44f),
                cornerRadius = CornerRadius(w * 0.02f),
            )
            listOf(left, right).forEach { x ->
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(x, h * 0.36f),
                    size = Size(w * 0.10f, h * 0.44f),
                    cornerRadius = CornerRadius(w * 0.02f),
                    style = Stroke(width = stroke),
                )
            }
            // 横梁
            drawRoundRect(
                color = tint.copy(alpha = 0.35f),
                topLeft = Offset(w * 0.20f, h * 0.24f),
                size = Size(w * 0.60f, h * 0.10f),
                cornerRadius = CornerRadius(w * 0.02f),
            )
            drawRoundRect(
                color = ink,
                topLeft = Offset(w * 0.20f, h * 0.24f),
                size = Size(w * 0.60f, h * 0.10f),
                cornerRadius = CornerRadius(w * 0.02f),
                style = Stroke(width = stroke),
            )
            // 杠铃片
            drawCircle(tint.copy(alpha = 0.5f), radius = w * 0.05f, center = Offset(w * 0.16f, h * 0.29f))
            drawCircle(tint.copy(alpha = 0.5f), radius = w * 0.05f, center = Offset(w * 0.84f, h * 0.29f))
        }

        ZoneId.NUTRITION -> {
            // 屋顶 + 灶台 + 烟
            val roof = Path().apply {
                moveTo(w * 0.20f, h * 0.46f)
                lineTo(w * 0.50f, h * 0.24f)
                lineTo(w * 0.80f, h * 0.46f)
                close()
            }
            drawPath(roof, tint.copy(alpha = 0.30f))
            drawPath(roof, ink, style = Stroke(width = stroke))
            drawRect(
                color = soft,
                topLeft = Offset(w * 0.26f, h * 0.46f),
                size = Size(w * 0.48f, h * 0.34f),
            )
            drawRect(
                color = ink,
                topLeft = Offset(w * 0.26f, h * 0.46f),
                size = Size(w * 0.48f, h * 0.34f),
                style = Stroke(width = stroke),
            )
            // 锅
            drawRoundRect(
                color = tint.copy(alpha = 0.45f),
                topLeft = Offset(w * 0.38f, h * 0.58f),
                size = Size(w * 0.24f, h * 0.14f),
                cornerRadius = CornerRadius(w * 0.03f),
            )
            // 蒸汽
            drawLine(
                tint.copy(alpha = 0.6f),
                Offset(w * 0.45f, h * 0.52f),
                Offset(w * 0.43f, h * 0.44f),
                stroke * 1.4f,
                cap = StrokeCap.Round,
            )
            drawLine(
                tint.copy(alpha = 0.6f),
                Offset(w * 0.55f, h * 0.52f),
                Offset(w * 0.57f, h * 0.43f),
                stroke * 1.4f,
                cap = StrokeCap.Round,
            )
        }

        ZoneId.SURFACE -> {
            // 盾牌
            val shield = Path().apply {
                moveTo(w * 0.50f, h * 0.22f)
                lineTo(w * 0.76f, h * 0.34f)
                lineTo(w * 0.72f, h * 0.62f)
                quadraticTo(w * 0.60f, h * 0.78f, w * 0.50f, h * 0.82f)
                quadraticTo(w * 0.40f, h * 0.78f, w * 0.28f, h * 0.62f)
                lineTo(w * 0.24f, h * 0.34f)
                close()
            }
            drawPath(shield, soft)
            drawPath(shield, ink, style = Stroke(width = stroke))
            // 十字
            drawLine(tint.copy(alpha = 0.8f), Offset(w * 0.50f, h * 0.34f), Offset(w * 0.50f, h * 0.70f), stroke * 2f)
            drawLine(tint.copy(alpha = 0.8f), Offset(w * 0.34f, h * 0.46f), Offset(w * 0.66f, h * 0.46f), stroke * 2f)
        }

        ZoneId.MIND -> {
            // 瞭望塔 + 光
            drawCircle(tint.copy(alpha = 0.16f), radius = h * 0.20f, center = Offset(w * 0.50f, h * 0.34f))
            val tower = Path().apply {
                moveTo(w * 0.34f, h * 0.80f)
                lineTo(w * 0.40f, h * 0.40f)
                lineTo(w * 0.60f, h * 0.40f)
                lineTo(w * 0.66f, h * 0.80f)
                close()
            }
            drawPath(tower, soft)
            drawPath(tower, ink, style = Stroke(width = stroke))
            // 灯
            drawCircle(tint.copy(alpha = 0.75f), radius = w * 0.055f, center = Offset(w * 0.50f, h * 0.28f))
            drawCircle(ink, radius = w * 0.055f, center = Offset(w * 0.50f, h * 0.28f), style = Stroke(width = stroke))
            // 光束
            drawLine(
                tint.copy(alpha = 0.35f),
                Offset(w * 0.50f, h * 0.28f),
                Offset(w * 0.78f, h * 0.18f),
                stroke * 2.2f,
                cap = StrokeCap.Round,
            )
        }

        ZoneId.POSTURE -> {
            // 骨架：脊柱 + 肋骨
            val cx = w * 0.50f
            drawLine(ink, Offset(cx, h * 0.24f), Offset(cx, h * 0.78f), stroke * 2f, cap = StrokeCap.Round)
            listOf(0.36f, 0.46f, 0.56f).forEachIndexed { i, y ->
                val spread = w * (0.16f - i * 0.02f)
                drawArc(
                    color = tint.copy(alpha = 0.55f),
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(cx - spread, h * y - h * 0.04f),
                    size = Size(spread * 2, h * 0.10f),
                    style = Stroke(width = stroke * 1.3f),
                )
            }
            drawCircle(tint.copy(alpha = 0.6f), radius = w * 0.045f, center = Offset(cx, h * 0.20f))
            // 髋
            drawLine(ink, Offset(cx - w * 0.10f, h * 0.78f), Offset(cx + w * 0.10f, h * 0.78f), stroke * 1.6f)
            drawLine(ink, Offset(cx - w * 0.06f, h * 0.78f), Offset(cx - w * 0.09f, h * 0.90f), stroke * 1.6f)
            drawLine(ink, Offset(cx + w * 0.06f, h * 0.78f), Offset(cx + w * 0.09f, h * 0.90f), stroke * 1.6f)
        }
    }

    // 状态标记：黄灯加警示斜纹，红灯加裂纹
    when (state) {
        ZoneState.YELLOW -> {
            repeat(3) { i ->
                drawLine(
                    color = tint.copy(alpha = 0.5f),
                    start = Offset(w * (0.72f + i * 0.06f), h * 0.74f),
                    end = Offset(w * (0.78f + i * 0.06f), h * 0.62f),
                    strokeWidth = stroke * 1.6f,
                    cap = StrokeCap.Round,
                )
            }
        }

        ZoneState.RED -> {
            val crack = Path().apply {
                moveTo(w * 0.34f, h * 0.30f)
                lineTo(w * 0.44f, h * 0.46f)
                lineTo(w * 0.38f, h * 0.52f)
                lineTo(w * 0.48f, h * 0.70f)
            }
            drawPath(crack, tint.copy(alpha = 0.85f), style = Stroke(width = stroke * 1.8f))
            drawCircle(
                color = tint.copy(alpha = 0.90f),
                radius = w * 0.045f,
                center = Offset(w * 0.78f, h * 0.20f),
            )
            drawCircle(
                color = FortressPalette.Paper,
                radius = w * 0.045f,
                center = Offset(w * 0.78f, h * 0.20f),
                style = Stroke(width = stroke * 1.4f),
            )
        }

        ZoneState.GREEN -> Unit
    }

    // 统一的底座
    drawLine(
        color = ink.copy(alpha = 0.25f),
        start = Offset(w * 0.14f, h * 0.90f),
        end = Offset(w * 0.86f, h * 0.90f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
    // 顶部强调色横线（皮肤色）
    drawLine(
        color = accent.copy(alpha = 0.35f),
        start = Offset(w * 0.10f, h * 0.08f),
        end = Offset(w * 0.28f, h * 0.08f),
        strokeWidth = stroke * 2f,
        cap = StrokeCap.Round,
    )
}

/**
 * 事件插图底板：中性点阵 + 居中的分区线稿。
 *
 * 与首页/记录页的「数据板」语言一致：没有拟物场景，没有占位虚线，
 * 只用几何线稿表达事件落在哪个分区。事件自身的信息仍由标题与选项承担。
 */
private fun DrawScope.drawEventPlate(zone: ZoneId, accent: Color) {
    val ink = FortressPalette.Ink
    val w = size.width
    val h = size.height
    drawRect(color = FortressPalette.SurfaceAlt, size = size)

    // 点阵底纹：给大块留白一点纸面质感
    val step = 10.dp.toPx()
    val dot = 0.6.dp.toPx()
    var y = step / 2f
    while (y < h) {
        var x = step / 2f
        while (x < w) {
            drawCircle(color = ink.copy(alpha = 0.07f), radius = dot, center = Offset(x, y))
            x += step
        }
        y += step
    }

    val side = minOf(h * 0.72f, 86.dp.toPx())
    val left = (w - side) / 2f
    val top = (h - side) / 2f
    drawEventGlyph(zone, left, top, side, ink, accent)
}

/** 六个分区的单色键盘：统一 1×1 坐标系，便于在任意尺寸下复用。 */
private fun DrawScope.drawEventGlyph(
    zone: ZoneId,
    left: Float,
    top: Float,
    side: Float,
    ink: Color,
    accent: Color,
) {
    fun x(v: Float) = left + v * side
    fun y(v: Float) = top + v * side
    fun p(px: Float, py: Float) = Offset(x(px), y(py))
    val stroke = (side * 0.022f).coerceAtLeast(1.2.dp.toPx())

    when (zone) {
        ZoneId.SLEEP -> {
            // 实心月牙 + 一颗强调色星点
            val moon = Path().apply {
                moveTo(x(0.66f), y(0.16f))
                quadraticTo(x(0.24f), y(0.30f), x(0.24f), y(0.52f))
                quadraticTo(x(0.24f), y(0.74f), x(0.66f), y(0.86f))
                quadraticTo(x(0.40f), y(0.68f), x(0.40f), y(0.52f))
                quadraticTo(x(0.40f), y(0.36f), x(0.66f), y(0.16f))
                close()
            }
            drawPath(moon, ink.copy(alpha = 0.88f))
            drawCircle(accent, radius = side * 0.045f, center = p(0.78f, 0.24f))
        }

        ZoneId.STRENGTH -> {
            // 哑铃：横杆用强调色，片用墨色
            drawRoundRect(
                color = accent,
                topLeft = p(0.26f, 0.47f),
                size = Size(side * 0.48f, side * 0.06f),
                cornerRadius = CornerRadius(side * 0.03f),
            )
            listOf(
                Triple(0.14f, 0.09f, 0.40f),
                Triple(0.77f, 0.09f, 0.40f),
                Triple(0.28f, 0.06f, 0.28f),
                Triple(0.66f, 0.06f, 0.28f),
            ).forEach { (gx, gw, gh) ->
                drawRoundRect(
                    color = ink.copy(alpha = 0.88f),
                    topLeft = p(gx, 0.5f - gh / 2f),
                    size = Size(side * gw, side * gh),
                    cornerRadius = CornerRadius(side * 0.02f),
                )
            }
        }

        ZoneId.NUTRITION -> {
            // 碗 + 热气
            drawArc(
                color = ink.copy(alpha = 0.88f),
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = p(0.22f, 0.26f),
                size = Size(side * 0.56f, side * 0.56f),
                style = Stroke(width = stroke * 2f, cap = StrokeCap.Round),
            )
            drawLine(
                color = accent,
                start = p(0.17f, 0.54f),
                end = p(0.83f, 0.54f),
                strokeWidth = stroke * 2f,
                cap = StrokeCap.Round,
            )
            listOf(0.38f, 0.54f).forEachIndexed { i, gx ->
                drawLine(
                    color = ink.copy(alpha = 0.35f),
                    start = p(gx, 0.34f),
                    end = p(if (i == 0) gx - 0.03f else gx + 0.03f, 0.22f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        }

        ZoneId.SURFACE -> {
            // 盾牌：与分区详情页的插画同一轮廓
            val shield = Path().apply {
                moveTo(x(0.50f), y(0.14f))
                lineTo(x(0.80f), y(0.28f))
                lineTo(x(0.76f), y(0.62f))
                quadraticTo(x(0.62f), y(0.80f), x(0.50f), y(0.86f))
                quadraticTo(x(0.38f), y(0.80f), x(0.24f), y(0.62f))
                lineTo(x(0.20f), y(0.28f))
                close()
            }
            drawPath(shield, ink.copy(alpha = 0.90f), style = Stroke(width = stroke * 2f))
            drawCircle(accent, radius = side * 0.05f, center = p(0.50f, 0.46f))
        }

        ZoneId.MIND -> {
            // 信号：三圈波 + 中心点
            listOf(0.12f, 0.22f, 0.32f).forEachIndexed { i, r ->
                drawArc(
                    color = ink.copy(alpha = 0.85f - i * 0.22f),
                    startAngle = -62f,
                    sweepAngle = 124f,
                    useCenter = false,
                    topLeft = p(0.34f - r, 0.50f - r),
                    size = Size(side * r * 2, side * r * 2),
                    style = Stroke(width = stroke * 1.6f, cap = StrokeCap.Round),
                )
            }
            drawCircle(accent, radius = side * 0.055f, center = p(0.34f, 0.50f))
        }

        ZoneId.POSTURE -> {
            // 脊柱 + 椎节
            drawLine(
                color = ink.copy(alpha = 0.88f),
                start = p(0.50f, 0.20f),
                end = p(0.50f, 0.84f),
                strokeWidth = stroke * 2f,
                cap = StrokeCap.Round,
            )
            listOf(0.34f, 0.46f, 0.58f, 0.70f).forEach { gy ->
                drawCircle(
                    color = FortressPalette.SurfaceAlt,
                    radius = side * 0.045f,
                    center = p(0.50f, gy),
                )
                drawCircle(
                    color = ink.copy(alpha = 0.88f),
                    radius = side * 0.045f,
                    center = p(0.50f, gy),
                    style = Stroke(width = stroke),
                )
            }
            drawCircle(accent, radius = side * 0.055f, center = p(0.50f, 0.16f))
        }
    }
}
