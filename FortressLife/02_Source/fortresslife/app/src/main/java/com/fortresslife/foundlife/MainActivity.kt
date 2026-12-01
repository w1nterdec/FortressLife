package com.fortresslife.foundlife

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fortresslife.foundlife.core.time.LocalGameToday
import com.fortresslife.foundlife.ui.GameViewModel
import com.fortresslife.foundlife.ui.nav.FortressNavHost
import com.fortresslife.foundlife.ui.theme.DesignTokens
import com.fortresslife.foundlife.ui.theme.FortressTheme

/**
 * 唯一 Activity。
 *
 * 页面全部由 Compose Navigation 承载。
 * 没有启动第三方 SDK、没有网络校验、没有广告初始化。
 */
class MainActivity : ComponentActivity() {

    private val viewModel: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            // v2.0 P2：把可信游戏逻辑日注入整棵界面树，UI 不再各自读系统时钟
            val ui by viewModel.state.collectAsStateWithLifecycle()
            FortressTheme {
                CompositionLocalProvider(LocalGameToday provides ui.today) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        // B5：平板 / 横屏按 600dp 上限居中，Dialog 走独立 Window 不受影响
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Box(
                                Modifier
                                    .fillMaxHeight()
                                    .widthIn(max = DesignTokens.Layout.MaxContentWidth)
                            ) {
                                FortressNavHost(viewModel)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 回前台时重新校验时间并补结算（不会弹两次：守卫内部有 5 分钟容差）
        viewModel.onResume()
    }
}
