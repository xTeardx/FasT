package com.fasttouch.app.overlay

import android.app.Activity
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager

/**
 * Transparent trampoline that dismisses the lock screen (e.g. after face unlock)
 * and immediately launches the target app or shortcut.
 */
class UnlockAndLaunchActivity : Activity() {

    companion object {
        private const val EXTRA_TARGET_INTENT = "target_intent"

        fun launchIntent(context: Context, target: Intent) {
            val wrapper = Intent(context, UnlockAndLaunchActivity::class.java).apply {
                putExtra(EXTRA_TARGET_INTENT, target)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
            }
            try {
                val opts = ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()
                context.startActivity(wrapper, opts)
            } catch (_: Exception) {
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        }
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        suppressTransitions()

        @Suppress("DEPRECATION")
        val target: Intent? = intent?.getParcelableExtra(EXTRA_TARGET_INTENT)
        if (target == null) {
            finish()
            return
        }

        val km = getSystemService(KEYGUARD_SERVICE) as? KeyguardManager
        if (km != null && km.isKeyguardLocked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            km.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        startTarget(target)
                        finish()
                    }

                    override fun onDismissCancelled() {
                        finish()
                    }

                    override fun onDismissError() {
                        finish()
                    }
                }
            )
        } else {
            startTarget(target)
            finish()
        }
    }

    override fun finish() {
        super.finish()
        suppressTransitions()
    }

    private fun startTarget(target: Intent) {
        try {
            target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if ((target.flags and Intent.FLAG_ACTIVITY_NO_ANIMATION) != 0) {
                startActivity(target, ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle())
            } else {
                startActivity(target)
            }
        } catch (_: Exception) {
        }
    }

    private fun suppressTransitions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
