package com.happypuppy.puppybounce

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.happypuppy.puppybounce.ui.AppBuildInfo
import com.happypuppy.puppybounce.ui.PixelInsetsHolder

class AndroidLauncher : AndroidApplication() {
    @Volatile
    private var firstFrameRendered: Boolean = false
    @Volatile
    private var cachedSystemReducedMotion: Boolean = false
    private val pixelInsets = PixelInsetsHolder()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashStartMs = SystemClock.uptimeMillis()
        splashScreen.setKeepOnScreenCondition {
            !firstFrameRendered && (SystemClock.uptimeMillis() - splashStartMs) < SPLASH_MAX_HOLD_MS
        }
        super.onCreate(savedInstanceState)
        cachedSystemReducedMotion = readSystemReducedMotion()
        configureEdgeToEdgeSystemBars()
        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useImmersiveMode = true
        }
        initialize(
            PuppyBounceGdxGame(
                buildInfo = readBuildInfo(),
                pixelInsets = pixelInsets,
                onOpenPrivacy = { openPrivacyPolicy() },
                onRateApp = { openPlayStore() },
                onFirstFrameRendered = { firstFrameRendered = true },
            ),
            config,
        )
        attachWindowInsetsListener()
    }

    override fun onResume() {
        super.onResume()
        cachedSystemReducedMotion = readSystemReducedMotion()
        window.decorView.requestApplyInsets()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            configureEdgeToEdgeSystemBars()
        }
    }

    private fun configureEdgeToEdgeSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.apply {
                setSystemBarsAppearance(
                    0,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                )
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                )
        }
    }

    private fun attachWindowInsetsListener() {
        val decorView = window.decorView
        decorView.setOnApplyWindowInsetsListener { view, insets ->
            updateSafePixelInsets(insets)
            view.onApplyWindowInsets(insets)
        }
        decorView.rootWindowInsets?.let { updateSafePixelInsets(it) }
        decorView.requestApplyInsets()
    }

    private fun updateSafePixelInsets(insets: WindowInsets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val cutout = insets.getInsets(WindowInsets.Type.displayCutout())
            val gestures = insets.getInsets(WindowInsets.Type.systemGestures())
            pixelInsets.left = maxOf(cutout.left, gestures.left)
            pixelInsets.right = maxOf(cutout.right, gestures.right)
            pixelInsets.top = cutout.top
            pixelInsets.bottom = cutout.bottom
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val cutout = insets.displayCutout
            pixelInsets.left = cutout?.safeInsetLeft ?: 0
            pixelInsets.right = cutout?.safeInsetRight ?: 0
            pixelInsets.top = cutout?.safeInsetTop ?: 0
            pixelInsets.bottom = cutout?.safeInsetBottom ?: 0
        }
    }

    private fun openPrivacyPolicy() {
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse(PRIVACY_POLICY_URL),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                startActivity(webIntent)
            } catch (_: ActivityNotFoundException) {
                // No browser installed; ignore safely.
            }
        }
    }

    private fun openPlayStore() {
        runOnUiThread {
            val marketIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=$packageName"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                startActivity(marketIntent)
            } catch (_: ActivityNotFoundException) {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=$packageName"),
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    startActivity(webIntent)
                } catch (_: ActivityNotFoundException) {
                    // No Play Store or browser installed; ignore safely.
                }
            }
        }
    }

    private fun readBuildInfo(): AppBuildInfo {
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        val vName = pkgInfo.versionName ?: "1.0.0"
        val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode.toLong()
        }
        return AppBuildInfo(
            versionName = vName,
            versionCode = vCode,
            systemReducedMotion = cachedSystemReducedMotion,
            systemReducedMotionProvider = { cachedSystemReducedMotion },
        )
    }

    private fun readSystemReducedMotion(): Boolean {
        val animScale = try {
            Settings.Global.getFloat(
                contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f,
            )
        } catch (_: Exception) {
            1.0f
        }
        return animScale == 0f
    }

    companion object {
        private const val SPLASH_MAX_HOLD_MS = 1_200L
        private const val PRIVACY_POLICY_URL = "https://guyguy2.github.io/PuppyBounce/privacy.html"
    }
}
