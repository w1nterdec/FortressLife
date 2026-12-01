package com.fortresslife.foundlife

import androidx.activity.ComponentActivity

/**
 * 仅用于 Robolectric 截图测试的空壳 Activity。
 *
 * 只存在于 `src/debug`，release 变体不会打包；不可导出、无入口、无任何业务逻辑。
 * 它的唯一作用是为 `createAndroidComposeRule` 提供一个已在 Manifest 中声明的宿主。
 */
class TestHostActivity : ComponentActivity()
