package com.fortresslife.foundlife.screenshot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fortresslife.foundlife.TestHostActivity
import com.fortresslife.foundlife.data.content.ContentBundle
import com.fortresslife.foundlife.data.model.GameSave
import com.fortresslife.foundlife.data.model.PendingEvent
import com.fortresslife.foundlife.data.model.ZoneId
import com.fortresslife.foundlife.ui.components.EventDialog
import com.fortresslife.foundlife.ui.components.RedAlertDialog
import com.fortresslife.foundlife.ui.screens.HomeScreen
import com.fortresslife.foundlife.ui.theme.FortressPalette
import com.fortresslife.foundlife.ui.theme.FortressTheme
import java.io.File
import java.io.FileOutputStream
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * 弹窗截图。
 *
 * Compose 的 Dialog 走独立 Window，`activity.decorView` 拍不到；
 * 这里先画底层页面，再叠 dialog 的 decorView，最后补一层真机的 dim 遮罩。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DialogShotsTest {

    @get:Rule
    val rule = createAndroidComposeRule<TestHostActivity>()

    private lateinit var bundle: ContentBundle
    private lateinit var save: GameSave

    @Before
    fun setUp() {
        bundle = Demo.bundle(rule.activity)
        save = Demo.save(rule.activity)
    }

    private fun shootDialog(name: String) {
        rule.waitForIdle()
        val activity = (rule as AndroidComposeTestRule<*, *>).activity
        val w = activity.resources.displayMetrics.widthPixels
        val h = activity.resources.displayMetrics.heightPixels

        val base = activity.window.decorView
        if (base.width == 0) {
            base.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
            )
            base.layout(0, 0, w, h)
        }

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        base.draw(canvas)

        // 真机上 Dialog window 自带 dim，这里手动补，否则弹窗像"贴"在页面上
        canvas.drawColor(Color.argb(140, 20, 18, 14))

        val dialog = ShadowDialog.getLatestDialog()
        println("[DIALOG] $name -> $dialog")
        val dv = dialog?.window?.decorView
        if (dv != null) {
            // 真机 Dialog 是 wrapContent 居中的；这里用 AT_MOST 让它按内容测量，
            // 再居中贴到页面上，避免出现"弹窗被拉成全屏、下半截是空灰"的假象。
            dv.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST),
            )
            val dw = dv.measuredWidth
            val dh = dv.measuredHeight
            println("[DIALOG] decor measured ${dw}x$dh")
            dv.layout(0, 0, dw, dh)
            canvas.save()
            canvas.translate((w - dw) / 2f, (h - dh) / 2f)
            dv.draw(canvas)
            canvas.restore()
        }

        // B6：与页面截图共用同一套 golden 比对
        finishShot(name, bmp)
    }

    @Test
    fun redAlert() {
        val red = Demo.redSave(rule.activity)
        rule.setContent {
            FortressTheme {
                HomeScreen(red, {}, {}, {}, {}, {}, {})
                RedAlertDialog(
                    zones = red.zones.filter { it.zoneId == ZoneId.SURFACE },
                    bundle = bundle,
                    onAcknowledge = {},
                )
            }
        }
        shootDialog("18_dialog_red")
    }

    @Test
    fun eventDialog() {
        val def = bundle.events.first()
        val pending = PendingEvent(
            pendingId = "p1",
            templateId = def.id,
            rolledAt = Demo.FIXED_NOW,
            seedKey = "demo:${Demo.FIXED_TODAY}",
            expiresAt = Demo.FIXED_NOW + 12 * 3600_000L,
        )
        rule.setContent {
            FortressTheme {
                Box(Modifier.fillMaxSize().background(FortressPalette.Paper))
                EventDialog(pending = pending, def = def, onChoose = {}, onFinished = {})
            }
        }
        shootDialog("19_dialog_event")
    }

    @Test
    fun tamperDialog() {
        rule.setContent {
            FortressTheme {
                HomeScreen(save, {}, {}, {}, {}, {}, {})
                com.fortresslife.foundlife.ui.components.TamperDialog(onDismiss = {})
            }
        }
        shootDialog("20_dialog_tamper")
    }
}
